package lib.editors.gbase.panel

import kotlin.math.abs

/** How much of the screen a panel over the document takes. */
enum class PanelHeight(val part: Float) { COMPACT(0.35f), HALF(0.55f), FULL(0.9f) }

/**
 * The heights of the panels over the document, which are dragged by their handle: they stay at one
 * of three, and the next panel opens at the one the last was left at.
 */
class PanelHeights {

    var height = PanelHeight.HALF
        private set

    /** Let go at a [part] of the screen, at a [speed] in parts a second (up is more than 0); null closes it. */
    fun dropped(part: Float, speed: Float): PanelHeight? {
        val target = when {
            speed > THROWN -> PanelHeight.entries.firstOrNull { it.part > part } ?: PanelHeight.FULL
            speed < -THROWN -> PanelHeight.entries.lastOrNull { it.part < part }
            part < PanelHeight.COMPACT.part * CLOSES -> null
            else -> PanelHeight.entries.minBy { abs(it.part - part) }
        }
        return target?.also { height = it }
    }

    /** The next height; after the last, the first. */
    fun tapped(): PanelHeight {
        height = PanelHeight.entries[(height.ordinal + 1) % PanelHeight.entries.size]
        return height
    }

    companion object {
        private const val THROWN = 0.8f
        private const val CLOSES = 0.6f

        /** Where a panel is while the finger is at a [part] of the screen. */
        fun held(part: Float) = part.coerceIn(0.05f, PanelHeight.FULL.part)
    }
}
