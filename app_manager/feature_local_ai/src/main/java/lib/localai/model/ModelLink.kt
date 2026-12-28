package lib.localai.model

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import android.os.RemoteException
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import lib.localai.text.GrowingText
import lib.toolkit.base.managers.utils.ModelProcesses
import java.io.IOException
import kotlin.concurrent.thread

/** The model couldn't do its work. */
internal class ModelFailure(val error: AssistantError) : Exception(error.name)

/**
 * The way to the process that works with the models ([ModelService]). This process stays if that
 * one dies, and only gets a [ProcessDied]. For the main thread. The model stays loaded until [close].
 */
internal class ModelLink(private val context: Context) : AutoCloseable {

    private inner class Connection : ServiceConnection {

        val service = CompletableDeferred<Messenger>()
        val since = System.currentTimeMillis()
        var answers: Channel<Message>? = null

        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            service.complete(Messenger(binder))
        }

        override fun onServiceDisconnected(name: ComponentName) = end()

        override fun onBindingDied(name: ComponentName) = end()

        fun end() {
            // Or else the system starts it again
            if (connection === this) close()
            service.completeExceptionally(ProcessDied())
            answers?.close(ProcessDied())
        }
    }

    private var connection: Connection? = null
    private var diedSince = 0L

    /** [onProgress] gets null while the model is being loaded. */
    suspend fun run(work: Work, document: String, onProgress: (Progress?) -> Unit): Done {
        onProgress(null)
        val connection = connection ?: connect()
        diedSince = connection.since
        val service = withTimeoutOrNull(MAX_START_MS) { connection.service.await() } ?: error("The service doesn't start")
        val answers = Channel<Message>(Channel.UNLIMITED)
        connection.answers = answers
        val client = Messenger(Handler(Looper.getMainLooper()) { answers.trySend(Message.obtain(it)); true })
        val text = GrowingText.Receiver()
        var isOver = false
        try {
            sending(document).use { service.ask(ModelService.RUN, client, work.toBundle(it)) }
            for (answer in answers) {
                val data = answer.data
                when (answer.what) {
                    ModelService.WRITING -> onProgress(Progress())
                    ModelService.TEXT -> {
                        text.add(GrowingText.Piece(data.getInt(ModelService.AT), data.getString(ModelService.PIECE).orEmpty()))
                        onProgress(Progress(text.text, data.getInt(ModelService.PART), data.getInt(ModelService.PARTS)))
                    }
                    ModelService.DONE -> {
                        isOver = true
                        return Done(Engine.valueOf(data.getString(ModelService.ENGINE)!!), data.getLong(ModelService.MS))
                    }
                    ModelService.FAILED -> {
                        isOver = true
                        throw ModelFailure(AssistantError.valueOf(data.getString(ModelService.ERROR)!!))
                    }
                }
            }
            throw ProcessDied()
        } catch (_: RemoteException) {
            throw ProcessDied()
        } finally {
            if (connection.answers === answers) connection.answers = null
            if (!isOver) runCatching { service.ask(ModelService.STOP, client) }
        }
    }

    private fun connect(): Connection {
        val connection = Connection()
        this.connection = connection
        // Important: it works with all the processor's cores, as the screen that waits for it
        val isStarting = context.bindService(
            Intent(context, ModelService::class.java), connection, Context.BIND_AUTO_CREATE or Context.BIND_IMPORTANT
        )
        if (!isStarting) {
            close()
            error("The service can't start")
        }
        return connection
    }

    private fun Messenger.ask(what: Int, client: Messenger, data: Bundle = Bundle()) =
        send(Message.obtain(null, what).also {
            it.replyTo = client
            it.data = data
        })

    // A pipe, as a message can't be that long, and the text shouldn't stay in another file
    private fun sending(document: String): ParcelFileDescriptor {
        val (reading, writing) = ParcelFileDescriptor.createPipe()
        thread(isDaemon = true) {
            try {
                ParcelFileDescriptor.AutoCloseOutputStream(writing).writer().use { it.write(document) }
            } catch (_: IOException) {
                // Nobody reads it any more
            }
        }
        return reading
    }

    /** Why the process died, which only Android 11 or later tells, and maybe a moment later. */
    suspend fun causeOfDeath(): AssistantError {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) repeat(EXIT_TRIES) {
            val exit = withContext(Dispatchers.IO) {
                context.getSystemService(ActivityManager::class.java)
                    .getHistoricalProcessExitReasons(context.packageName, 0, MAX_EXITS)
                    .firstOrNull { it.processName == context.packageName + ModelProcesses.WORK && it.timestamp >= diedSince }
            }
            if (exit != null) {
                Log.i(TAG, "The process of the model died: $exit")
                return AssistantError.ofDeath(exit.reason, exit.status)
            }
            delay(EXIT_WAIT_MS)
        }
        return AssistantError.ofDeath(null)
    }

    /** Frees the memory of the model, unless another window uses it. What is running has to be cancelled before. */
    override fun close() {
        connection?.let(context::unbindService)
        connection = null
    }

    private companion object {
        const val TAG = "Assistant"
        const val MAX_START_MS = 30_000L
        const val MAX_EXITS = 20
        const val EXIT_TRIES = 10
        const val EXIT_WAIT_MS = 200L
    }
}
