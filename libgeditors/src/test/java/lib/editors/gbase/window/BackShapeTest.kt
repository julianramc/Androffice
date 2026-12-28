package lib.editors.gbase.window

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackShapeTest {

    @Test
    fun `the document is whole until the finger moves`() {
        assertEquals(BackShape(scale = 1f, shiftDp = 0f, cornerDp = 0f), BackShape.at(0f, fromLeft = true))
    }

    @Test
    fun `it gets smaller and goes with the finger`() {
        val left = BackShape.at(1f, fromLeft = true)
        val right = BackShape.at(1f, fromLeft = false)
        assertEquals(0.9f, left.scale, 0.001f)
        assertTrue(left.shiftDp > 0)
        assertEquals(-left.shiftDp, right.shiftDp, 0.001f)
        assertTrue(left.cornerDp > 0)
    }

    @Test
    fun `most of it is at the beginning, and never past its end`() {
        val half = BackShape.at(0.5f, fromLeft = true)
        assertTrue(half.scale < 0.95f)
        assertEquals(BackShape.at(1f, fromLeft = true), BackShape.at(1.4f, fromLeft = true))
        assertEquals(BackShape.at(0f, fromLeft = true), BackShape.at(-1f, fromLeft = true))
    }
}
