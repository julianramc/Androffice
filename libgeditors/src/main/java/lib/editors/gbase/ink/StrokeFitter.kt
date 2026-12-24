package lib.editors.gbase.ink

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * Fits smooth curves to the points of a pen's stroke (Philip J. Schneider, "An algorithm for
 * automatically fitting digitized curves", Graphics Gems, 1990): a digitizer sends hundreds of
 * points for a word, with its noise; a few cubic Béziers draw the same line, smoother, and keep
 * files small.
 *
 * Points are x, y pairs. Curves are the start (x, y) and then six numbers for each Bézier: its two
 * control points and its end, which is the next one's start.
 */
object StrokeFitter {

    /** [points] as curves at most [tolerance] from them. A dot becomes a very short line. */
    fun fit(points: DoubleArray, tolerance: Double): DoubleArray {
        val clean = withoutRepeats(points)
        if (clean.size < 4) {
            val x = points.getOrElse(0) { 0.0 }
            val y = points.getOrElse(1) { 0.0 }
            return line(x, y, x + DOT, y + DOT)
        }
        val smooth = smoothed(clean)
        val curves = ArrayList<Double>()
        curves += smooth[0]
        curves += smooth[1]
        var start = 0
        for (corner in corners(smooth) + (smooth.size / 2 - 1)) {
            if (corner <= start) continue
            fitCubic(smooth, start, corner, tangent(smooth, start, corner), tangent(smooth, corner, start), tolerance, curves, 0)
            start = corner
        }
        return curves.toDoubleArray()
    }

    /** A straight line as a curve. */
    fun line(x0: Double, y0: Double, x1: Double, y1: Double) = doubleArrayOf(
        x0, y0, x0 + (x1 - x0) / 3, y0 + (y1 - y0) / 3, x0 + (x1 - x0) * 2 / 3, y0 + (y1 - y0) * 2 / 3, x1, y1
    )

    /** Curves as a line of points, [steps] for each. */
    fun flatten(curves: DoubleArray, steps: Int = 8): DoubleArray {
        if (curves.size < 2) return curves
        val count = (curves.size - 2) / 6
        val out = DoubleArray(2 + count * steps * 2)
        out[0] = curves[0]
        out[1] = curves[1]
        var o = 2
        for (curve in 0 until count) {
            val i = curve * 6
            for (step in 1..steps) {
                val t = step.toDouble() / steps
                val u = 1 - t
                val a = u * u * u
                val b = 3 * u * u * t
                val c = 3 * u * t * t
                val d = t * t * t
                out[o++] = a * curves[i] + b * curves[i + 2] + c * curves[i + 4] + d * curves[i + 6]
                out[o++] = a * curves[i + 1] + b * curves[i + 3] + c * curves[i + 5] + d * curves[i + 7]
            }
        }
        return out
    }

    private fun withoutRepeats(points: DoubleArray): DoubleArray {
        val out = ArrayList<Double>(points.size)
        for (i in 0 until points.size / 2) {
            val x = points[2 * i]
            val y = points[2 * i + 1]
            if (out.isNotEmpty() && hypot(x - out[out.size - 2], y - out[out.size - 1]) < MIN_STEP) continue
            out += x
            out += y
        }
        return out.toDoubleArray()
    }

    // The digitizer's noise: each point a quarter of its neighbors'; the ends and corners stay
    private fun smoothed(points: DoubleArray): DoubleArray {
        val count = points.size / 2
        if (count < 5) return points
        val corners = corners(points).toSet()
        val out = points.copyOf()
        for (i in 1 until count - 1) {
            if (i in corners) continue
            for (axis in 0..1) {
                val k = 2 * i + axis
                out[k] = (points[k - 2] + 2 * points[k] + points[k + 2]) / 4
            }
        }
        return out
    }

    // Points where the line turns sharply, seen over CORNER_SPAN on both sides
    private fun corners(points: DoubleArray): List<Int> {
        val count = points.size / 2
        val corners = mutableListOf<Int>()
        var best = -1
        var bestTurn = CORNER_TURN
        for (i in 1 until count - 1) {
            val before = away(points, i, -1)
            val after = away(points, i, 1)
            val ax = points[2 * i] - points[2 * before]
            val ay = points[2 * i + 1] - points[2 * before + 1]
            val bx = points[2 * after] - points[2 * i]
            val by = points[2 * after + 1] - points[2 * i + 1]
            val la = hypot(ax, ay)
            val lb = hypot(bx, by)
            // -1: straight on, 1: back where it came from
            val turn = if (la < MIN_STEP || lb < MIN_STEP) -1.0 else -(ax * bx + ay * by) / (la * lb)
            if (turn > bestTurn) {
                best = i
                bestTurn = turn
            } else if (best >= 0 && (turn <= CORNER_TURN || distanceAlong(points, best, i) > CORNER_SPAN)) {
                corners += best
                best = -1
                bestTurn = CORNER_TURN
            }
        }
        if (best >= 0) corners += best
        return corners
    }

    private fun away(points: DoubleArray, from: Int, step: Int): Int {
        var i = from
        var length = 0.0
        while (i + step in 0 until points.size / 2 && length < CORNER_SPAN) {
            length += hypot(points[2 * (i + step)] - points[2 * i], points[2 * (i + step) + 1] - points[2 * i + 1])
            i += step
        }
        return i
    }

    private fun distanceAlong(points: DoubleArray, from: Int, to: Int): Double {
        var length = 0.0
        for (i in from until to) length += hypot(points[2 * i + 2] - points[2 * i], points[2 * i + 3] - points[2 * i + 1])
        return length
    }

    // The direction the line leaves the point at from towards the point at to, over a few points
    private fun tangent(points: DoubleArray, from: Int, to: Int): DoubleArray {
        val step = if (to > from) 1 else -1
        val far = from + step * minOf(TANGENT_POINTS, abs(to - from))
        val x = points[2 * far] - points[2 * from]
        val y = points[2 * far + 1] - points[2 * from + 1]
        val length = hypot(x, y)
        if (length < 1e-9) return doubleArrayOf(step.toDouble(), 0.0)
        return doubleArrayOf(x / length, y / length)
    }

    private fun centerTangent(points: DoubleArray, at: Int): DoubleArray {
        val x = points[2 * at - 2] - points[2 * at + 2]
        val y = points[2 * at - 1] - points[2 * at + 3]
        val length = hypot(x, y)
        if (length < 1e-9) return tangent(points, at, at - 1)
        return doubleArrayOf(x / length, y / length)
    }

    private fun fitCubic(
        points: DoubleArray, first: Int, last: Int, startTangent: DoubleArray, endTangent: DoubleArray, tolerance: Double,
        out: MutableList<Double>, depth: Int
    ) {
        val x0 = points[2 * first]
        val y0 = points[2 * first + 1]
        val x3 = points[2 * last]
        val y3 = points[2 * last + 1]
        if (last - first == 1) {
            val third = hypot(x3 - x0, y3 - y0) / 3
            out += listOf(
                x0 + startTangent[0] * third, y0 + startTangent[1] * third, x3 + endTangent[0] * third, y3 + endTangent[1] * third, x3, y3
            )
            return
        }
        var parameters = chordLengths(points, first, last)
        var curve = generate(points, first, last, parameters, startTangent, endTangent)
        var (error, split) = maxError(points, first, last, curve, parameters)
        val limit = tolerance * tolerance
        if (error > limit && error < limit * REFINE_WITHIN) {
            for (round in 0 until REFINE_ROUNDS) {
                parameters = reparameterized(points, first, curve, parameters)
                curve = generate(points, first, last, parameters, startTangent, endTangent)
                val refined = maxError(points, first, last, curve, parameters)
                error = refined.first
                split = refined.second
                if (error <= limit) break
            }
        }
        if (error <= limit || depth > MAX_DEPTH) {
            for (i in 2 until 8) out += curve[i]
            return
        }
        val middle = centerTangent(points, split)
        fitCubic(points, first, split, startTangent, middle, tolerance, out, depth + 1)
        fitCubic(points, split, last, doubleArrayOf(-middle[0], -middle[1]), endTangent, tolerance, out, depth + 1)
    }

    private fun chordLengths(points: DoubleArray, first: Int, last: Int): DoubleArray {
        val u = DoubleArray(last - first + 1)
        for (i in 1 until u.size) {
            val k = 2 * (first + i)
            u[i] = u[i - 1] + hypot(points[k] - points[k - 2], points[k + 1] - points[k - 1])
        }
        val length = u.last()
        if (length > 0) for (i in u.indices) u[i] /= length
        return u
    }

    // The least-squares curve between the end points with the given directions there
    private fun generate(points: DoubleArray, first: Int, last: Int, u: DoubleArray, t1: DoubleArray, t2: DoubleArray): DoubleArray {
        val x0 = points[2 * first]
        val y0 = points[2 * first + 1]
        val x3 = points[2 * last]
        val y3 = points[2 * last + 1]
        var c00 = 0.0
        var c01 = 0.0
        var c11 = 0.0
        var r0 = 0.0
        var r1 = 0.0
        for (i in u.indices) {
            val t = u[i]
            val s = 1 - t
            val b0 = s * s * s
            val b1 = 3 * t * s * s
            val b2 = 3 * t * t * s
            val b3 = t * t * t
            val a1x = t1[0] * b1
            val a1y = t1[1] * b1
            val a2x = t2[0] * b2
            val a2y = t2[1] * b2
            c00 += a1x * a1x + a1y * a1y
            c01 += a1x * a2x + a1y * a2y
            c11 += a2x * a2x + a2y * a2y
            val dx = points[2 * (first + i)] - (x0 * (b0 + b1) + x3 * (b2 + b3))
            val dy = points[2 * (first + i) + 1] - (y0 * (b0 + b1) + y3 * (b2 + b3))
            r0 += a1x * dx + a1y * dy
            r1 += a2x * dx + a2y * dy
        }
        val determinant = c00 * c11 - c01 * c01
        val length = hypot(x3 - x0, y3 - y0)
        var alpha1 = if (abs(determinant) < 1e-12) 0.0 else (r0 * c11 - r1 * c01) / determinant
        var alpha2 = if (abs(determinant) < 1e-12) 0.0 else (c00 * r1 - c01 * r0) / determinant
        // Not between the ends (or absurdly far): a third of the way, as Wu and Barsky
        val smallest = 1e-6 * length
        val largest = max(length, 1e-6) * MAX_HANDLE
        if (alpha1 < smallest || alpha2 < smallest || alpha1 > largest || alpha2 > largest) {
            alpha1 = length / 3
            alpha2 = length / 3
        }
        return doubleArrayOf(
            x0, y0, x0 + t1[0] * alpha1, y0 + t1[1] * alpha1, x3 + t2[0] * alpha2, y3 + t2[1] * alpha2, x3, y3
        )
    }

    private fun maxError(points: DoubleArray, first: Int, last: Int, curve: DoubleArray, u: DoubleArray): Pair<Double, Int> {
        var worst = 0.0
        var split = (first + last) / 2
        for (i in 1 until u.size - 1) {
            val dx = at(curve, 0, u[i]) - points[2 * (first + i)]
            val dy = at(curve, 1, u[i]) - points[2 * (first + i) + 1]
            val error = dx * dx + dy * dy
            if (error > worst) {
                worst = error
                split = first + i
            }
        }
        return worst to split
    }

    private fun at(curve: DoubleArray, axis: Int, t: Double): Double {
        val s = 1 - t
        return s * s * s * curve[axis] + 3 * s * s * t * curve[2 + axis] + 3 * s * t * t * curve[4 + axis] + t * t * t * curve[6 + axis]
    }

    // A step of Newton's method to the nearest place on the curve for each point
    private fun reparameterized(points: DoubleArray, first: Int, curve: DoubleArray, u: DoubleArray): DoubleArray = DoubleArray(u.size) { i ->
        val t = u[i]
        val s = 1 - t
        var numerator = 0.0
        var denominator = 0.0
        for (axis in 0..1) {
            val d = at(curve, axis, t) - points[2 * (first + i) + axis]
            val p0 = curve[axis]
            val p1 = curve[2 + axis]
            val p2 = curve[4 + axis]
            val p3 = curve[6 + axis]
            val first1 = 3 * (s * s * (p1 - p0) + 2 * s * t * (p2 - p1) + t * t * (p3 - p2))
            val second = 6 * (s * (p2 - 2 * p1 + p0) + t * (p3 - 2 * p2 + p1))
            numerator += d * first1
            denominator += first1 * first1 + d * second
        }
        if (abs(denominator) < 1e-12) t else (t - numerator / denominator).coerceIn(0.0, 1.0)
    }

    // Millimeters
    private const val DOT = 0.1
    private const val MIN_STEP = 0.01
    private const val CORNER_SPAN = 0.6
    // The cosine of the turn, from -1 (straight on): about 75 degrees and more
    private const val CORNER_TURN = -0.26
    private const val TANGENT_POINTS = 3
    private const val REFINE_WITHIN = 16.0
    private const val REFINE_ROUNDS = 4
    private const val MAX_DEPTH = 24
    private const val MAX_HANDLE = 4.0
}
