package lib.editors.gbase.tools

import lib.editors.gbase.tools.CropBox.Grab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CropBoxTest {

    // A picture twice as wide as high
    private val whole = CropBox(0.0, 0.0, 1.0, 1.0, pictureRatio = 2.0)

    private fun assertBox(left: Double, top: Double, right: Double, bottom: Double, box: CropBox) {
        listOf(left to box.left, top to box.top, right to box.right, bottom to box.bottom).forEach { (expected, actual) -> assertEquals("$box", expected, actual, 1e-6) }
    }

    @Test
    fun `sides and corners move, within the picture and not over each other`() {
        assertBox(0.2, 0.0, 1.0, 1.0, whole.moved(Grab.LEFT, 0.2, 0.5))
        assertBox(0.0, 0.0, 0.7, 0.6, whole.moved(Grab.BOTTOM_RIGHT, -0.3, -0.4))
        assertBox(0.0, 0.0, 1.0, 1.0, whole.moved(Grab.TOP_LEFT, -0.2, -0.2))
        assertBox(0.95, 0.0, 1.0, 1.0, whole.moved(Grab.LEFT, 2.0, 0.0))
    }

    @Test
    fun `from the inside the whole box moves`() {
        val box = CropBox(0.2, 0.2, 0.6, 0.6, 2.0)
        assertBox(0.3, 0.1, 0.7, 0.5, box.moved(Grab.INSIDE, 0.1, -0.1))
        assertBox(0.6, 0.6, 1.0, 1.0, box.moved(Grab.INSIDE, 3.0, 3.0))
    }

    @Test
    fun `a shape fits in the middle of what was chosen`() {
        assertBox(0.25, 0.0, 0.75, 1.0, whole.shaped(1.0))
        assertBox(0.0, 0.0, 1.0, 1.0, whole.shaped(2.0))
        val wide = whole.shaped(4.0)
        assertBox(0.0, 0.25, 1.0, 0.75, wide)
        assertEquals(4.0, wide.ratio, 1e-6)
    }

    @Test
    fun `with a shape its corners keep it`() {
        val square = whole.shaped(1.0)
        val smaller = square.moved(Grab.BOTTOM_RIGHT, -0.1, 0.0, keep = 1.0)
        assertBox(0.25, 0.0, 0.65, 0.8, smaller)
        assertEquals(1.0, smaller.ratio, 1e-6)
        val larger = smaller.moved(Grab.BOTTOM_RIGHT, 0.5, 0.5, keep = 1.0)
        assertBox(0.25, 0.0, 0.75, 1.0, larger)
        val side = square.moved(Grab.LEFT, 0.1, 0.0, keep = 1.0)
        assertEquals("sides too", 1.0, side.ratio, 1e-6)
        assertEquals(0.75, side.right, 1e-6)
    }

    @Test
    fun `what a finger is on`() {
        val box = CropBox(0.2, 0.2, 0.8, 0.8, 1.0)
        assertEquals(Grab.TOP_LEFT, box.at(0.22, 0.18, 0.05, 0.05))
        assertEquals(Grab.RIGHT, box.at(0.83, 0.5, 0.05, 0.05))
        assertEquals(Grab.INSIDE, box.at(0.5, 0.5, 0.05, 0.05))
        assertEquals(null, box.at(0.05, 0.5, 0.05, 0.05))
        assertFalse(box.isWhole)
        assertTrue(whole.isWhole)
    }
}
