package lib.localai.ui

import android.app.ActivityManager
import android.app.Application
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.localai.model.AssistantError
import lib.localai.model.Closing
import lib.localai.model.Engine
import lib.localai.model.FallbackGenerator
import lib.localai.model.GpuCheck
import lib.localai.model.InstalledModel
import lib.localai.model.LocalModel
import lib.localai.model.ModelStore
import lib.localai.model.Running
import lib.localai.text.Assistant
import lib.localai.text.AssistantTask
import lib.localai.text.Revision
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** What takes time before there is any text. */
internal enum class Phase { TRYING_GPU, LOADING, WRITING }

/** On what the work was done, and how long it took. */
internal data class Done(val engine: Engine, val ms: Long)

/** [revision]: what a correction changes, once it's done. */
internal data class AssistantState(
    val task: AssistantTask? = null,
    val text: String = "",
    val part: Int = 0,
    val parts: Int = 0,
    val running: Boolean = false,
    val phase: Phase = Phase.LOADING,
    val error: AssistantError? = null,
    val revision: Revision? = null,
    val done: Done? = null
) {
    /** A rewritten text only takes the place of the one before if it's whole. */
    fun canInsert(isSelection: Boolean) = task?.canInsert(isSelection, isDone = done != null) == true
}

internal class AssistantViewModel(application: Application) : AndroidViewModel(application) {

    private class Loaded(val model: InstalledModel, val onGpu: Boolean, val generator: FallbackGenerator<LocalModel>)

    private val _state = MutableStateFlow(AssistantState())
    val state = _state.asStateFlow()

    private val _closing = MutableStateFlow<Closing?>(null)
    /** Why the assistant closed by itself the last time, until something is asked of it. */
    val closing = _closing.asStateFlow()

    private val store = ModelStore(application)
    private val settings get() = store.settings

    private val thread = Executors.newSingleThreadExecutor()
    private val dispatcher = thread.asCoroutineDispatcher()
    // Only used on that thread
    private var loaded: Loaded? = null
    private var job: Job? = null

    init {
        // Once in the process: later on, what is running is another window's assistant
        if (isNewProcess.getAndSet(false)) viewModelScope.launch(dispatcher) { _closing.value = lastClosing() }
    }

    private fun lastClosing(): Closing? {
        val running = settings.running ?: return null
        val application = getApplication<Application>()
        val exit = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) null else {
            application.getSystemService(ActivityManager::class.java)
                .getHistoricalProcessExitReasons(application.packageName, 0, MAX_EXITS)
                .firstOrNull { it.processName == Application.getProcessName() }
        }
        val closing = Closing.of(running, exit?.reason, exit?.status ?: 0)
        Log.i(TAG, "It closed with $running: $exit, so $closing")
        settings.running = null
        if (closing == Closing.GPU) settings.save(running.id, GpuCheck.Failed)
        return closing
    }

    /** [argument]: the question, or the language to translate into (its code). */
    fun run(task: AssistantTask, document: String, argument: String = "") {
        val previous = job
        _closing.value = null
        _state.value = AssistantState(task, running = true)
        job = viewModelScope.launch {
            previous?.cancelAndJoin()
            val error = withContext(dispatcher) { AssistantError.ofText(document) ?: attempt(task, document, argument) }
            _state.update { it.copy(running = false, error = error) }
        }
    }

    private suspend fun attempt(task: AssistantTask, document: String, argument: String): AssistantError? {
        var model: InstalledModel? = null
        try {
            model = store.active() ?: return AssistantError.MODEL_MISSING
            work(model, task, document, argument)
            return null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.e(TAG, "$task", e)
            // It may be broken, and its memory is what may be missing
            unload()
            return AssistantError.of(e, model?.file?.exists() == true) {
                // A file of the user that can't even be loaded isn't for this app
                val isStranger = model?.offered == null && _state.value.phase == Phase.LOADING
                model != null && !isStranger && store.isIntact(model)
            }
        } finally {
            settings.running = null
        }
    }

    private suspend fun work(model: InstalledModel, task: AssistantTask, document: String, argument: String) {
        val generator = load(model)
        settings.running = Running(model.id, generator.engine)
        _state.update { it.copy(phase = Phase.WRITING) }
        val start = SystemClock.elapsedRealtime()
        val assistant = Assistant(generator, english(Locale.getDefault()))
        val onProgress = { text: String, part: Int, parts: Int ->
            _state.update { it.copy(text = text, part = part, parts = parts) }
        }
        val result = when (task) {
            AssistantTask.SUMMARIZE -> assistant.summarize(document, onProgress)
            AssistantTask.ASK -> assistant.answer(document, argument, onProgress)
            AssistantTask.CORRECT -> assistant.correct(document, onProgress)
            AssistantTask.TRANSLATE -> assistant.translate(document, english(Locale.forLanguageTag(argument)), onProgress)
        }
        val done = Done(generator.engine, SystemClock.elapsedRealtime() - start)
        Log.i(TAG, "$task with ${model.id}: $done")
        val revision = if (task == AssistantTask.CORRECT) Revision.of(document, result) else null
        _state.update { it.copy(text = result, revision = revision, done = done) }
    }

    // Again only if another model was chosen, or the GPU was switched on or off
    private suspend fun load(model: InstalledModel): FallbackGenerator<LocalModel> {
        var check = settings.check(model.id)
        if (settings.gpu && check == null) {
            _state.update { it.copy(phase = Phase.TRYING_GPU) }
            unload()
            check = store.checkGpu(model)
        }
        val onGpu = settings.gpu && check?.isWorthIt == true
        loaded?.let { if (it.model == model && it.onGpu == onGpu) return it.generator }
        _state.update { it.copy(phase = Phase.LOADING) }
        unload()
        val generator = FallbackGenerator(
            first = if (onGpu) Engine.GPU else Engine.CPU,
            open = { engine ->
                settings.running = Running(model.id, engine)
                LocalModel(getApplication(), model, engine)
            },
            onFallback = { settings.save(model.id, GpuCheck.Failed) }
        )
        loaded = Loaded(model, onGpu, generator)
        return generator
    }

    private fun unload() {
        runCatching { loaded?.generator?.close() }
        loaded = null
    }

    private fun english(locale: Locale) = locale.getDisplayLanguage(Locale.ENGLISH)

    /** What is there so far stays. */
    fun stop() {
        job?.cancel()
        _state.update { it.copy(running = false) }
    }

    /** Frees the memory of the model, for another one to be tried. */
    fun release() {
        stop()
        viewModelScope.launch(dispatcher) { unload() }
    }

    override fun onCleared() {
        // After what is running: the thread does one thing after the other
        thread.execute { unload() }
        thread.shutdown()
    }

    private companion object {
        const val TAG = "Assistant"
        const val MAX_EXITS = 20
        val isNewProcess = AtomicBoolean(true)
    }
}
