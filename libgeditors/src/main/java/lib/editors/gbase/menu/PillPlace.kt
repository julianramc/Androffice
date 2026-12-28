package lib.editors.gbase.menu

/** What is selected, in pixels of the view. */
data class PillArea(val left: Int, val top: Int, val right: Int, val bottom: Int)

data class PillPlace(val x: Int, val y: Int)

/**
 * Where the pill with the actions for a selection goes: above it, below it without room there,
 * or near the view's top when the selection fills the view; always inside the view's sides.
 */
fun pillPlace(selected: PillArea, pillWidth: Int, pillHeight: Int, viewWidth: Int, viewHeight: Int, gap: Int): PillPlace {
    val x = ((selected.left + selected.right - pillWidth) / 2).coerceAtMost(viewWidth - gap - pillWidth).coerceAtLeast(gap)
    val above = selected.top - gap - pillHeight
    val below = selected.bottom + gap
    val y = when {
        above >= gap && above + pillHeight <= viewHeight -> above
        below >= gap && below + pillHeight <= viewHeight - gap -> below
        else -> gap
    }
    return PillPlace(x, y)
}

/** How many of the [dots] with colours fit in [width] beside the [buttons]. */
fun dotsThatFit(dots: Int, dot: Int, buttons: Int, width: Int): Int = ((width - buttons) / dot).coerceIn(0, dots)
