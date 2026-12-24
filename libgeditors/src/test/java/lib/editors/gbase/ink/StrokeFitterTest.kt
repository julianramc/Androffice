package lib.editors.gbase.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

class StrokeFitterTest {

    private fun points(count: Int, at: (Double) -> Pair<Double, Double>) =
        (0 until count).flatMap { at(it / (count - 1.0)).toList() }.toDoubleArray()

    // How far the points are from the curves at most
    private fun distance(points: DoubleArray, curves: DoubleArray): Double {
        val line = StrokeFitter.flatten(curves, 40)
        return (0 until points.size / 2).maxOf { InkGeometry.distance(points[2 * it], points[2 * it + 1], line) }
    }

    @Test
    fun aCircleTakesAFewCurves() {
        val circle = points(200) { (20 + 10 * cos(2 * PI * it)) to (30 + 10 * sin(2 * PI * it)) }
        val curves = StrokeFitter.fit(circle, 0.05)
        assertEquals(2, curves.size % 6)
        assertTrue("${(curves.size - 2) / 6} curves", (curves.size - 2) / 6 in 3..12)
        assertTrue(distance(circle, curves) < 0.1)
        assertEquals(30.0, curves[0], 1e-9)
        assertEquals(30.0, curves[curves.size - 2], 1e-9)
    }

    @Test
    fun noiseIsSmoothed() {
        val random = Random(1)
        fun wave(t: Double) = (100 * t) to (50 + 8 * sin(4 * PI * t))
        val noisy = points(400) { wave(it).let { (x, y) -> (x + random.nextDouble(-0.04, 0.04)) to (y + random.nextDouble(-0.04, 0.04)) } }
        val curves = StrokeFitter.fit(noisy, 0.08)
        assertTrue("${(curves.size - 2) / 6} curves", (curves.size - 2) / 6 < 40)
        assertTrue(distance(points(100) { wave(it) }, curves) < 0.2)
    }

    @Test
    fun cornersStaySharp() {
        // A "V" of 20 mm
        val v = points(81) { if (it <= 0.5) (it * 20) to (it * 40) else (it * 20) to ((1 - it) * 40) }
        val curves = StrokeFitter.fit(v, 0.05)
        val line = StrokeFitter.flatten(curves, 20)
        val tip = (0 until line.size / 2).minOf { hypot(line[2 * it] - 10, line[2 * it + 1] - 20) }
        assertTrue("the tip $tip mm away", tip < 0.1)
        assertTrue(distance(v, curves) < 0.15)
        assertTrue((curves.size - 2) / 6 <= 6)
    }

    @Test
    fun dotsAndRepeatedPoints() {
        for (dot in listOf(doubleArrayOf(5.0, 6.0), doubleArrayOf(5.0, 6.0, 5.0, 6.0, 5.001, 6.0))) {
            val curves = StrokeFitter.fit(dot, 0.05)
            assertEquals(8, curves.size)
            assertEquals(5.0, curves[0], 1e-9)
            assertTrue(hypot(curves[6] - 5, curves[7] - 6) in 0.05..0.3)
        }
        assertEquals(8, StrokeFitter.fit(doubleArrayOf(1.0, 1.0, 9.0, 1.0), 0.05).size)
    }

    @Test
    fun anyScribbleStaysNear() {
        for (seed in 1..40) {
            val random = Random(seed)
            var x = 50.0
            var y = 50.0
            var direction = 0.0
            val scribble = points(150) {
                direction += random.nextDouble(-0.8, 0.8)
                x += 0.5 * cos(direction)
                y += 0.5 * sin(direction)
                x to y
            }
            val curves = StrokeFitter.fit(scribble, 0.06)
            assertTrue(curves.all { it.isFinite() })
            assertTrue("seed $seed: ${distance(scribble, curves)}", distance(scribble, curves) < 0.35)
        }
    }

    @Test
    fun aLineIsStraight() {
        val line = StrokeFitter.flatten(StrokeFitter.line(0.0, 0.0, 3.0, 6.0), 3)
        assertEquals(1.0, line[2], 1e-9)
        assertEquals(2.0, line[3], 1e-9)
        assertEquals(6.0, line[7], 1e-9)
    }
}
