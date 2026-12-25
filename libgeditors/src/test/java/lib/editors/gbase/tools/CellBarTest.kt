package lib.editors.gbase.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CellBarTest {

    private val bar = CellBar()

    @Test
    fun `it shows the cell's text until something is typed`() {
        assertTrue(bar.showsCell)
        assertNull(bar.pending("text", cell = "text"))
        bar.typed()
        assertFalse(bar.showsCell)
        assertEquals("text2", bar.pending("text2", cell = "text"))
        // Typed and deleted again
        assertNull(bar.pending("text", cell = "text"))
    }

    @Test
    fun `text is entered once`() {
        bar.typed()
        assertEquals("a", bar.take("a", cell = ""))
        assertNull(bar.take("a", cell = ""))
        assertTrue(bar.showsCell)
    }

    @Test
    fun `what is typed before the next cell is the active one is the next cell's`() {
        bar.typed()
        bar.take("first", cell = "")
        val move = bar.leave(2, 5)
        // The state of a command from before
        assertFalse(bar.showsCell)
        bar.typed()
        bar.arrived(move)
        assertFalse(bar.showsCell)
        assertEquals("second", bar.pending("second", cell = ""))
    }

    @Test
    fun `text as the last cell's is entered into the next one`() {
        val move = bar.leave(1, 1)
        bar.typed()
        assertEquals("5", bar.pending("5", cell = "5"))
        bar.arrived(move)
        // Now it is the active cell's own
        assertNull(bar.pending("5", cell = "5"))
    }

    @Test
    fun `fast arrows go on from where the last one goes`() {
        val first = bar.leave(1, 2)
        assertEquals(1 to 2, bar.cell(1, 1))
        val second = bar.leave(1, 3)
        bar.arrived(first)
        assertEquals(1 to 3, bar.cell(1, 2))
        assertFalse(bar.showsCell)
        bar.arrived(second)
        assertEquals(1 to 3, bar.cell(1, 3))
        assertTrue(bar.showsCell)
    }

    @Test
    fun `where a jump goes isn't known before`() {
        bar.leave()
        assertEquals(4 to 4, bar.cell(4, 4))
        assertTrue(bar.isMoving)
    }

    @Test
    fun `Escape drops what is typed, and another cell than expected too`() {
        bar.typed()
        bar.drop()
        assertNull(bar.pending("a", cell = ""))
        assertTrue(bar.showsCell)
    }
}
