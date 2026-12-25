package lib.editors.gbase.tools

import org.junit.Assert.assertEquals
import org.junit.Test

class StepsTest {

    @Test
    fun `to the next round value`() {
        assertEquals(12.0, Steps.next(11.0, 1.0, up = true), 0.0)
        assertEquals(10.0, Steps.next(10.5, 1.0, up = false), 0.0)
        assertEquals(1.5, Steps.next(1.25, 0.25, up = true), 0.0)
        // The engine's own units: 12 points come back as 11.95
        assertEquals(13.0, Steps.next(11.95, 1.0, up = true), 0.0)
        assertEquals(11.0, Steps.next(12.05, 1.0, up = false), 0.0)
    }

    @Test
    fun `space in points, never less than none`() {
        assertEquals(6.0, Steps.points(6 * 25.4 / 72), 0.0)
        assertEquals(0.0, Steps.points(-1.0), 0.0)
        assertEquals(7 * 25.4 / 72, Steps.nextPoint(6 * 25.4 / 72, up = true), 0.0001)
        assertEquals(0.0, Steps.nextPoint(-1.0, up = false), 0.0)
    }

    @Test
    fun `numbers without zeros after them`() {
        assertEquals("12", Steps.text(12.0))
        assertEquals("1", Steps.text(1.0))
        assertEquals("1.15", Steps.text(1.15).replace(',', '.'))
        assertEquals("1.5", Steps.text(1.5).replace(',', '.'))
    }
}
