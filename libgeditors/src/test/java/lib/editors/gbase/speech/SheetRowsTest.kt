package lib.editors.gbase.speech

import org.junit.Assert.assertEquals
import org.junit.Test

class SheetRowsTest {

    @Test
    fun `a row is read cell by cell`() {
        val row = SpokenRow(3, listOf(0 to "Pan", 2 to "2,5", 5 to "Fresco."))
        assertEquals("Pan, 2,5, Fresco.", row.text)
        assertEquals("3", row.id)
        assertEquals(0, row.columnAt(0))
        assertEquals(0, row.columnAt(3))
        assertEquals(2, row.columnAt(5))
        assertEquals(5, row.columnAt(16))
        assertEquals(listOf(0, 2, 5), row.columns)
    }

    @Test
    fun `a cell that ends a sentence needs no comma`() {
        assertEquals("Listo. Sí", SpokenRow(0, listOf(0 to "Listo.", 1 to "Sí")).text)
        // Lines in a cell are one sentence with the others
        assertEquals("a b, c", SpokenRow(0, listOf(0 to "a\nb", 1 to "c")).text)
    }

    @Test
    fun `rows are read in parts`() {
        assertEquals(3, SheetRows.parts(first = 10, last = 219))
        assertEquals(10..109, SheetRows.rows(0, first = 10, last = 219))
        assertEquals(210..219, SheetRows.rows(2, first = 10, last = 219))
        assertEquals(1, SheetRows.partOf(110, first = 10))
        assertEquals(1, SheetRows.parts(0, 0))
        assertEquals(0, SheetRows.parts(1, 0))
    }
}
