package lib.editors.gbase.page

import lib.editors.base.engine.PageRuler
import lib.editors.base.engine.TabStop
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round

/**
 * The ruler of a page: where its handles are and what dragging one changes. Places are in mm from
 * the page's left edge (its top edge for the top and bottom margins); they go by quarter
 * centimeters.
 */
internal class RulerModel(val ruler: PageRuler) {

    enum class Handle { FIRST_LINE, LEFT, RIGHT, TAB, MARGIN_LEFT, MARGIN_RIGHT, MARGIN_TOP, MARGIN_BOTTOM }

    /** A handle; [tab] is the index of a tab. */
    data class Grab(val handle: Handle, val tab: Int = -1)

    /** What the document gets. */
    sealed class Change {
        data class Indents(val left: Double, val right: Double, val first: Double) : Change()
        data class Tabs(val tabs: List<TabStop>) : Change()
        data class Margins(val left: Double, val top: Double, val right: Double, val bottom: Double) : Change()
    }

    fun place(grab: Grab): Double = when (grab.handle) {
        Handle.FIRST_LINE -> ruler.left + ruler.indentLeft + ruler.first
        Handle.LEFT -> ruler.left + ruler.indentLeft
        Handle.RIGHT -> ruler.right - ruler.indentRight
        Handle.TAB -> ruler.left + ruler.tabs[grab.tab].atMm
        Handle.MARGIN_LEFT -> ruler.pageLeft
        Handle.MARGIN_RIGHT -> ruler.pageRight
        Handle.MARGIN_TOP -> ruler.top
        Handle.MARGIN_BOTTOM -> ruler.bottom
    }

    /**
     * The handle a finger at [mm] takes: the first line's in the [upper] half; the indents and
     * tabs in the lower one; then the margins.
     */
    fun at(mm: Double, upper: Boolean, reachMm: Double): Grab? {
        fun nearest(grabs: List<Grab>) = grabs.minByOrNull { abs(place(it) - mm) }?.takeIf { abs(place(it) - mm) <= reachMm }
        val handles = if (upper) listOf(Grab(Handle.FIRST_LINE)) else listOf(Grab(Handle.LEFT), Grab(Handle.RIGHT)) + ruler.tabs.indices.map { Grab(Handle.TAB, it) }
        return nearest(handles) ?: nearest(listOf(Grab(Handle.MARGIN_LEFT), Grab(Handle.MARGIN_RIGHT)))
    }

    /** The document's change when the handle goes to [mm]. */
    fun moved(grab: Grab, mm: Double): Change {
        val left = ruler.indentLeft
        val right = ruler.indentRight
        val first = ruler.first
        val room = ruler.right - ruler.left - LEAST_MM
        return when (grab.handle) {
            Handle.FIRST_LINE -> Change.Indents(left, right, snap(mm - ruler.left).coerceIn(-ruler.left, maxOf(-ruler.left, room - right)) - left)
            Handle.LEFT -> Change.Indents(snap(mm - ruler.left).coerceIn(-ruler.left - minOf(0.0, first), maxOf(-ruler.left - minOf(0.0, first), room - right)), right, first)
            Handle.RIGHT -> Change.Indents(left, snap(ruler.right - mm).coerceIn(ruler.right - ruler.width, maxOf(ruler.right - ruler.width, room - left)), first)
            Handle.TAB -> Change.Tabs(ruler.tabs.mapIndexed { index, tab -> if (index == grab.tab) tab.copy(atMm = snap(mm - ruler.left).coerceIn(0.0, ruler.width)) else tab }.sortedBy { it.atMm })
            Handle.MARGIN_LEFT -> margins(left = snap(mm).coerceIn(0.0, ruler.pageRight - LEAST_MM))
            Handle.MARGIN_RIGHT -> margins(right = snap(ruler.width - mm).coerceIn(0.0, ruler.width - ruler.pageLeft - LEAST_MM))
            Handle.MARGIN_TOP -> margins(top = snap(mm).coerceIn(0.0, ruler.bottom - LEAST_MM))
            Handle.MARGIN_BOTTOM -> margins(bottom = snap(ruler.height - mm).coerceIn(0.0, ruler.height - ruler.top - LEAST_MM * 3))
        }
    }

    private fun margins(
        left: Double = ruler.pageLeft, top: Double = ruler.top, right: Double = ruler.width - ruler.pageRight, bottom: Double = ruler.height - ruler.bottom
    ) = Change.Margins(left, top, right, bottom)

    /** A new tab at [mm]; null outside of the text. */
    fun withTab(mm: Double): Change.Tabs? {
        val at = snap(mm - ruler.left)
        if (at <= 0 || at >= ruler.right - ruler.left) return null
        return Change.Tabs((ruler.tabs.filter { abs(it.atMm - at) > STEP_MM / 2 } + TabStop(at, TabStop.LEFT)).sortedBy { it.atMm })
    }

    fun withoutTab(index: Int) = Change.Tabs(ruler.tabs.filterIndexed { i, _ -> i != index })

    fun withTabType(index: Int, type: Int) = Change.Tabs(ruler.tabs.mapIndexed { i, tab -> if (i == index) tab.copy(type = type) else tab })

    /** The ruler as it is after a change, to show it while a handle is dragged. */
    fun after(change: Change): RulerModel = RulerModel(
        when (change) {
            is Change.Indents -> ruler.copy(indentLeft = change.left, indentRight = change.right, first = change.first)
            is Change.Tabs -> ruler.copy(tabs = change.tabs)
            is Change.Margins -> {
                val pageRight = ruler.width - change.right
                ruler.copy(
                    left = if (ruler.left == ruler.pageLeft) change.left else ruler.left, right = if (ruler.right == ruler.pageRight) pageRight else ruler.right,
                    pageLeft = change.left, pageRight = pageRight, top = change.top, bottom = ruler.height - change.bottom
                )
            }
        }
    )

    private fun snap(mm: Double) = round(mm / STEP_MM) * STEP_MM + 0.0

    companion object {
        const val STEP_MM = 2.5
        // Text needs some room
        private const val LEAST_MM = 10.0

        /** The centimeters from [zeroMm] on that are between two places, for their numbers and lines. */
        fun centimeters(zeroMm: Double, fromMm: Double, toMm: Double): List<Int> =
            (ceil((fromMm - zeroMm) / 10).toInt()..floor((toMm - zeroMm) / 10).toInt()).toList()

        /** Millimeters as centimeters, with [point] before what is less than one. */
        fun text(mm: Double, point: Char): String {
            val hundredths = round(mm * 10).toLong()
            val rest = abs(hundredths % 100).toString().padStart(2, '0').trimEnd('0')
            return (if (hundredths < 0 && hundredths > -100) "-" else "") + hundredths / 100 + if (rest.isEmpty()) "" else "$point$rest"
        }
    }
}
