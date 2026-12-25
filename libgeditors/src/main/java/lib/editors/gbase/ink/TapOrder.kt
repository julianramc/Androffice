package lib.editors.gbase.ink

/**
 * A tool that is tapped counts for what the pen does next. Android delivers a tap's click after
 * the finger is lifted, behind what waits on the screen's thread, and a pen that touches right
 * then comes first: it would still draw with the last tool.
 */
class TapOrder {

    private var tapped: (() -> Unit)? = null
    // Done before its click, which is still to come
    private var early: (() -> Unit)? = null

    /** The finger was lifted from a tool that does [action]: its click follows. */
    fun lifted(action: () -> Unit) {
        tapped = action
        early = null
    }

    /** The click of a tool, or one without a touch (a keyboard, a screen reader). */
    fun clicked(action: () -> Unit) {
        tapped = null
        val isDone = early === action
        early = null
        if (!isDone) action()
    }

    /** The pen touches: does what was tapped and has no click yet. True if there was something. */
    fun finish(): Boolean {
        val action = tapped ?: return false
        tapped = null
        early = action
        action()
        return true
    }

    /** All that waited at [finish] was delivered: a click that hasn't come won't. */
    fun delivered() {
        early = null
    }
}
