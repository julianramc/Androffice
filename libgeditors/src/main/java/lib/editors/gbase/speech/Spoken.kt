package lib.editors.gbase.speech

/**
 * A paragraph, a line of cells...: [label] is its number in a list, [top] and [bottom] its place
 * on its page (mm). [id] and places in [text] are the source's.
 */
internal open class SpokenBlock(
    val id: String, val text: String, val label: String = "", val top: Double = 0.0, val bottom: Double = 0.0
)

/** What is read at once: from [start] to [end] (exclusive) of the text of a page's block, the [index]th. */
internal class Sentence(val page: Int, val index: Int, val block: SpokenBlock, val start: Int, val end: Int)

/** A sentence as the voice gets it. */
internal class Spoken private constructor(val text: String, private val labelLength: Int, private val start: Int, private val end: Int) {

    /** The place in the block's text of the characters from [from] to [to] of [text]; null for the list's number. */
    fun range(from: Int, to: Int): IntRange? {
        if (to <= labelLength) return null
        return (start + maxOf(0, from - labelLength)) until minOf(end, start + to - labelLength)
    }

    companion object {
        // Lines to fill in, a table of contents' dots, drawn lines
        private val LEADERS = Regex("([._\\-–—*=·~])\\1{3,}")

        /** [from]: the place in the block's text to go on from, in the sentence. */
        fun of(sentence: Sentence, from: Int = sentence.start): Spoken {
            val label = sentence.block.label.trim()
                .takeIf { sentence.start == firstOf(sentence.block.text) && from <= sentence.start && it.any(Char::isLetterOrDigit) }
                ?.let { "$it " }.orEmpty()
            val start = from.coerceIn(sentence.start, sentence.end)
            // As long as it was: places in it are places in the block
            val text = LEADERS.replace(sentence.block.text.substring(start, sentence.end)) { " ".repeat(it.value.length) }
                .map { if (it.isWhitespace() || it == '\uFFFC') ' ' else it }.joinToString("")
            return Spoken(label + text, label.length, start, sentence.end)
        }

        private fun firstOf(text: String) = text.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
    }
}
