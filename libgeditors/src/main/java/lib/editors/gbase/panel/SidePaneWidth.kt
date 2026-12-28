package lib.editors.gbase.panel

/**
 * How wide the panels beside the document are on large screens, in dp: what the divider between
 * the two is dragged to, [saved] from the last time (null if it never was). The document keeps
 * half of the screen at least.
 */
class SidePaneWidth(saved: Int?) {

    var wanted = saved ?: DEFAULT
        private set

    /** The width on a [screen] this wide. */
    fun on(screen: Int) = held(wanted, screen)

    /** Where the divider is while the finger asks for a [width]. */
    fun held(width: Int, screen: Int) = width.coerceIn(MIN, widest(screen))

    /** Let go at a [width]: it stays. */
    fun dropped(width: Int, screen: Int): Int {
        wanted = held(width, screen)
        return wanted
    }

    /** Tapped, not dragged: as wide as it can be, and then the first width again. */
    fun tapped(screen: Int): Int = dropped(if (on(screen) == widest(screen)) DEFAULT else widest(screen), screen)

    private fun widest(screen: Int) = (screen / 2).coerceIn(MIN, MAX)

    private companion object {
        const val MIN = 280
        const val DEFAULT = 360
        const val MAX = 640
    }
}
