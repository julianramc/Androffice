package lib.editors.gbase.nav

import lib.editors.base.engine.Sheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetListTest {

    private val sheets = listOf(Sheet("Sales", false, "FF0000"), Sheet("Old", true), Sheet("Costs", false), Sheet("Total", false))

    @Test
    fun `all sheets are listed, the hidden ones too`() {
        val rows = sheetRows(sheets, active = 2)
        assertEquals(listOf("Sales", "Old", "Costs", "Total"), rows.map { it.name })
        assertEquals(listOf(0, 1, 2, 3), rows.map { it.index })
        assertEquals(listOf(2), rows.filter { it.isActive }.map { it.index })
        assertEquals(listOf(1), rows.filter { it.isHidden }.map { it.index })
        assertEquals("FF0000", rows.first().color)
    }

    @Test
    fun `the last sheet that is seen can't be hidden or deleted`() {
        assertTrue(sheetRows(sheets, 0).filterNot { it.isHidden }.all { it.canLeave })
        val one = sheetRows(listOf(Sheet("Sales", false), Sheet("Old", true)), 0)
        assertFalse(one.any { it.canLeave })
    }

    @Test
    fun `sheets move past the hidden ones beside them`() {
        val rows = sheetRows(sheets, 0)
        // Where EditorDocument.moveSheet puts them: before the sheet with that number
        assertEquals(null, rows[0].before)
        assertEquals(3, rows[0].after)
        assertEquals(0, rows[2].before)
        assertEquals(4, rows[2].after)
        assertEquals(2, rows[3].before)
        assertEquals(null, rows[3].after)
        // Hidden ones have no place to see
        assertEquals(null, rows[1].before)
        assertEquals(null, rows[1].after)
    }
}
