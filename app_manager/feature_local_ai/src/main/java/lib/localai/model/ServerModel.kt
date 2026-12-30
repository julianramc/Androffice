package lib.localai.model

import android.content.Context
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.os.Build
import android.os.Process
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import java.lang.Process as Program

/** Another AI app is answering with its model, and both don't fit into the memory. */
class OtherAppBusy : Exception("Another app is using its model")

/**
 * A model in a `.gguf` file, which llama.cpp's server runs as a program of its own (build/android.Dockerfile,
 * ai-engine). It reads the file where it is ([SharedModels]). To be used and closed on one background
 * thread, as [LocalModel].
 */
internal class ServerModel(private val context: Context, private val model: InstalledModel, private val engine: Engine) : LoadedModel {

    override val maxTokens get() = model.maxTokens

    private val socket = File(context.cacheDir, "ai-${Process.myPid()}.sock")
    private val log = File(context.cacheDir, "ai-${Process.myPid()}.log")
    private var program = start()

    private fun start(): Program {
        killOthers(context)
        socket.delete()
        val cores = Runtime.getRuntime().availableProcessors()
        val command = listOf(
            file(context).path, "-m", model.file.path, "--host", socket.path, "-c", maxTokens.toString(), "-np", "1",
            "-t", (cores - 2).coerceIn(2, 6).toString(), "--jinja", "--offline", "--no-ui",
            // Nothing of a document stays: neither in the memory nor in a file
            "--cache-ram", "0", "-lv", "4"
        ) + if (engine == Engine.GPU) listOf("-ngl", "99") else listOf("-ngl", "0", "--device", "none")
        val program = ProcessBuilder(command).directory(context.cacheDir).redirectErrorStream(true).redirectOutput(log).apply {
            // The GPU's library is its maker's, and is there
            environment()["LD_LIBRARY_PATH"] = context.applicationInfo.nativeLibraryDir + ":/vendor/lib64:/system/vendor/lib64"
            environment()["HOME"] = context.cacheDir.path
            environment()["TMPDIR"] = context.cacheDir.path
        }.start()
        try {
            val since = System.nanoTime()
            while (!isReady()) {
                if (!program.isAlive) throw failure(program, "The engine ended while it loaded the model")
                if ((System.nanoTime() - since) / 1_000_000 > MAX_START_MS) throw IOException("The engine took too long to load the model")
                Thread.sleep(200)
            }
            if (engine == Engine.GPU && DEVICE !in log.readText()) throw IOException("The engine found no GPU")
        } catch (e: Throwable) {
            program.destroyForcibly()
            throw e
        } finally {
            // It would go on telling what it's asked. The engine keeps writing into nowhere
            log.delete()
        }
        return program
    }

    // 137 is how Android ends a program for its memory
    private fun failure(program: Program, what: String): IOException {
        val code = runCatching { program.exitValue() }.getOrNull()
        val end = runCatching { log.readLines().takeLast(15).joinToString("\n") }.getOrDefault("")
        return IOException(if (code == KILLED) "$what: not enough memory" else "$what ($code)\n$end")
    }

    private fun isReady() = runCatching { ask("GET", "/health", null) }.isSuccess

    private fun <T> connected(use: (LocalSocket) -> T): T = LocalSocket().use { connection ->
        connection.connect(LocalSocketAddress(socket.path, LocalSocketAddress.Namespace.FILESYSTEM))
        use(connection)
    }

    private fun ask(method: String, path: String, body: JSONObject?) =
        connected { EngineHttp.ask(it.inputStream.buffered(), it.outputStream, method, path, body?.toString()) }

    override fun countTokens(text: String): Int {
        if (text.isEmpty()) return 0
        restartIfGone()
        return JSONObject(ask("POST", "/tokenize", JSONObject().put("content", text))).getJSONArray("tokens").length()
    }

    // The system may have ended it while nothing was asked
    private fun restartIfGone() {
        if (!program.isAlive) program = start()
    }

    override suspend fun generate(system: String, prompt: String, onText: (String) -> Unit): String {
        restartIfGone()
        val body = request(system, prompt)
        return suspendCancellableCoroutine { continuation ->
            val connection = LocalSocket()
            // The engine stops writing when nobody listens
            continuation.invokeOnCancellation { runCatching { connection.shutdownInput() }; runCatching { connection.close() } }
            thread(isDaemon = true) {
                val answer = StringBuilder()
                val result = runCatching {
                    connection.use {
                        it.connect(LocalSocketAddress(socket.path, LocalSocketAddress.Namespace.FILESYSTEM))
                        EngineHttp.stream(it.inputStream.buffered(), it.outputStream, "/v1/chat/completions", body) { event ->
                            val piece = pieceOf(event)
                            if (piece.isNotEmpty()) {
                                answer.append(piece)
                                if (continuation.isActive) onText(withoutThoughts(answer.toString()))
                            }
                        }
                    }
                    withoutThoughts(answer.toString()).trim()
                }.recoverCatching { error ->
                    // Android cuts the connection a moment before it's seen that the program ended
                    if (!program.waitFor(500, java.util.concurrent.TimeUnit.MILLISECONDS)) throw error
                    throw failure(program, "The engine ended while it wrote")
                }
                result.fold(continuation::resume, continuation::resumeWithException)
            }
        }
    }

    override fun close() {
        program.destroy()
        // Its memory has to be free before another model is loaded
        if (!runCatching { program.waitFor(3, java.util.concurrent.TimeUnit.SECONDS) }.getOrDefault(false)) program.destroyForcibly()
        socket.delete()
    }

    companion object {
        /** How much text and answer a model takes here: more would only make it slower on a phone. */
        const val TOKENS = 4096

        private const val PROGRAM = "libllama-server.so"
        private const val DEVICE = "using device"
        private const val KILLED = 137
        private const val MAX_START_MS = 180_000L

        // Rather precise than creative, as LocalModel
        private const val TOP_K = 20
        private const val TEMPERATURE = 0.2
        // The marks of who speaks (Qwen's and Gemma's), which a document must not contain
        private val MARKS = Regex("<\\|[a-z_]+\\|?>|<[a-z_]+\\|>|<(start_of_turn|end_of_turn|bos|eos)>")
        private val THOUGHTS = Regex("<think>.*?(</think>|$)", RegexOption.DOT_MATCHES_ALL)

        private fun file(context: Context) = File(context.applicationInfo.nativeLibraryDir, PROGRAM)

        /** Whether this build of the app has the engine, and the phone can run it. */
        fun isThere(context: Context) = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && file(context).exists()

        internal fun request(system: String, prompt: String): String = JSONObject()
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", prompt.replace(MARKS, " "))))
            .put("temperature", TEMPERATURE).put("top_k", TOP_K).put("stream", true)
            .put("reasoning_effort", "none").put("chat_template_kwargs", JSONObject().put("enable_thinking", false))
            .toString()

        /** What a piece of the answer adds. */
        internal fun pieceOf(event: String): String {
            if (event == "[DONE]") return ""
            val data = JSONObject(event)
            data.optJSONObject("error")?.let { throw IOException(it.optString("message", "The engine failed")) }
            val delta = data.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta") ?: return ""
            return if (delta.isNull("content")) "" else delta.getString("content")
        }

        /** Some models think aloud, also when they are told not to. */
        internal fun withoutThoughts(text: String) = text.replace(THOUGHTS, "").trimStart()

        /**
         * Ends the engines of this app that are still running: the one of a process that was ended, or
         * another process' own, whose memory is needed now.
         */
        fun killOthers(context: Context) {
            val program = file(context).path
            File("/proc").listFiles { file -> file.name.all(Char::isDigit) }.orEmpty().forEach { process ->
                val command = runCatching { File(process, "cmdline").readText().substringBefore('\u0000') }.getOrNull()
                if (command == program) {
                    Process.killProcess(process.name.toInt())
                    Thread.sleep(150)
                }
            }
        }
    }
}
