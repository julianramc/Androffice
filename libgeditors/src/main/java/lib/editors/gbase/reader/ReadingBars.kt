package lib.editors.gbase.reader

/**
 * Whether the bars around a document are hidden while it is read: they go when reading on and
 * come back when scrolling back, at the document's start and with a tap ([show]).
 * [distance]: how far to scroll in one direction for it (pixels).
 */
class ReadingBars(private val distance: Float) {

    var hidden = false
        private set

    /** Only while reading: not when editing, searching or with something open over the document. */
    var enabled = false
        set(value) {
            field = value
            if (!value) hidden = false
            scrolled = 0f
        }

    // In the current direction
    private var scrolled = 0f

    /**
     * Scrolled by [dy], as far as there was room, to [position], [end] being the last one; true if
     * [hidden] changed.
     */
    fun onScroll(dy: Float, position: Float, end: Float): Boolean {
        if (!enabled || dy == 0f) return false
        scrolled = if (dy > 0 == scrolled > 0) scrolled + dy else dy
        val hide = when {
            // Too short to read on: the bars' room is most of what there is to scroll
            position <= 0f || !hidden && end < SHORTEST * distance -> false
            scrolled >= distance -> true
            scrolled <= -distance -> false
            else -> hidden
        }
        return set(hide)
    }

    fun show(): Boolean = set(false)

    private fun set(hide: Boolean): Boolean {
        if (hide == hidden) return false
        hidden = hide
        scrolled = 0f
        return true
    }

    private companion object {
        const val SHORTEST = 5
    }
}

/** A heading of a document and where it is ([page] -1: nowhere known). */
data class Chapter(val title: String, val page: Int, val yMm: Float)

/** The heading that the place [yMm] on [page] is under. */
fun chapterAt(chapters: List<Chapter>, page: Int, yMm: Float): String? =
    chapters.lastOrNull { it.page in 0 until page || it.page == page && it.yMm <= yMm }?.title
