package lib.editors.gbase.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

class ShapeGuessTest {

    // A line through the corners as a hand draws it: with waves and noise
    private fun drawn(vararg corners: Pair<Double, Double>, seed: Int = 1, shake: Double = 0.35): DoubleArray {
        val random = Random(seed)
        val phase = random.nextDouble(6.0)
        val out = mutableListOf<Double>()
        for (i in 1 until corners.size) {
            val (ax, ay) = corners[i - 1]
            val (bx, by) = corners[i]
            val steps = (hypot(bx - ax, by - ay) * 4).toInt()
            for (step in 0 until steps) {
                val t = step.toDouble() / steps
                out += ax + t * (bx - ax) + shake * sin(phase + out.size / 30.0) + random.nextDouble(-0.05, 0.05)
                out += ay + t * (by - ay) + shake * cos(phase + out.size / 23.0) + random.nextDouble(-0.05, 0.05)
            }
        }
        return out.toDoubleArray()
    }

    private fun sides(curves: DoubleArray?) = if (curves == null) 0 else (curves.size - 2) / 6

    private fun corners(curves: DoubleArray) = (0 until sides(curves)).map { curves[6 * it] to curves[6 * it + 1] }

    @Test
    fun linesAreStraightAndLevel() {
        val line = ShapeGuess.guess(drawn(10.0 to 10.0, 60.0 to 12.0))
        assertEquals(1, sides(line))
        assertEquals(line!![1], line[7], 1e-9)
        assertEquals(50.0, line[6] - line[0], 2.0)
        val slanted = ShapeGuess.guess(drawn(10.0 to 10.0, 40.0 to 40.0))
        assertEquals(1, sides(slanted))
        assertEquals(30.0, slanted!![7] - slanted[1], 1.5)
    }

    @Test
    fun rectangles() {
        for (seed in 1..12) {
            // Not quite closed, not quite level
            val curves = ShapeGuess.guess(drawn(20.0 to 20.0, 70.0 to 21.5, 69.0 to 50.0, 19.5 to 48.5, 20.5 to 22.0, seed = seed))
            assertEquals("seed $seed", 4, sides(curves))
            val corners = corners(curves!!)
            assertEquals("level, seed $seed", 2, corners.map { "%.3f".format(it.second) }.distinct().size)
            assertEquals("upright, seed $seed", 2, corners.map { "%.3f".format(it.first) }.distinct().size)
            assertTrue(corners.maxOf { it.first } in 67.0..72.0)
        }
    }

    @Test
    fun trianglesAndDiamonds() {
        for (seed in 1..12) {
            assertEquals("seed $seed", 3, sides(ShapeGuess.guess(drawn(40.0 to 10.0, 65.0 to 50.0, 15.0 to 50.0, 40.0 to 11.0, seed = seed))))
            val diamond = ShapeGuess.guess(drawn(40.0 to 10.0, 60.0 to 30.0, 40.0 to 50.0, 20.0 to 30.0, 40.0 to 10.5, seed = seed))
            assertEquals("seed $seed", 4, sides(diamond))
            // On its corner, not turned level
            assertTrue(corners(diamond!!).any { it.second < 13 && it.first in 36.0..44.0 })
        }
    }

    @Test
    fun ellipsesAndCircles() {
        for (seed in 1..12) {
            val random = Random(seed)
            fun around(a: Double, b: Double) = (0..160).flatMap {
                val t = 2 * PI * it / 160 * 1.02 + 0.4
                listOf(50 + a * cos(t) + random.nextDouble(-0.15, 0.15), 50 + b * sin(t) + 0.4 * sin(it / 30.0))
            }.toDoubleArray()
            val circle = ShapeGuess.guess(around(15.0, 15.8))
            assertEquals("seed $seed", 4, sides(circle))
            val rim = StrokeFitter.flatten(circle!!, 8)
            val radii = (0 until rim.size / 2).map { hypot(rim[2 * it] - (circle[0] + circle[12]) / 2, rim[2 * it + 1] - (circle[1] + circle[13]) / 2) }
            assertTrue("round, seed $seed: ${radii.min()}..${radii.max()}", radii.max() - radii.min() < 0.05)
            assertTrue(radii.max() in 14.0..17.5)
            val ellipse = StrokeFitter.flatten(ShapeGuess.guess(around(25.0, 12.0))!!, 8)
            val bounds = InkGeometry.bounds(ellipse)
            assertEquals(50.0, bounds[2] - bounds[0], 3.0)
            assertEquals(24.0, bounds[3] - bounds[1], 3.0)
        }
    }

    @Test
    fun arrows() {
        val arrow = ShapeGuess.guess(drawn(10.0 to 30.0, 60.0 to 30.5, 52.0 to 24.0, 60.0 to 30.5, 52.0 to 37.0))
        assertNotNull(arrow)
        // Shaft, wing, back to the tip, wing
        assertEquals(4, sides(arrow))
        assertEquals(arrow!![1], arrow[7], 1e-9)
        assertEquals(arrow[6], arrow[18], 1e-9)
    }

    @Test
    fun handwritingStaysAsItIs() {
        // An "S", a spiral, a small letter
        val s = (0..100).flatMap { listOf(30 + 8 * sin(2 * PI * it / 100.0), 10 + 0.3 * it) }.toDoubleArray()
        assertNull(ShapeGuess.guess(s))
        val spiral = (0..200).flatMap { (it / 10.0).let { t -> listOf(50 + t * cos(t), 50 + t * sin(t)) } }.toDoubleArray()
        assertNull(ShapeGuess.guess(spiral))
        assertNull(ShapeGuess.guess(doubleArrayOf(1.0, 1.0, 2.0, 1.5, 2.0, 3.0)))
    }
}
