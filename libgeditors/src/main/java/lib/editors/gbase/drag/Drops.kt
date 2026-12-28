package lib.editors.gbase.drag

/** What is done with something dragged that is let go over a document. */
enum class Drop { MOVE, PICTURE, PASTE }

object Drops {

    private val OTHERS = setOf("text/vnd.android.intent", "text/uri-list")

    /** Whether something of these [types] can go in a document: text and pictures, of any app. */
    fun takes(types: List<String>) = types.any { (it.startsWith("text/") || it.startsWith("image/")) && it !in OTHERS }

    /** [own]: from the same document, where text moves. Its pictures are moved with their own handles, and cells aren't. */
    fun of(own: Boolean, cells: Boolean, picture: Boolean): Drop? = when {
        own -> Drop.MOVE.takeUnless { cells || picture }
        picture -> Drop.PICTURE
        else -> Drop.PASTE
    }

    /** How [text] starts, for what the finger takes along. */
    fun label(text: String, room: Int = 40): String {
        val whole = text.trim()
        val line = whole.lineSequence().first().substringBefore('\t').trim()
        return if (line.length > room) line.take(room).trimEnd() + "…" else if (line.length < whole.length) "$line…" else line
    }
}
