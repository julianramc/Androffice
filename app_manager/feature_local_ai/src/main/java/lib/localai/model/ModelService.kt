package lib.localai.model

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import android.os.RemoteException
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import lib.localai.text.Assistant
import lib.localai.text.AssistantTask
import lib.localai.text.Tone
import lib.localai.text.GrowingText
import java.util.concurrent.Executors

/**
 * Works with the models, in a process of its own (see AndroidManifest.xml): a model takes much
 * memory, and native code can end the process it's in. Without any screen in it, that closes
 * neither the assistant nor the document. The app uses it with [ModelLink].
 */
class ModelService : Service() {

    private class Loaded(val model: InstalledModel, val generator: FallbackGenerator<LoadedModel>)

    private val scope = CoroutineScope(SupervisorJob() + modelThread)
    private val messenger by lazy { Messenger(Handler(Looper.getMainLooper()) { receive(it); true }) }
    private val store by lazy { ModelStore(this) }

    // By who asked. Only used on the main thread
    private val jobs = HashMap<IBinder, Job>()
    // Only used with the lock
    private var loaded: Loaded? = null

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    private fun receive(message: Message) {
        val client = message.replyTo ?: return
        when (message.what) {
            RUN -> {
                val request = message.data
                val document = Work.document(request)
                val job = scope.launch { document.use { work(Work.of(request), it, client) } }
                jobs.values.removeAll { it.isCompleted }
                jobs[client.binder] = job
                // Also if it never started
                job.invokeOnCompletion { runCatching { document.close() } }
            }
            STOP -> jobs.remove(client.binder)?.cancel()
        }
    }

    private suspend fun work(work: Work, document: ParcelFileDescriptor, client: Messenger) {
        val text = withContext(Dispatchers.IO) { ParcelFileDescriptor.AutoCloseInputStream(document).reader().readText() }
        // One at a time: there may be another window with an assistant
        lock.withLock {
            var isLoading = true
            try {
                val generator = load(work.model, work.engine)
                isLoading = false
                client.deliver(WRITING)
                val start = SystemClock.elapsedRealtime()
                reporting(client) { onProgress -> work.run(Assistant(generator, work.language), text, onProgress) }
                val done = Done(generator.engine, SystemClock.elapsedRealtime() - start)
                Log.i(TAG, "${work.task} with ${work.model.id}: $done")
                client.deliver(DONE) {
                    putString(ENGINE, done.engine.name)
                    putLong(MS, done.ms)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.e(TAG, "${work.task}", e)
                // It may be broken, and its memory is what may be missing
                unload()
                val error = AssistantError.of(e, work.model.file.exists()) {
                    // A file of the user that can't even be loaded isn't for this app
                    val isStranger = work.model.offered == null && isLoading
                    !isStranger && store.isIntact(work.model)
                }
                client.deliver(FAILED) { putString(ERROR, error.name) }
            }
        }
    }

    private suspend fun Work.run(assistant: Assistant, document: String, onProgress: (String, Int, Int) -> Unit) = when (task) {
        AssistantTask.SUMMARIZE -> assistant.summarize(document, onProgress)
        AssistantTask.ASK -> assistant.answer(document, argument, onProgress)
        AssistantTask.CORRECT -> assistant.correct(document, onProgress)
        AssistantTask.TRANSLATE -> assistant.translate(document, argument, onProgress)
        AssistantTask.FACTS -> assistant.facts(document, onProgress)
        AssistantTask.EXPLAIN -> assistant.explain(document, onProgress)
        AssistantTask.INSIGHTS -> assistant.insights(document, onProgress)
        AssistantTask.QUESTIONS -> assistant.questions(document, onProgress)
        AssistantTask.TONE -> assistant.tone(document, Tone.of(argument), onProgress)
        AssistantTask.DATA -> assistant.data(document, argument.lines(), onProgress)
        AssistantTask.OUTLINE -> assistant.outline(document, argument, onProgress)
        AssistantTask.FORMULA -> assistant.formula(document, argument, onProgress)
        AssistantTask.EXPLAIN_FORMULA -> assistant.explainFormula(document, onProgress)
    }

    // Again only if another model was chosen, or the GPU was switched on or off
    private fun load(model: InstalledModel, engine: Engine): FallbackGenerator<LoadedModel> {
        loaded?.let { if (it.model == model && it.generator.engine == engine) return it.generator }
        unload()
        releaseOthers()
        val generator = FallbackGenerator(
            first = engine,
            open = { open(this, model, it) },
            onFallback = { store.settings.save(model.id, GpuCheck.Failed) }
        )
        loaded = Loaded(model, generator)
        return generator
    }

    // The other AI apps' memory. One that is answering is waited for
    private fun releaseOthers() {
        val since = SystemClock.elapsedRealtime()
        while (SharedModels.releaseOthers(this) == SharedModels.BUSY) {
            if (SystemClock.elapsedRealtime() - since > MAX_OTHERS_MS) throw OtherAppBusy()
            Thread.sleep(2000)
        }
    }

    private fun unload() {
        runCatching { loaded?.generator?.close() }
        loaded = null
    }

    /** Tells the [client] how the work goes, as often as it can take it, and in the end its result. */
    private suspend fun reporting(client: Messenger, work: suspend ((String, Int, Int) -> Unit) -> String) = coroutineScope {
        val sender = GrowingText.Sender(MAX_PIECE)
        // To the end once begun, as the next piece counts on it
        suspend fun send(progress: Progress) = withContext(NonCancellable) {
            sender.pieces(progress.text).forEach { piece ->
                client.deliver(TEXT) {
                    putInt(AT, piece.at)
                    putString(PIECE, piece.text)
                    putInt(PART, progress.part)
                    putInt(PARTS, progress.parts)
                }
            }
        }

        val progress = MutableStateFlow(Progress())
        val sending = launch(Dispatchers.Default) { progress.collect(::send) }
        val result = work { text, part, parts -> progress.value = Progress(text, part, parts) }
        sending.cancelAndJoin()
        send(progress.value.copy(text = result))
    }

    override fun onCreate() {
        super.onCreate()
        current = this
    }

    override fun onDestroy() {
        if (current === this) current = null
        scope.cancel()
        // After what is running has stopped
        CoroutineScope(modelThread).launch { lock.withLock { unload() } }
        super.onDestroy()
    }

    internal companion object {
        // To the service
        const val RUN = 1
        const val STOP = 2
        // From it
        const val WRITING = 3
        const val TEXT = 4
        const val DONE = 5
        const val FAILED = 6

        const val AT = "at"
        const val PIECE = "piece"
        const val PART = "part"
        const val PARTS = "parts"
        const val ENGINE = "engine"
        const val MS = "ms"
        const val ERROR = "error"

        private const val TAG = "Assistant"
        // All messages under way have half a megabyte together
        private const val MAX_PIECE = 20_000
        private const val RETRY_MS = 20L

        // Of the process, not of the service: a new one waits until the one before has freed its model
        private val modelThread = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        private val lock = Mutex()

        @Volatile
        private var current: ModelService? = null
        private const val MAX_OTHERS_MS = 60_000L

        /** Another app needs the memory: frees it, unless the model is working. Gives what to answer. */
        internal suspend fun release(): Int {
            val service = current ?: return SharedModels.NOTHING
            if (!lock.tryLock()) return SharedModels.BUSY
            try {
                if (service.loaded == null) return SharedModels.NOTHING
                withContext(modelThread) { service.unload() }
                return SharedModels.RELEASED
            } finally {
                lock.unlock()
            }
        }

        /** Waits if the other process is slower than this one. If it's gone, there is nobody to tell. */
        private suspend fun Messenger.deliver(what: Int, data: Bundle.() -> Unit = {}) {
            while (true) {
                try {
                    return send(Message.obtain(null, what).apply { this.data = Bundle().apply(data) })
                } catch (_: RemoteException) {
                    if (!binder.pingBinder()) return
                }
                delay(RETRY_MS)
            }
        }
    }
}
