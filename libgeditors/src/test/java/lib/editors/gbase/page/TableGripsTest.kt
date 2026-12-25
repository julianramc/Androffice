package lib.editors.gbase.page

import lib.editors.gbase.page.TableGrips.Grip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TableGripsTest {

    // Three columns and two rows, on a screen of 1000 x 2000 with a density of 1
    private fun grips(top: Float = 400f, left: Float = 100f) =
        TableGrips(listOf(left, left + 200, left + 400, left + 700), listOf(top, top + 100, top + 300), density = 1f, width = 1000f, height = 2000f)

    @Test
    fun `the columns' are above the table and the rows' left of it`() {
        val grips = grips()
        assertEquals(listOf(Grip(true, 1), Grip(true, 2), Grip(true, 3), Grip(false, 1), Grip(false, 2)), grips.all)
        val (x, y) = grips.place(Grip(true, 1))
        assertEquals(300f, x, 0f)
        assertTrue(y < 400)
        val (rowX, rowY) = grips.place(Grip(false, 2))
        assertTrue(rowX < 100)
        assertEquals(700f, rowY, 0f)
    }

    @Test
    fun `a finger takes the nearest one, and cells stay free`() {
        val grips = grips()
        val (x, y) = grips.place(Grip(true, 2))
        assertEquals(Grip(true, 2), grips.at(x + 15, y - 15))
        // On the border itself, in a cell
        assertNull(grips.at(500f, 450f))
        assertNull(grips.at(400f, y))
    }

    @Test
    fun `they stay in sight while the table goes on`() {
        val (_, y) = grips(top = -150f).place(Grip(true, 1))
        assertTrue(y > 0)
        val (x, _) = grips(left = -300f).place(Grip(false, 1))
        assertTrue(x > 0)
        // The table is over: none
        assertEquals(emptyList<Grip>(), grips(top = -350f).all)
        // Borders out of the screen have none
        assertEquals(listOf(Grip(true, 1), Grip(true, 2), Grip(false, 1), Grip(false, 2)), grips(left = 350f).all)
    }

    @Test
    fun `a mouse takes the border itself`() {
        val grips = grips()
        assertEquals(Grip(true, 1), grips.borderAt(302f, 450f))
        assertEquals(Grip(false, 1), grips.borderAt(400f, 498f))
        assertNull(grips.borderAt(320f, 450f))
        // The table's own left and top sides stay
        assertNull(grips.borderAt(100f, 450f))
        assertNull(grips.borderAt(302f, 380f))
    }

    @Test
    fun `a moved border keeps both columns, at whole millimeters`() {
        val columns = listOf(30.0, 50.4, 90.4)
        // Wider by about 10 mm: a column of 30 mm
        assertEquals(9.6, TableGrips.moved(columns, 1, 9.8), 0.001)
        assertEquals(30.0, TableGrips.size(columns, 1, 9.6), 0.001)
        // Not past the next one, nor to nothing
        assertEquals(37.6, TableGrips.moved(columns, 1, 100.0), 0.001)
        assertEquals(-18.4, TableGrips.moved(columns, 1, -100.0), 0.001)
        // The last one makes the table wider
        assertEquals(60.0, TableGrips.moved(columns, 2, 60.0), 0.001)
        // Rows have none after to take from
        assertEquals(50.0, TableGrips.moved(listOf(10.0, 20.0, 30.0), 1, 50.0, takesFromNext = false), 0.001)
    }
}
