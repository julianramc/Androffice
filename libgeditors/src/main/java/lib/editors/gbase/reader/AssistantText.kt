package lib.editors.gbase.reader

/** The text of a document for the AI on the device. */
internal object AssistantText {

    // Before each page but the first (lib.localai.text.PagedText)
    private const val PAGE = '\u000C'

    /** Joins the text blocks of the [pages]. A paragraph that goes on on the next page is in both. */
    fun join(pages: List<List<String>>): String {
        val text = StringBuilder()
        var last: String? = null
        pages.forEachIndexed { index, page ->
            if (index > 0) text.append(PAGE)
            val texts = page.filter { it.isNotBlank() }
            for (block in if (texts.isNotEmpty() && texts.first() == last) texts.drop(1) else texts) text.append(block).append('\n')
            last = texts.lastOrNull() ?: last
        }
        return text.toString()
    }

    /** [result] to put in the place of [selection], whose space around the text stays. */
    fun inPlaceOf(selection: String, result: String): String {
        if (selection.isBlank()) return result
        return selection.takeWhile { it.isWhitespace() } + result.trim() + selection.takeLastWhile { it.isWhitespace() }
    }
}
