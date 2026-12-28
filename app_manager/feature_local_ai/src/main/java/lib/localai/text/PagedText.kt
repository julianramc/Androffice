package lib.localai.text

/** The [text] of a document, and where in it each of its pages begins. */
class PagedText private constructor(val text: String, private val starts: List<Int>) {

    val pages get() = starts.size

    /** The page, from 1, of a character of the [text]. */
    fun pageAt(index: Int): Int = starts.indexOfLast { it <= index }.coerceAtLeast(0) + 1

    /** The text of the page, from 1. */
    fun page(number: Int): String = text.substring(starts[number - 1], starts.getOrElse(number) { text.length })

    companion object {
        /** What the editors put before each page but the first. */
        const val PAGE = '\u000C'

        fun of(handed: String): PagedText {
            val text = StringBuilder(handed.length)
            val starts = mutableListOf(0)
            for (char in handed) if (char == PAGE) starts += text.length else text.append(char)
            return PagedText(text.toString(), starts)
        }
    }
}
