package lib.editors.gbase.tools

/**
 * Whose text the formula bar has. Commands take a while: what is typed right after an arrow, Tab
 * or Enter is the next cell's, though the state still tells the last one's, and the next arrow
 * goes on from there.
 */
internal class CellBar {

    private var sent = 0
    private var target: Pair<Int, Int>? = null
    private var isTyping = false

    /** A command that makes another cell the active one is on its way. */
    var isMoving = false
        private set

    /** The bar is to show the active cell's text. */
    val showsCell get() = !isMoving && !isTyping

    /** The user changed the bar's text. */
    fun typed() {
        isTyping = true
    }

    fun drop() {
        isTyping = false
    }

    /** The text to enter, null if there is none; [cell]: what the active cell has. */
    fun pending(text: String, cell: String): String? = text.takeIf { isTyping && (isMoving || it != cell) }

    /** [pending], to enter it now: once. */
    fun take(text: String, cell: String): String? = pending(text, cell).also { isTyping = false }

    /** A command makes the cell at [col] and [row] the active one, or one that isn't known yet: for [arrived]. */
    fun leave(col: Int? = null, row: Int? = null): Int {
        isTyping = false
        isMoving = true
        target = if (col != null && row != null) col to row else null
        return ++sent
    }

    /** The command of [leave] is done. */
    fun arrived(move: Int) {
        if (move != sent) return
        isMoving = false
        target = null
    }

    /** The cell the user is in; [col] and [row]: the active one of the last state. */
    fun cell(col: Int, row: Int): Pair<Int, Int> = target ?: (col to row)
}
