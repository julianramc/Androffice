package lib.localai.model

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import lib.localai.text.TextGenerator

/** A model in the memory. */
internal interface LoadedModel : TextGenerator, AutoCloseable

/** What runs a model. */
enum class Engine { CPU, GPU }

/** How a model did on this device's GPU. The times are of the same work there and on the processor. */
sealed interface GpuCheck {

    data object Failed : GpuCheck {
        override fun toString() = "failed"
    }

    /** [cpuMs]: null if the processor couldn't, or took too long. */
    data class Works(val gpuMs: Long, val cpuMs: Long?) : GpuCheck {
        override fun toString() = "works $gpuMs ${cpuMs ?: "-"}"
    }

    val isWorthIt get() = this is Works && (cpuMs == null || gpuMs < cpuMs)

    companion object {
        /** From its text. */
        fun of(text: String): GpuCheck? {
            val words = text.split(' ')
            return when (words[0]) {
                "failed" -> Failed
                "works" -> Works(words.getOrNull(1)?.toLongOrNull() ?: return null, words.getOrNull(2)?.toLongOrNull())
                else -> null
            }
        }
    }
}

/**
 * Tries a model on the GPU before it's used there. Some devices refuse, others crash or write
 * nonsense, so this belongs into a process of its own, and the answer is looked at.
 */
class GpuTrial<T>(private val open: (Engine) -> T, private val now: () -> Long) where T : TextGenerator, T : AutoCloseable {

    suspend fun run(): GpuCheck {
        val gpu = attempt { measure(Engine.GPU) } ?: return GpuCheck.Failed
        return GpuCheck.Works(gpu, attempt { withTimeoutOrNull(MAX_CPU_MS) { measure(Engine.CPU) } })
    }

    // Null if the answer is wrong
    private suspend fun measure(engine: Engine): Long? = open(engine).use { model ->
        // The first time a GPU also prepares its programs, and the processor reads the model
        if (!isRight(model.generate(SYSTEM, PROMPT) {})) return null
        val start = now()
        if (!isRight(model.generate(SYSTEM, PROMPT) {})) return null
        now() - start
    }

    private fun isRight(answer: String) = answer.contains(ANSWER, ignoreCase = true)

    private companion object {
        const val MAX_CPU_MS = 90_000L
        const val SYSTEM = "You answer questions about a text with one word."
        const val ANSWER = "Lima"
        // Long enough to tell how fast a text is read, which is what documents take
        val PROMPT = "Text:\n" + listOf(
            "Spain" to "Madrid", "France" to "Paris", "Italy" to "Rome", "Germany" to "Berlin", "Portugal" to "Lisbon",
            "Austria" to "Vienna", "Greece" to "Athens", "Norway" to "Oslo", "Sweden" to "Stockholm", "Poland" to "Warsaw",
            "Japan" to "Tokyo", "China" to "Beijing", "India" to "New Delhi", "Peru" to ANSWER, "Chile" to "Santiago",
            "Colombia" to "Bogota", "Ecuador" to "Quito", "Uruguay" to "Montevideo", "Cuba" to "Havana", "Egypt" to "Cairo",
            "Kenya" to "Nairobi", "Canada" to "Ottawa", "Ireland" to "Dublin", "Finland" to "Helsinki", "Hungary" to "Budapest"
        ).joinToString(" ") { (country, capital) -> "The capital of $country is $capital." } +
            "\n\nQuestion: What is the capital of Peru?"
    }
}

/**
 * A model that works on the processor as soon as the GPU fails, and does there what it was asked
 * for. [onFallback]: the GPU was to blame, as the processor could do it.
 */
class FallbackGenerator<T>(
    first: Engine,
    private val open: (Engine) -> T,
    private val onFallback: () -> Unit
) : TextGenerator, AutoCloseable where T : TextGenerator, T : AutoCloseable {

    var engine = first
        private set

    private var model: T = try {
        open(first)
    } catch (e: Throwable) {
        if (first == Engine.CPU || e is OtherAppBusy) throw e
        openOnProcessor().also { onFallback() }
    }

    override val maxTokens get() = model.maxTokens

    override fun countTokens(text: String) = model.countTokens(text)

    override suspend fun generate(system: String, prompt: String, onText: (String) -> Unit): String = try {
        model.generate(system, prompt, onText)
    } catch (e: Throwable) {
        // Stopped by the user, not by the GPU
        currentCoroutineContext().ensureActive()
        if (engine == Engine.CPU) throw e
        runCatching { model.close() }
        model = openOnProcessor()
        model.generate(system, prompt, onText).also { onFallback() }
    }

    private fun openOnProcessor(): T = open(Engine.CPU).also { engine = Engine.CPU }

    override fun close() = model.close()
}

/** The process that works with the model ended by itself. */
class ProcessDied : Exception()

/**
 * Does the [work] on [first]. If the GPU ends the process it's used from, instead of only failing
 * (see [FallbackGenerator]), it's done again on the processor.
 */
suspend fun <T> withProcessor(first: Engine, onGpuDied: suspend () -> Unit, work: suspend (Engine) -> T): T {
    try {
        return work(first)
    } catch (e: ProcessDied) {
        if (first == Engine.CPU) throw e
    }
    onGpuDied()
    return work(Engine.CPU)
}

// Null if it fails
private suspend fun <T> attempt(work: suspend () -> T): T? = try {
    work()
} catch (_: Throwable) {
    currentCoroutineContext().ensureActive()
    null
}
