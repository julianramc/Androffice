package lib.localai.model

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInference.LlmInferenceOptions
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession.LlmInferenceSessionOptions
import com.google.mediapipe.tasks.genai.llminference.PromptTemplates
import kotlinx.coroutines.suspendCancellableCoroutine
import lib.localai.text.TextGenerator
import lib.localai.text.TokenizerLetters
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** A model loaded into memory. To be used and closed on one background thread. */
@android.annotation.SuppressLint("NewApi")
internal class LocalModel(context: Context, private val model: InstalledModel, engine: Engine) : TextGenerator, AutoCloseable {

    override val maxTokens get() = model.maxTokens

    private val inference = LlmInference.createFromOptions(
        context,
        LlmInferenceOptions.builder()
            .setModelPath(model.file.path)
            .setMaxTokens(model.maxTokens)
            .setMaxTopK(TOP_K)
            .setPreferredBackend(LlmInference.Backend.CPU) // TEST: the processor plays the GPU
            .build()
    )

    // The vocabulary it mends is the one of these models
    private val letters = if (model.isChatMl) TokenizerLetters(::countTokens) else null

    override fun countTokens(text: String): Int = if (text.isEmpty()) 0 else inference.sizeInTokens(text)

    private val plan = java.io.File(context.filesDir, "gpu-sim")
    private val isGpu = engine == Engine.GPU
    private val isAssistant = android.app.Application.getProcessName().endsWith(":ai")

    override suspend fun generate(system: String, prompt: String, onText: (String) -> Unit): String {
        if (!isGpu && !isAssistant) kotlinx.coroutines.delay(600_000)
        if (isGpu && isAssistant && plan.exists()) when (plan.readText().trim()) {
            "break" -> error("INTERNAL: the GPU broke")
            "die" -> android.os.Process.sendSignal(android.os.Process.myPid(), 6)
        }
        val options = LlmInferenceSessionOptions.builder().setTopK(TOP_K).setTemperature(TEMPERATURE)
        if (model.isChatMl) options.setPromptTemplates(templates(system))
        val session = LlmInferenceSession.createFromOptions(inference, options.build())
        try {
            val text = prompt.replace(MARKS, " ")
            // Other models are told all at once, with what their file puts around it
            session.addQueryChunk(if (model.isChatMl) encode(text) else "$system\n\n$text")
            val answer = StringBuilder()
            suspendCancellableCoroutine { continuation ->
                val future = session.generateResponseAsync { part, done ->
                    answer.append(part)
                    if (continuation.isActive) {
                        onText(decode(answer.toString()))
                        if (done) continuation.resume(Unit)
                    }
                }
                // Errors only come this way
                future.addListener({
                    runCatching { future.get() }.onFailure { if (continuation.isActive) continuation.resumeWithException(it) }
                }, Runnable::run)
                continuation.invokeOnCancellation { runCatching { session.cancelGenerateResponseAsync() } }
            }
            return decode(answer.toString()).trim()
        } finally {
            session.close()
        }
    }

    private fun encode(text: String) = letters?.encode(text) ?: text

    private fun decode(text: String) = letters?.decode(text) ?: text

    override fun close() = inference.close()

    private companion object {
        // Rather precise than creative
        const val TOP_K = 20
        const val TEMPERATURE = 0.2f
        // The marks of who speaks (Qwen's and Gemma's), which a document must not contain
        val MARKS = Regex("<\\|[a-z_]+\\|>|<(start_of_turn|end_of_turn|bos|eos)>")

        // In place of the model file's template, whose system prompt is fixed
        fun templates(system: String): PromptTemplates = PromptTemplates.builder()
            .setUserPrefix("<|im_start|>system\n$system<|im_end|>\n<|im_start|>user\n")
            .setUserSuffix("<|im_end|>\n<|im_start|>assistant\n")
            .setModelPrefix("")
            .setModelSuffix("<|im_end|>\n")
            .setSystemPrefix("")
            .setSystemSuffix("")
            .build()
    }
}
