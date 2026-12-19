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
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** A model loaded into memory. To be used and closed on one background thread. */
internal class LocalModel(context: Context, file: File, override val maxTokens: Int) : TextGenerator, AutoCloseable {

    private val inference = LlmInference.createFromOptions(
        context,
        LlmInferenceOptions.builder()
            .setModelPath(file.path)
            .setMaxTokens(maxTokens)
            .setMaxTopK(TOP_K)
            // The models are made for it, and it works the same on all devices
            .setPreferredBackend(LlmInference.Backend.CPU)
            .build()
    )

    private val letters = TokenizerLetters(::countTokens)

    override fun countTokens(text: String): Int = if (text.isEmpty()) 0 else inference.sizeInTokens(text)

    override suspend fun generate(system: String, prompt: String, onText: (String) -> Unit): String {
        val options = LlmInferenceSessionOptions.builder()
            .setTopK(TOP_K)
            .setTemperature(TEMPERATURE)
            .setPromptTemplates(templates(system))
            .build()
        val session = LlmInferenceSession.createFromOptions(inference, options)
        try {
            session.addQueryChunk(letters.encode(prompt.replace(MARKS, " ")))
            val answer = StringBuilder()
            suspendCancellableCoroutine { continuation ->
                val future = session.generateResponseAsync { text, done ->
                    answer.append(text)
                    if (continuation.isActive) {
                        onText(letters.decode(answer.toString()))
                        if (done) continuation.resume(Unit)
                    }
                }
                // Errors only come this way
                future.addListener({
                    runCatching { future.get() }.onFailure { if (continuation.isActive) continuation.resumeWithException(it) }
                }, Runnable::run)
                continuation.invokeOnCancellation { runCatching { session.cancelGenerateResponseAsync() } }
            }
            return letters.decode(answer.toString()).trim()
        } finally {
            session.close()
        }
    }

    override fun close() = inference.close()

    private companion object {
        // Rather precise than creative
        const val TOP_K = 20
        const val TEMPERATURE = 0.2f
        // Qwen's marks of who speaks, which a document must not contain
        val MARKS = Regex("<\\|[a-z_]+\\|>")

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
