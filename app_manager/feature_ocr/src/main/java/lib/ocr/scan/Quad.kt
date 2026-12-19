package lib.ocr.scan

import lib.ocr.text.PictureSize
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/** A point on a picture, in pixels. */
data class Point(val x: Float, val y: Float) {
    fun distanceTo(other: Point) = hypot(x - other.x, y - other.y)
}

/** The four corners of a sheet on a photo, clockwise from the top left. */
data class Quad(val topLeft: Point, val topRight: Point, val bottomRight: Point, val bottomLeft: Point) {

    val points get() = listOf(topLeft, topRight, bottomRight, bottomLeft)

    /** The size of the sheet once straightened: its longest sides, and at most [maxSide] pixels. */
    fun straightSize(maxSide: Int): PictureSize {
        val width = maxOf(topLeft.distanceTo(topRight), bottomLeft.distanceTo(bottomRight))
        val height = maxOf(topLeft.distanceTo(bottomLeft), topRight.distanceTo(bottomRight))
        val scale = minOf(1f, maxSide / maxOf(width, height, 1f))
        return PictureSize(maxOf(1, (width * scale).roundToInt()), maxOf(1, (height * scale).roundToInt()))
    }

    /** The corner nearest to [from] at [to], kept on the picture ([width] x [height]). */
    fun moveNearest(from: Point, to: Point, width: Int, height: Int): Quad {
        val moved = Point(to.x.coerceIn(0f, width.toFloat()), to.y.coerceIn(0f, height.toFloat()))
        val nearest = points.indices.minBy { points[it].distanceTo(from) }
        val corners = points.toMutableList().apply { this[nearest] = moved }
        return Quad(corners[0], corners[1], corners[2], corners[3])
    }

    fun scaled(factor: Float) = Quad(topLeft * factor, topRight * factor, bottomRight * factor, bottomLeft * factor)

    /** The same corners once the picture, [height] pixels high, is turned a quarter to the right. */
    fun turnedRight(height: Int) = ordered(points.map { Point(height - it.y, it.x) })

    private operator fun Point.times(factor: Float) = Point(x * factor, y * factor)

    companion object {

        fun whole(width: Int, height: Int) =
            Quad(Point(0f, 0f), Point(width.toFloat(), 0f), Point(width.toFloat(), height.toFloat()), Point(0f, height.toFloat()))

        /** Four corners in any order, clockwise from the top left. */
        fun ordered(corners: List<Point>): Quad {
            require(corners.size == 4)
            val centerX = corners.sumOf { it.x.toDouble() } / 4
            val centerY = corners.sumOf { it.y.toDouble() } / 4
            // Pictures count down from the top: a growing angle goes clockwise
            val around = corners.sortedBy { atan2(it.y - centerY, it.x - centerX) }
            val first = around.indices.minBy { around[it].x + around[it].y }
            val clockwise = List(4) { around[(first + it) % 4] }
            return Quad(clockwise[0], clockwise[1], clockwise[2], clockwise[3])
        }
    }
}

/** How a picture fits in a view, centered: to go from the view's points to the picture's and back. */
data class Fit(val scale: Float, val left: Float, val top: Float) {

    fun toPicture(point: Point) = Point((point.x - left) / scale, (point.y - top) / scale)

    fun toView(point: Point) = Point(point.x * scale + left, point.y * scale + top)

    companion object {
        fun of(pictureWidth: Int, pictureHeight: Int, viewWidth: Float, viewHeight: Float): Fit {
            val scale = minOf(viewWidth / maxOf(pictureWidth, 1), viewHeight / maxOf(pictureHeight, 1))
            return Fit(scale, (viewWidth - pictureWidth * scale) / 2, (viewHeight - pictureHeight * scale) / 2)
        }
    }
}
