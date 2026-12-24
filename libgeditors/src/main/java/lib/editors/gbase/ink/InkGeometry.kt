package lib.editors.gbase.ink

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Lines as points (x, y pairs): distances between them, for the eraser. */
internal object InkGeometry {

    /** Whether the eraser, [radius] wide around its [way], touches the [line]. As the engine's (eraseInk). */
    fun touches(line: DoubleArray, way: DoubleArray, radius: Double): Boolean {
        if (line.size < 2 || way.size < 2) return false
        val reach = bounds(way)
        val lineBounds = bounds(line)
        if (lineBounds[0] > reach[2] + radius || lineBounds[2] < reach[0] - radius ||
            lineBounds[1] > reach[3] + radius || lineBounds[3] < reach[1] - radius
        ) {
            return false
        }
        for (i in 0 until max(1, line.size / 2 - 1)) {
            val i2 = min(i + 1, line.size / 2 - 1)
            for (k in 0 until max(1, way.size / 2 - 1)) {
                val k2 = min(k + 1, way.size / 2 - 1)
                val distance = segmentDistance(
                    line[2 * i], line[2 * i + 1], line[2 * i2], line[2 * i2 + 1], way[2 * k], way[2 * k + 1], way[2 * k2], way[2 * k2 + 1]
                )
                if (distance <= radius) return true
            }
        }
        return false
    }

    /** How far a point is from a line. */
    fun distance(x: Double, y: Double, line: DoubleArray): Double {
        var nearest = Double.MAX_VALUE
        for (i in 0 until max(1, line.size / 2 - 1)) {
            val i2 = min(i + 1, line.size / 2 - 1)
            nearest = min(nearest, pointDistance(x, y, line[2 * i], line[2 * i + 1], line[2 * i2], line[2 * i2 + 1]))
        }
        return nearest
    }

    /** Left, top, right, bottom. */
    fun bounds(line: DoubleArray): DoubleArray {
        val bounds = doubleArrayOf(Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE)
        for (i in 0 until line.size / 2) {
            bounds[0] = min(bounds[0], line[2 * i])
            bounds[1] = min(bounds[1], line[2 * i + 1])
            bounds[2] = max(bounds[2], line[2 * i])
            bounds[3] = max(bounds[3], line[2 * i + 1])
        }
        return bounds
    }

    fun length(line: DoubleArray): Double {
        var length = 0.0
        for (i in 1 until line.size / 2) length += hypot(line[2 * i] - line[2 * i - 2], line[2 * i + 1] - line[2 * i - 1])
        return length
    }

    private fun segmentDistance(
        ax: Double, ay: Double, bx: Double, by: Double, cx: Double, cy: Double, dx: Double, dy: Double
    ): Double {
        if (cross(ax, ay, bx, by, cx, cy, dx, dy)) return 0.0
        return min(
            min(pointDistance(ax, ay, cx, cy, dx, dy), pointDistance(bx, by, cx, cy, dx, dy)),
            min(pointDistance(cx, cy, ax, ay, bx, by), pointDistance(dx, dy, ax, ay, bx, by))
        )
    }

    private fun cross(ax: Double, ay: Double, bx: Double, by: Double, cx: Double, cy: Double, dx: Double, dy: Double): Boolean {
        fun side(px: Double, py: Double, qx: Double, qy: Double, rx: Double, ry: Double) = (qx - px) * (ry - py) - (qy - py) * (rx - px)
        val a = side(cx, cy, dx, dy, ax, ay)
        val b = side(cx, cy, dx, dy, bx, by)
        val c = side(ax, ay, bx, by, cx, cy)
        val d = side(ax, ay, bx, by, dx, dy)
        return a * b < 0 && c * d < 0
    }

    private fun pointDistance(x: Double, y: Double, ax: Double, ay: Double, bx: Double, by: Double): Double {
        val lx = bx - ax
        val ly = by - ay
        val squared = lx * lx + ly * ly
        val t = if (squared == 0.0) 0.0 else (((x - ax) * lx + (y - ay) * ly) / squared).coerceIn(0.0, 1.0)
        val dx = x - ax - t * lx
        val dy = y - ay - t * ly
        return sqrt(dx * dx + dy * dy)
    }
}
