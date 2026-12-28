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

    private val summarizer = "You summarize documents. Write in $language. Use only facts from the text. Be brief."

    suspend fun summarize(text: String, onProgress: OnProgress): String {
        val request = "Summarize the main points of this text in $language:\n\n"
        return condensed(text, summarizer, request, request, onProgress)
    }

    /** In simple words, for someone who doesn't know what it's about. */
    suspend fun explain(text: String, onProgress: OnProgress): String = condensed(
        text,
        "You explain documents to people who don't know the subject. Write in $language. Use only facts from the text.",
        "Summarize the main points of this text in $language:\n\n",
        "Explain this text in $language, in simple words and short sentences:\n\n",
        onProgress
    )

    /** The dates, amounts and names in it, as a list. */
    suspend fun facts(text: String, onProgress: OnProgress): String = inParts(
        split(text, READING_SHARE),
        "You find facts in documents. Write in $language. Use only what the text says. Never make anything up.",
        { "List in $language the dates, deadlines, amounts and names in this text. One per line, beginning with \"- \", with what it is:\n\n$it" },
        onProgress
    )

    /** What the figures of some cells show; [text] has the columns apart by tabs. */
    suspend fun insights(text: String, onProgress: OnProgress): String {
        val table = text.lines().joinToString("\n") { line -> if ('\t' in line) line.split('\t').joinToString(" | ", "| ", " |") { it.trim() } else line }
        return condensed(
            table,
            "You analyze tables. Write in $language. Use only the figures of the table. Be brief.",
            "Write in $language what stands out in these cells of a spreadsheet:\n\n",
            "Write in $language what this shows: the highest and the lowest, what changes and what stands out. These are cells of a spreadsheet:\n\n",
            onProgress
        )
    }

    /** What the audience of a presentation may ask, with answers. */
    suspend fun questions(text: String, onProgress: OnProgress): String = condensed(
        text,
        "You prepare people for their presentations. Write in $language. Use only facts from the text.",
        "Summarize the main points of this text in $language:\n\n",
        "Write in $language five questions the audience may ask about this presentation, each with a short answer from the text:\n\n",
        onProgress
    )

    // What [last] asks for about a text; one that doesn't fit is made shorter first, part by part, with [first]
    private suspend fun condensed(text: String, system: String, first: String, last: String, onProgress: OnProgress): String {
        var current = text
        repeat(MAX_ROUNDS) {
            val parts = split(current, READING_SHARE)
            if (parts.size <= 1) return generator.generate(system, last + parts.firstOrNull().orEmpty()) { onProgress(it, 1, 1) }
            val result = inParts(parts, system, { first + it }, onProgress)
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
        val about = TextParts.about(text, asked, room, room / PARTS_PER_ANSWER, generator::countTokens)
        return generator.generate(system, "Text:\n$about\n\nQuestion: $asked\nAnswer in $language.") { onProgress(it, 1, 1) }
    }

    suspend fun correct(text: String, onProgress: OnProgress): String {
        val own = TextLanguage.of(text) ?: "the language of the text"
        return rewrite(
            text,
            "You are a proofreader. You correct spelling, grammar and punctuation, and change nothing else. You never translate.",
            { "Text:\n$it\n\nWrite the text above without its mistakes, in $own. Write only the corrected text." },
            onProgress
        )
    }

    /** [target]: the English name of the language. */
    suspend fun translate(text: String, target: String, onProgress: OnProgress): String = rewrite(
        text,
        "You are a professional translator into $target. You always write in $target.",
        // Small models follow what comes last
        { "Text:\n$it\n\nTranslate the text above into $target. Write only the $target translation." },
        onProgress
    )

    // In short parts, as small models copy or shorten long ones instead. What is between them, spaces
    // or the end of a paragraph, stays as it was
    private suspend fun rewrite(text: String, system: String, prompt: (String) -> String, onProgress: OnProgress): String {
        val ranges = TextParts.ranges(text, minOf((generator.maxTokens * REWRITING_SHARE).toInt(), MAX_REWRITTEN_TOKENS), generator::countTokens)
        val gaps = ranges.zipWithNext { one, next -> text.substring(one.end, next.start) }
        return inParts(ranges.map { text.substring(it.start, it.end) }, system, prompt, onProgress) { gaps[it] }
    }

    private fun split(text: String, share: Double) =
        TextParts.split(text, (generator.maxTokens * share).toInt(), generator::countTokens)

    private suspend fun inParts(
        parts: List<String>, system: String, prompt: (String) -> String, onProgress: OnProgress, gapAfter: (Int) -> String = { "\n" }
    ): String {
        val done = StringBuilder()
        parts.forEachIndexed { index, part ->
            // Small models answer anything to numbers or marks alone
            val result = if (part.none { it.isLetter() }) part else generator.generate(system, prompt(part)) { text ->
                onProgress(done.toString() + text, index + 1, parts.size)
            }.trim()
            done.append(result)
            if (index < parts.lastIndex) done.append(gapAfter(index))
        }
        return done.toString()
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
