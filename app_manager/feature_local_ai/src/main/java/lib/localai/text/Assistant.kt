package lib.localai.text

/** A language model. */
interface TextGenerator {
    /** How much fits into it: what it's told and its answer together. */
    val maxTokens: Int

    fun countTokens(text: String): Int

    /** Answers [prompt] following [system]; [onText] gets the answer so far. */
    suspend fun generate(system: String, prompt: String, onText: (String) -> Unit): String
}

/** Gets the result so far, and which of the document's parts is being worked on. */
typealias OnProgress = (text: String, part: Int, parts: Int) -> Unit

/**
 * What the assistant does with a document. Long ones are worked on in parts, as small models take
 * in a few pages at once. Summaries and answers are in [language] (its English name).
 */
class Assistant(private val generator: TextGenerator, private val language: String) {

    suspend fun summarize(text: String, onProgress: OnProgress): String {
        val system = "You summarize documents. Write in $language. Use only facts from the text. Be brief."
        val request = "Summarize the main points of this text in $language:\n\n"
        var current = text
        repeat(MAX_ROUNDS) {
            val parts = split(current, READING_SHARE)
            if (parts.size <= 1) return generator.generate(system, request + parts.firstOrNull().orEmpty()) { onProgress(it, 1, 1) }
            val result = inParts(parts, system, { request + it }, onProgress)
            // Summaries that don't get shorter would never end
            if (generator.countTokens(result) > generator.countTokens(current) * MIN_SHORTENING) return result
            current = result
        }
        return current
    }

    suspend fun answer(text: String, question: String, onProgress: OnProgress): String {
        val system = "You answer questions about a document in $language, using only the given text. " +
            "If the answer isn't in the text, say that the document doesn't tell it."
        val asked = question.take(MAX_QUESTION_CHARS)
        val room = (generator.maxTokens * READING_SHARE).toInt()
        val parts = TextParts.relevant(TextParts.split(text, room / PARTS_PER_ANSWER, generator::countTokens), asked, room, generator::countTokens)
        return generator.generate(system, "Text:\n${parts.joinToString("\n")}\n\nQuestion: $asked\nAnswer in $language.") { onProgress(it, 1, 1) }
    }

    suspend fun correct(text: String, onProgress: OnProgress): String {
        val own = TextLanguage.of(text) ?: "the language of the text"
        return inParts(
            splitToRewrite(text),
            "You are a proofreader. You correct spelling, grammar and punctuation, and change nothing else. You never translate.",
            { "Text:\n$it\n\nWrite the text above without its mistakes, in $own. Write only the corrected text." },
            onProgress
        )
    }

    /** [target]: the English name of the language. */
    suspend fun translate(text: String, target: String, onProgress: OnProgress): String = inParts(
        splitToRewrite(text),
        "You are a professional translator into $target. You always write in $target.",
        // Small models follow what comes last
        { "Text:\n$it\n\nTranslate the text above into $target. Write only the $target translation." },
        onProgress
    )

    private fun split(text: String, share: Double) =
        TextParts.split(text, (generator.maxTokens * share).toInt(), generator::countTokens)

    // Short parts: small models copy or shorten long ones instead
    private fun splitToRewrite(text: String) =
        TextParts.split(text, minOf((generator.maxTokens * REWRITING_SHARE).toInt(), MAX_REWRITTEN_TOKENS), generator::countTokens)

    private suspend fun inParts(parts: List<String>, system: String, prompt: (String) -> String, onProgress: OnProgress): String {
        val results = mutableListOf<String>()
        parts.forEachIndexed { index, part ->
            // Small models answer anything to numbers or marks alone
            results += if (part.none { it.isLetter() }) part else generator.generate(system, prompt(part)) { text ->
                onProgress((results + text).joinToString("\n"), index + 1, parts.size)
            }.trim()
        }
        return results.joinToString("\n")
    }

    private companion object {
        // Of what fits into the model: the rest is for the instructions and the answer, which is
        // as long as the text when it's rewritten, and can be longer in another language
        const val READING_SHARE = 0.6
        const val REWRITING_SHARE = 0.35
        const val MAX_REWRITTEN_TOKENS = 100
        const val PARTS_PER_ANSWER = 4
        const val MAX_ROUNDS = 4
        const val MIN_SHORTENING = 0.8
        const val MAX_QUESTION_CHARS = 400
    }
}
