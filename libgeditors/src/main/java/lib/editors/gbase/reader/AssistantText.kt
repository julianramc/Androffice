package lib.editors.gbase.reader

/** The text of a document for the AI on the device. */
internal object AssistantText {

    /** Joins the text blocks of the [pages]. A paragraph that goes on on the next page is in both. */
    fun join(pages: List<List<String>>): String {
        val blocks = mutableListOf<String>()
        for (page in pages) {
            val texts = page.filter { it.isNotBlank() }
            blocks += if (texts.isNotEmpty() && texts.first() == blocks.lastOrNull()) texts.drop(1) else texts
        }
        return blocks.joinToString("\n")
    }

    /** [result] to put in the place of [selection], whose space around the text stays. */
    fun inPlaceOf(selection: String, result: String): String {
        if (selection.isBlank()) return result
        return selection.takeWhile { it.isWhitespace() } + result.trim() + selection.takeLastWhile { it.isWhitespace() }
    }
}
