package lib.editors.gbase.show

import kotlin.math.max
import kotlin.math.min

/**
 * The part of a layer an effect shows at a moment, in the layer's own size (from 0 to 1): what is in
 * [shapes], or what isn't where [isHidden]. As sdkjs draws them on a web page. Without Android's classes.
 */
class LayerMask private constructor(
    val shapes: List<Shape>, val isHidden: Boolean = false,
    /** For effects that are no shape. */
    val opacity: Double = 1.0,
    /** The layer comes from beside its place, by so much of its width and height. */
    val shiftX: Double = 0.0, val shiftY: Double = 0.0
) {

    sealed interface Shape
    data class Box(val left: Double, val top: Double, val right: Double, val bottom: Double) : Shape
    /** Around the middle, by its half width and height. */
    data class Oval(val x: Double, val y: Double) : Shape
    data class Diamond(val x: Double, val y: Double) : Shape
    /** From the middle, from an angle (degrees, 0 at the top, clockwise) over another. */
    data class Slice(val from: Double, val sweep: Double) : Shape

    companion object {
        private const val ROWS = 6
        private const val STAIRS = 16
        private const val GRAINS = 24
        private const val BARS = 100
        // Of a circle that covers the corners
        private const val CORNERS = 0.7072

        fun of(mask: SlideMotion.Mask): LayerMask {
            val t = mask.time.coerceIn(0.0, 1.0)
            // What the shapes show grows; an effect of leaving hides them instead
            fun grows(vararg shapes: Shape) = LayerMask(shapes.toList(), isHidden = mask.isOut)
            fun growsOf(shapes: List<Shape>) = LayerMask(shapes, isHidden = mask.isOut)
            // What they hide shrinks
            fun shrinks(vararg shapes: Shape) = LayerMask(shapes.toList(), isHidden = !mask.isOut)
            // These go back the same way
            val shown = if (mask.isOut) 1 - t else t
            fun middle(size: Double) = (1 - size) / 2 to (1 + size) / 2
            return when (mask.name) {
                "wipeLeft" -> grows(Box(0.0, 0.0, t, 1.0))
                "wipeRight" -> grows(Box(1 - t, 0.0, 1.0, 1.0))
                "wipeTop" -> grows(Box(0.0, 0.0, 1.0, t))
                "wipeBottom" -> grows(Box(0.0, 1 - t, 1.0, 1.0))
                "bandColumnOut" -> middle(t).let { (from, to) -> grows(Box(from, 0.0, to, 1.0)) }
                "bandColumnIn" -> middle(1 - t).let { (from, to) -> shrinks(Box(from, 0.0, to, 1.0)) }
                "bandRowOut" -> middle(t).let { (from, to) -> grows(Box(0.0, from, 1.0, to)) }
                "bandRowIn" -> middle(1 - t).let { (from, to) -> shrinks(Box(0.0, from, 1.0, to)) }
                "boxOut" -> middle(t).let { (from, to) -> grows(Box(from, from, to, to)) }
                "boxIn" -> middle(1 - t).let { (from, to) -> shrinks(Box(from, from, to, to)) }
                "circleOut" -> grows(Oval(t * CORNERS, t * CORNERS))
                "circleIn" -> shrinks(Oval((1 - t) * CORNERS, (1 - t) * CORNERS))
                "diamondOut" -> grows(Diamond(t, t))
                "diamondIn" -> shrinks(Diamond(1 - t, 1 - t))
                "plusOut" -> middle(t).let { (from, to) -> grows(Box(from, 0.0, to, 1.0), Box(0.0, from, 1.0, to)) }
                "plusIn" -> ((1 - t) / 2).let { side ->
                    // The corners come first
                    val far = t / 2
                    if (side <= 0) LayerMask(listOf(WHOLE), isHidden = mask.isOut)
                    else grows(Box(0.0, 0.0, far, far), Box(1 - far, 0.0, 1.0, far), Box(0.0, 1 - far, far, 1.0), Box(1 - far, 1 - far, 1.0, 1.0))
                }
                "blindsRows" -> LayerMask(List(ROWS) { Box(0.0, it / ROWS.toDouble(), 1.0, (it + shown) / ROWS) })
                "blindsColumns" -> LayerMask(List(ROWS) { Box(it / ROWS.toDouble(), 0.0, (it + shown) / ROWS, 1.0) })
                "checkerRows" -> LayerMask(checkers(shown).map { (row, from, to) -> Box(from, row / ROWS.toDouble(), to, (row + 1.0) / ROWS) })
                "checkerColumns" -> LayerMask(checkers(shown).map { (column, from, to) -> Box(column / ROWS.toDouble(), from, (column + 1.0) / ROWS, to) })
                "barsRows" -> LayerMask(bars(shown).map { Box(0.0, it / BARS.toDouble(), 1.0, (it + 1.0) / BARS) })
                "barsColumns" -> LayerMask(bars(shown).map { Box(it / BARS.toDouble(), 0.0, (it + 1.0) / BARS, 1.0) })
                "dissolve" -> LayerMask(grains(shown))
                // Stairs from a corner, named by where they go
                "stripsDownLeft" -> growsOf(stairs(t).map { (row, width) -> Box(1 - width, row, 1.0, row + 1.0 / STAIRS) })
                "stripsDownRight" -> growsOf(stairs(t).map { (row, width) -> Box(0.0, row, width, row + 1.0 / STAIRS) })
                "stripsUpLeft" -> growsOf(stairs(t).map { (row, width) -> Box(1 - width, 1 - row - 1.0 / STAIRS, 1.0, 1 - row) })
                "stripsUpRight" -> growsOf(stairs(t).map { (row, width) -> Box(0.0, 1 - row - 1.0 / STAIRS, width, 1 - row) })
                "wedge" -> grows(Slice(-180 * t, 360 * t))
                "wheel1", "wheel2", "wheel3", "wheel4", "wheel8" -> mask.name.last().digitToInt().let { spokes ->
                    growsOf(List(spokes) { Slice(it * 360.0 / spokes, t * 360 / spokes) })
                }
                "slideTop" -> LayerMask(listOf(WHOLE), shiftY = t - 1)
                "slideBottom" -> LayerMask(listOf(WHOLE), shiftY = 1 - t)
                "slideLeft" -> LayerMask(listOf(WHOLE), shiftX = t - 1)
                "slideRight" -> LayerMask(listOf(WHOLE), shiftX = 1 - t)
                else -> LayerMask(listOf(WHOLE), opacity = shown)
            }
        }

        private val WHOLE = Box(0.0, 0.0, 1.0, 1.0)

        // The cells of a row grow from their start; every second row begins half a cell later
        private fun checkers(shown: Double) = (0 until ROWS).flatMap { row ->
            val cell = 1.0 / (ROWS - 2)
            val first = if (row % 2 == 0) 0.0 else -cell / 2
            (0 until ROWS).mapNotNull { number ->
                val from = first + number * cell
                Triple(row, max(from, 0.0), min(from + cell * shown, 1.0)).takeIf { it.third > it.second }
            }
        }

        // The same ones each time: a step can be drawn again
        private fun mixed(number: Int, count: Int) = (number * 61 + 37) % count
        private fun bars(shown: Double) = (0 until BARS).filter { mixed(it, BARS) < shown * BARS }

        private fun grains(shown: Double): List<Box> {
            val size = 1.0 / GRAINS
            return (0 until GRAINS * GRAINS).filter { mixed(it, GRAINS * GRAINS) < shown * GRAINS * GRAINS }
                .map { Box(it % GRAINS * size, it / GRAINS * size, (it % GRAINS + 1) * size, (it / GRAINS + 1) * size) }
        }

        private fun stairs(t: Double) = (0 until STAIRS).mapNotNull { step ->
            val row = step / STAIRS.toDouble()
            (row to (2 * t - row).coerceIn(0.0, 1.0)).takeIf { it.second > 0 }
        }
    }
}
