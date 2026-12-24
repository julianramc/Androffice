package lib.editors.gbase.ink

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin

/**
 * The clean shape a hand-drawn stroke means, when the pen is held still at its end: a straight
 * line, an arrow, a rectangle, a triangle, another polygon or an ellipse. Curves as [StrokeFitter]'s.
 */
object ShapeGuess {

    /** The shape of the stroke's [points] (x, y pairs, millimeters), or null if it is none. */
    fun guess(points: DoubleArray): DoubleArray? {
        val length = InkGeometry.length(points)
        if (points.size < 6 || length < MIN_LENGTH) return null
        val line = resampled(points, length)
        line(line, length)?.let { return it }
        val bounds = InkGeometry.bounds(line)
        val size = max(bounds[2] - bounds[0], bounds[3] - bounds[1])
        val gap = hypot(line[line.size - 2] - line[0], line[line.size - 1] - line[1])
        if (gap > size * CLOSED_GAP) return arrow(line, length)
        // Closed: what fits better, the ellipse or straight sides
        val corners = corners(line, size)
        val ellipse = ellipse(line)
        val ellipseError = error(line, StrokeFitter.flatten(ellipse, 16)) / size
        if (corners != null) {
            val polygon = polygon(squared(corners))
            val polygonError = error(line, StrokeFitter.flatten(polygon, 1)) / size
            if (polygonError < CLOSED_ERROR && polygonError < ellipseError) return polygon
        }
        return ellipse.takeIf { ellipseError < CLOSED_ERROR }
    }

    private fun line(points: DoubleArray, length: Double): DoubleArray? {
        val x0 = points[0]
        val y0 = points[1]
        var x1 = points[points.size - 2]
        var y1 = points[points.size - 1]
        val direct = hypot(x1 - x0, y1 - y0)
        if (direct < length * STRAIGHT || error(points, doubleArrayOf(x0, y0, x1, y1), worst = true) > max(direct * LINE_ERROR, 0.8)) return null
        // Nearly level or upright: exactly
        val angle = atan2(y1 - y0, x1 - x0)
        val right = round(angle / (PI / 2)) * (PI / 2)
        if (abs(angle - right) < SNAP_ANGLE) {
            x1 = x0 + direct * cos(right)
            y1 = y0 + direct * sin(right)
        }
        return StrokeFitter.line(x0, y0, x1, y1)
    }

    // A straight shaft with a "V" at its end, drawn in one stroke
    private fun arrow(points: DoubleArray, length: Double): DoubleArray? {
        val x0 = points[0]
        val y0 = points[1]
        val tip = (0 until points.size / 2).maxByOrNull { hypot(points[2 * it] - x0, points[2 * it + 1] - y0) } ?: return null
        val shaft = points.copyOfRange(0, 2 * tip + 2)
        val tx = points[2 * tip]
        val ty = points[2 * tip + 1]
        val shaftLength = hypot(tx - x0, ty - y0)
        val head = length * (1 - tip / (points.size / 2 - 1.0))
        if (shaftLength < MIN_LENGTH || head < shaftLength * 0.12 || head > shaftLength * 1.6) return null
        if (error(shaft, doubleArrayOf(x0, y0, tx, ty), worst = true) > max(shaftLength * LINE_ERROR, 0.8)) return null
        // The head stays on both sides of the shaft, near its tip
        var left = 0.0
        var right = 0.0
        for (i in tip until points.size / 2) {
            val px = points[2 * i] - x0
            val py = points[2 * i + 1] - y0
            val side = ((tx - x0) * py - (ty - y0) * px) / shaftLength
            left = min(left, side)
            right = max(right, side)
            if ((px * (tx - x0) + py * (ty - y0)) / shaftLength < shaftLength * 0.4) return null
        }
        val wing = shaftLength * 0.05
        if (left > -wing || right < wing) return null
        val angle = snapped(atan2(ty - y0, tx - x0))
        val endX = x0 + shaftLength * cos(angle)
        val endY = y0 + shaftLength * sin(angle)
        val size = min(shaftLength * 0.3, 6.0)
        val curves = StrokeFitter.line(x0, y0, endX, endY).toMutableList()
        fun lineTo(x: Double, y: Double) {
            val fromX = curves[curves.size - 2]
            val fromY = curves[curves.size - 1]
            curves += StrokeFitter.line(fromX, fromY, x, y).drop(2)
        }
        for (turn in listOf(-1, 1)) {
            lineTo(endX - size * cos(angle + turn * ARROW_ANGLE), endY - size * sin(angle + turn * ARROW_ANGLE))
            if (turn < 0) lineTo(endX, endY)
        }
        // Back to the tip before the second wing; it ends there
        return curves.toDoubleArray()
    }

    private fun snapped(angle: Double): Double {
        val right = round(angle / (PI / 2)) * (PI / 2)
        return if (abs(angle - right) < SNAP_ANGLE) right else angle
    }

    // The corners of a closed line of 3 to 6 straight sides, or null
    private fun corners(points: DoubleArray, size: Double): List<DoubleArray>? {
        val count = points.size / 2
        // The farthest point from the start and from there again: two corners or places on sides
        val far = (0 until count).maxByOrNull { hypot(points[2 * it] - points[0], points[2 * it + 1] - points[1]) } ?: return null
        val start = (0 until count).maxByOrNull { hypot(points[2 * it] - points[2 * far], points[2 * it + 1] - points[2 * far + 1]) } ?: return null
        // Around from the corner found
        val around = DoubleArray(2 * count + 2) { points[(2 * start + it) % (2 * count)] }
        val kept = mutableListOf(0)
        simplify(around, 0, count, size * CORNER_ERROR, kept)
        kept += count
        val corners = kept.distinct().sorted().dropLast(1).map { doubleArrayOf(around[2 * it], around[2 * it + 1]) }.toMutableList()
        // Corners cut short: two near each other are one
        var i = 0
        while (i < corners.size && corners.size > 3) {
            val next = corners[(i + 1) % corners.size]
            if (hypot(next[0] - corners[i][0], next[1] - corners[i][1]) < size * NEAR_CORNERS) {
                corners[i] = doubleArrayOf((corners[i][0] + next[0]) / 2, (corners[i][1] + next[1]) / 2)
                corners.removeAt((i + 1) % corners.size)
            } else {
                i++
            }
        }
        // And one on a straight side is none
        i = 0
        while (i < corners.size && corners.size > 3) {
            val before = corners[(i + corners.size - 1) % corners.size]
            val after = corners[(i + 1) % corners.size]
            val turn = abs(turn(before, corners[i], after))
            if (turn < MIN_CORNER_TURN) corners.removeAt(i) else i++
        }
        return corners.takeIf { it.size in 3..6 }
    }

    private fun turn(a: DoubleArray, b: DoubleArray, c: DoubleArray): Double {
        var turn = atan2(c[1] - b[1], c[0] - b[0]) - atan2(b[1] - a[1], b[0] - a[0])
        while (turn > PI) turn -= 2 * PI
        while (turn < -PI) turn += 2 * PI
        return turn
    }

    // Ramer, Douglas and Peucker's
    private fun simplify(points: DoubleArray, first: Int, last: Int, tolerance: Double, kept: MutableList<Int>) {
        if (last - first < 2) return
        val chord = doubleArrayOf(points[2 * first], points[2 * first + 1], points[2 * last], points[2 * last + 1])
        var worst = tolerance
        var split = -1
        for (i in first + 1 until last) {
            val distance = InkGeometry.distance(points[2 * i], points[2 * i + 1], chord)
            if (distance > worst) {
                worst = distance
                split = i
            }
        }
        if (split < 0) return
        simplify(points, first, split, tolerance, kept)
        kept += split
        simplify(points, split, last, tolerance, kept)
    }

    // Four corners with nearly right angles become a rectangle, level if it nearly is
    private fun squared(corners: List<DoubleArray>): List<DoubleArray> {
        if (corners.size != 4) return corners
        val turns = (0..3).map { abs(turn(corners[(it + 3) % 4], corners[it], corners[(it + 1) % 4])) }
        if (turns.any { abs(it - PI / 2) > RIGHT_ANGLE_ERROR }) return corners
        val centerX = corners.sumOf { it[0] } / 4
        val centerY = corners.sumOf { it[1] } / 4
        // The sides' direction, as if all went the first's way
        var sx = 0.0
        var sy = 0.0
        for (i in 0..3) {
            val next = corners[(i + 1) % 4]
            val dx = next[0] - corners[i][0]
            val dy = next[1] - corners[i][1]
            val quarter = 4 * atan2(dy, dx)
            val length = hypot(dx, dy)
            sx += length * cos(quarter)
            sy += length * sin(quarter)
        }
        val angle = snapped(atan2(sy, sx) / 4)
        val ux = cos(angle)
        val uy = sin(angle)
        val halfWidth = corners.sumOf { abs((it[0] - centerX) * ux + (it[1] - centerY) * uy) } / 4
        val halfHeight = corners.sumOf { abs((it[1] - centerY) * ux - (it[0] - centerX) * uy) } / 4
        // Nearly a square
        val even = abs(halfWidth - halfHeight) < max(halfWidth, halfHeight) * EVEN
        val w = if (even) (halfWidth + halfHeight) / 2 else halfWidth
        val h = if (even) (halfWidth + halfHeight) / 2 else halfHeight
        return listOf(-1 to -1, 1 to -1, 1 to 1, -1 to 1).map { (a, b) ->
            doubleArrayOf(centerX + a * w * ux - b * h * uy, centerY + a * w * uy + b * h * ux)
        }
    }

    private fun polygon(corners: List<DoubleArray>): DoubleArray {
        val curves = mutableListOf(corners[0][0], corners[0][1])
        for (i in corners.indices) {
            val next = corners[(i + 1) % corners.size]
            curves += StrokeFitter.line(corners[i][0], corners[i][1], next[0], next[1]).drop(2)
        }
        return curves.toDoubleArray()
    }

    // The ellipse of the line's center and spread (its second moments), a circle if it nearly is
    private fun ellipse(points: DoubleArray): DoubleArray {
        val count = points.size / 2
        var cx = 0.0
        var cy = 0.0
        for (i in 0 until count) {
            cx += points[2 * i] / count
            cy += points[2 * i + 1] / count
        }
        var xx = 0.0
        var yy = 0.0
        var xy = 0.0
        for (i in 0 until count) {
            val dx = points[2 * i] - cx
            val dy = points[2 * i + 1] - cy
            xx += dx * dx
            yy += dy * dy
            xy += dx * dy
        }
        val angle = snapped(atan2(2 * xy, xx - yy) / 2)
        val ux = cos(angle)
        val uy = sin(angle)
        var a = 0.0
        var b = 0.0
        for (i in 0 until count) {
            a = max(a, abs((points[2 * i] - cx) * ux + (points[2 * i + 1] - cy) * uy))
            b = max(b, abs((points[2 * i + 1] - cy) * ux - (points[2 * i] - cx) * uy))
        }
        if (abs(a - b) < max(a, b) * EVEN) {
            a = (a + b) / 2
            b = a
        }
        fun x(p: Double, q: Double) = cx + p * a * ux - q * b * uy
        fun y(p: Double, q: Double) = cy + p * a * uy + q * b * ux
        val curves = mutableListOf(x(1.0, 0.0), y(1.0, 0.0))
        for (quarter in 0 until 4) {
            val c = cos(quarter * PI / 2)
            val s = sin(quarter * PI / 2)
            fun add(p: Double, q: Double) {
                val rp = p * c - q * s
                val rq = p * s + q * c
                curves += x(rp, rq)
                curves += y(rp, rq)
            }
            add(1.0, CIRCLE)
            add(CIRCLE, 1.0)
            add(0.0, 1.0)
        }
        return curves.toDoubleArray()
    }

    // The points' mean (or worst) distance from a line
    private fun error(points: DoubleArray, line: DoubleArray, worst: Boolean = false): Double {
        var sum = 0.0
        var largest = 0.0
        for (i in 0 until points.size / 2) {
            val distance = InkGeometry.distance(points[2 * i], points[2 * i + 1], line)
            sum += distance
            largest = max(largest, distance)
        }
        return if (worst) largest else sum / (points.size / 2)
    }

    // SAMPLES points evenly along the line: the pen is slower at corners
    private fun resampled(points: DoubleArray, length: Double): DoubleArray {
        val out = DoubleArray(2 * SAMPLES)
        out[0] = points[0]
        out[1] = points[1]
        val step = length / (SAMPLES - 1)
        var next = 1
        var walked = 0.0
        for (i in 1 until points.size / 2) {
            val ax = points[2 * i - 2]
            val ay = points[2 * i - 1]
            val part = hypot(points[2 * i] - ax, points[2 * i + 1] - ay)
            while (next < SAMPLES && part > 0 && walked + part >= next * step) {
                val t = (next * step - walked) / part
                out[2 * next] = ax + t * (points[2 * i] - ax)
                out[2 * next + 1] = ay + t * (points[2 * i + 1] - ay)
                next++
            }
            walked += part
        }
        while (next < SAMPLES) {
            out[2 * next] = points[points.size - 2]
            out[2 * next + 1] = points[points.size - 1]
            next++
        }
        return out
    }

    private const val SAMPLES = 96
    private const val MIN_LENGTH = 6.0
    private const val STRAIGHT = 0.93
    private const val LINE_ERROR = 0.07
    private const val CLOSED_GAP = 0.28
    private const val CLOSED_ERROR = 0.055
    private const val CORNER_ERROR = 0.09
    private const val NEAR_CORNERS = 0.16
    private val MIN_CORNER_TURN = Math.toRadians(28.0)
    private val RIGHT_ANGLE_ERROR = Math.toRadians(22.0)
    private val SNAP_ANGLE = Math.toRadians(7.0)
    private val ARROW_ANGLE = Math.toRadians(28.0)
    private const val EVEN = 0.12
    private const val CIRCLE = 0.5522847498
}
