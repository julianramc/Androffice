package lib.localai.text

import java.text.Normalizer

/** Parts of a document that fit into the model. */
internal object TextParts {

    // At paragraphs, else at sentences, else at words
    private val borders = listOf(Regex("\n+"), Regex("(?<=[.!?…;:])\\s+"), Regex("\\s+"))
    // Shorter words are in every part
    private const val MIN_WORD_LENGTH = 4

    /** Splits [text] into parts of up to [maxTokens], measured by [count]. Nothing is left out. */
    fun split(text: String, maxTokens: Int, count: (String) -> Int): List<String> {
        val whole = text.trim()
        return when {
            whole.isEmpty() -> emptyList()
            count(whole) <= maxTokens -> listOf(whole)
            else -> split(whole, maxTokens, count, 0)
        }
    }

    private fun split(text: String, maxTokens: Int, count: (String) -> Int, level: Int): List<String> {
        if (level == borders.size) return halves(text, maxTokens, count)
        val separator = if (level == 0) "\n" else " "
        val parts = mutableListOf<String>()
        var current = StringBuilder()
        // Counting is slow: the tokens of the pieces are added up, which is at least about the whole's
        var tokens = 0
        fun flush() {
            if (current.isNotEmpty()) parts += current.toString()
            current = StringBuilder()
            tokens = 0
        }
        for (piece in text.split(borders[level]).map { it.trim() }.filter { it.isNotEmpty() }) {
            val size = count(piece)
            if (size > maxTokens) {
                flush()
                parts += split(piece, maxTokens, count, level + 1)
                continue
            }
            if (tokens + size > maxTokens) flush()
            if (current.isNotEmpty()) current.append(separator)
            current.append(piece)
            tokens += size
        }
        flush()
        return parts
    }

    private fun halves(text: String, maxTokens: Int, count: (String) -> Int): List<String> {
        if (text.length < 2 || count(text) <= maxTokens) return listOf(text)
        // Not between the two halves of a character
        val middle = (text.length / 2).let { if (text[it].isLowSurrogate() && it > 1) it - 1 else it }
        return halves(text.substring(0, middle), maxTokens, count) + halves(text.substring(middle), maxTokens, count)
    }

    /** The [parts] with the most words of the [question] that fit into [maxTokens], in their order. */
    fun relevant(parts: List<String>, question: String, maxTokens: Int, count: (String) -> Int): List<String> {
        val words = words(question)
        val scores = parts.map { part -> words(part).let { own -> words.count { it in own } } }
        // Sorting is stable: the first ones win among equals
        val ranked = parts.indices.sortedByDescending { scores[it] }.filter { scores[it] > 0 || scores.all { score -> score == 0 } }
        val chosen = mutableListOf<Int>()
        var tokens = 0
        for (index in ranked) {
            val size = count(parts[index])
            if (tokens + size > maxTokens) continue
            tokens += size
            chosen += index
        }
        return chosen.sorted().map { parts[it] }
    }

    // Without accents and case
    private fun words(text: String): Set<String> =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            .split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= MIN_WORD_LENGTH }.toSet()
}
