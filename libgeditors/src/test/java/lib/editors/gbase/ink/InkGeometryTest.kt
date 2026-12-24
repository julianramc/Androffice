package lib.editors.gbase.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InkGeometryTest {

    private val line = doubleArrayOf(0.0, 0.0, 10.0, 0.0, 10.0, 10.0)

    @Test
    fun theEraserTouchesWhatItGoesOver() {
        // Across it, between two of its points
        assertTrue(InkGeometry.touches(line, doubleArrayOf(5.0, -3.0, 5.0, 3.0), 0.1))
        // Beside it
        assertTrue(InkGeometry.touches(line, doubleArrayOf(2.0, 1.0, 8.0, 1.0), 1.1))
        assertFalse(InkGeometry.touches(line, doubleArrayOf(2.0, 1.0, 8.0, 1.0), 0.9))
        // A tap
        assertTrue(InkGeometry.touches(line, doubleArrayOf(10.5, 5.0), 0.6))
        // Inside the corner, touching neither side
        assertFalse(InkGeometry.touches(line, doubleArrayOf(5.0, 5.0), 2.0))
        assertFalse(InkGeometry.touches(line, doubleArrayOf(50.0, 50.0), 2.0))
        assertFalse(InkGeometry.touches(doubleArrayOf(), doubleArrayOf(1.0, 1.0), 2.0))
    }

    @Test
    fun distancesAndSizes() {
        assertEquals(3.0, InkGeometry.distance(4.0, 3.0, line), 1e-9)
        assertEquals(5.0, InkGeometry.distance(-3.0, -4.0, line), 1e-9)
        assertEquals(20.0, InkGeometry.length(line), 1e-9)
        assertEquals(listOf(0.0, 0.0, 10.0, 10.0), InkGeometry.bounds(line).toList())
    }
}
