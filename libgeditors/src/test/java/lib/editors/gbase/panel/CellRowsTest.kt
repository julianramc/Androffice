package lib.editors.gbase.panel

import org.junit.Assert.assertEquals
import org.junit.Test

class CellRowsTest {

    @Test
    fun `cells fill the rows from the start`() {
        assertEquals(listOf(0..2, 3..5, 6..6), CellRows.of(List(7) { 100 }, 330))
    }

    @Test
    fun `more fit in a wider panel`() {
        assertEquals(listOf(0..6), CellRows.of(List(7) { 100 }, 700))
    }

    @Test
    fun `cells of other widths take what they need`() {
        assertEquals(listOf(0..1, 2..2, 3..4), CellRows.of(listOf(50, 50, 200, 100, 100), 200))
    }

    @Test
    fun `a cell wider than the panel has a row of its own`() {
        assertEquals(listOf(0..0, 1..1, 2..2), CellRows.of(listOf(50, 500, 50), 200))
    }

    @Test
    fun `nothing has no rows`() {
        assertEquals(emptyList<IntRange>(), CellRows.of(emptyList(), 200))
    }
}
