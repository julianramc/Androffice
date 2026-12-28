package lib.editors.gbase.tools

import kotlin.math.abs

/** The part of a picture chosen while cropping, from 0 to 1 of it; [pictureRatio] is the whole one's width by its height. */
internal data class CropBox(val left: Double, val top: Double, val right: Double, val bottom: Double, val pictureRatio: Double) {

    enum class Grab(val x: Int, val y: Int) {
        TOP_LEFT(-1, -1), TOP(0, -1), TOP_RIGHT(1, -1), LEFT(-1, 0), INSIDE(0, 0), RIGHT(1, 0), BOTTOM_LEFT(-1, 1), BOTTOM(0, 1), BOTTOM_RIGHT(1, 1)
    }

    val width get() = right - left
    val height get() = bottom - top

    /** The part's own width by its height, as it is seen. */
    val ratio get() = width * pictureRatio / height

    val isWhole get() = left <= 0 && top <= 0 && right >= 1 && bottom >= 1

    /** What is at a point, within a [reachX] and [reachY] of the lines; null outside. */
    fun at(x: Double, y: Double, reachX: Double, reachY: Double): Grab? {
        if (x < left - reachX || x > right + reachX || y < top - reachY || y > bottom + reachY) return null
        fun side(at: Double, from: Double, to: Double, reach: Double) = when {
            abs(at - from) <= reach && abs(at - from) <= abs(at - to) -> -1
            abs(at - to) <= reach -> 1
            else -> 0
        }
        val sideX = side(x, left, right, reachX)
        val sideY = side(y, top, bottom, reachY)
        return Grab.entries.first { it.x == sideX && it.y == sideY }
    }

    /** With what is held [dx], [dy] further; [keep] is the ratio its corners and sides keep. */
    fun moved(grab: Grab, dx: Double, dy: Double, keep: Double? = null): CropBox {
        if (grab == Grab.INSIDE) {
            val x = dx.coerceIn(-left, 1 - right)
            val y = dy.coerceIn(-top, 1 - bottom)
            return copy(left = left + x, right = right + x, top = top + y, bottom = bottom + y)
        }
        val free = copy(
            left = if (grab.x < 0) (left + dx).coerceIn(0.0, right - LEAST) else left,
            right = if (grab.x > 0) (right + dx).coerceIn(left + LEAST, 1.0) else right,
            top = if (grab.y < 0) (top + dy).coerceIn(0.0, bottom - LEAST) else top,
            bottom = if (grab.y > 0) (bottom + dy).coerceIn(top + LEAST, 1.0) else bottom
        )
        if (keep == null) return free
        // The height a width has with the ratio, both as shares of the picture
        val heightByWidth = pictureRatio / keep
        // How large it can be from the corner or the side that stays
        val roomX = if (grab.x < 0) right else if (grab.x > 0) 1 - left else 1.0
        val roomY = if (grab.y < 0) bottom else if (grab.y > 0) 1 - top else 1.0
        val wanted = if (grab.x == 0) free.height / heightByWidth else if (grab.y == 0 || free.width * heightByWidth <= free.height) free.width else free.height / heightByWidth
        val newWidth = minOf(wanted, roomX, roomY / heightByWidth)
        val newHeight = newWidth * heightByWidth
        // A side keeps the middle of the other direction, moved in where the picture ends
        val x = if (grab.x < 0) right - newWidth else if (grab.x > 0) left else ((left + right - newWidth) / 2).coerceIn(0.0, 1 - newWidth)
        val y = if (grab.y < 0) bottom - newHeight else if (grab.y > 0) top else ((top + bottom - newHeight) / 2).coerceIn(0.0, 1 - newHeight)
        return copy(left = x, right = x + newWidth, top = y, bottom = y + newHeight)
    }

    /** The largest part with a [ratio] around the middle of this one, within it. */
    fun shaped(ratio: Double): CropBox {
        val heightByWidth = pictureRatio / ratio
        val newWidth = minOf(width, height / heightByWidth)
        val newHeight = newWidth * heightByWidth
        val x = (left + right - newWidth) / 2
        val y = (top + bottom - newHeight) / 2
        return copy(left = x, right = x + newWidth, top = y, bottom = y + newHeight)
    }

    private companion object {
        const val LEAST = 0.05
    }
}
