package lib.pdftools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LightTableTest {

    // Sheets 1 to 4 of the file 7, and 5 and 6 of the file 8
    private val table = LightTable().added(7, 4).added(8, 2)

    private fun LightTable.ids() = sheets.map { it.id }

    @Test
    fun `the pages of a file opened later go in its place among the files`() {
        // The second of three asked for its password
        val table = LightTable().added(1, 2).added(3, 1)
        assertEquals(listOf(1 to 1, 1 to 2, 2 to 1, 2 to 2, 3 to 1), table.added(2, 2, after = setOf(3)).sheets.map { it.item to it.page })
        assertEquals(5, table.added(2, 2, after = setOf(3)).sheets.map { it.id }.toSet().size)
        assertEquals(listOf(1, 1, 3, 4), table.added(4, 1, after = setOf(5)).sheets.map { it.item })
    }

    @Test
    fun `the pages of each file come after the ones there are`() {
        assertEquals(listOf(7 to 1, 7 to 2, 7 to 3, 7 to 4, 8 to 1, 8 to 2), table.sheets.map { it.item to it.page })
        assertEquals(listOf(1, 2, 3, 4, 5, 6), table.ids())
    }

    @Test
    fun `a page goes to another place, also among those of another file`() {
        assertEquals(listOf(2, 3, 4, 5, 1, 6), table.moved(1, 4).ids())
        assertEquals(listOf(6, 1, 2, 3, 4, 5), table.moved(6, 0).ids())
        assertEquals(table, table.moved(1, 0))
        assertEquals(table, table.moved(99, 2))
        assertEquals(listOf(2, 3, 4, 5, 6, 1), table.moved(1, 99).ids())
    }

    @Test
    fun `the chosen ones follow the one that is dragged`() {
        val chosen = table.toggled(1).toggled(3).toggled(6)
        // 3 was dragged to the end: 1 goes before it and 6 after it, as they were
        assertEquals(listOf(2, 4, 5, 1, 3, 6), chosen.moved(3, 5).gathered(3, chosen).ids())
        // One that isn't chosen goes alone
        assertEquals(listOf(1, 3, 4, 5, 2, 6), chosen.moved(2, 4).gathered(2, chosen).ids())
    }

    @Test
    fun `tapping chooses a page and lets it go`() {
        assertEquals(setOf(2, 5), table.toggled(2).toggled(5).chosen)
        assertEquals(emptySet<Int>(), table.toggled(2).toggled(2).chosen)
        assertEquals(emptySet<Int>(), table.toggled(99).chosen)
        assertEquals(table.ids().toSet(), table.allChosen().chosen)
        assertEquals(emptySet<Int>(), table.allChosen().noneChosen().chosen)
    }

    @Test
    fun `a file's pages are chosen, all or by their numbers`() {
        assertEquals(setOf(5, 6), table.toggled(1).fileChosen(8).chosen)
        // Again: none
        assertEquals(emptySet<Int>(), table.fileChosen(8).fileChosen(8).chosen)
        assertEquals(setOf(2, 3), table.fileChosen(7, setOf(2, 3)).chosen)
    }

    @Test
    fun `the chosen pages turn, or all of them`() {
        val turned = table.toggled(2).turned()
        assertEquals(listOf(0, 90, 0, 0, 0, 0), turned.sheets.map { it.turn })
        assertEquals(listOf(90, 90, 90, 90, 90, 90), table.turned().sheets.map { it.turn })
        assertEquals(0, turned.turned().turned().turned().sheets[1].turn)
    }

    @Test
    fun `the chosen pages are taken out`() {
        val left = table.toggled(2).toggled(5).withoutChosen()
        assertEquals(listOf(1, 3, 4, 6), left.ids())
        assertEquals(emptySet<Int>(), left.chosen)
        assertEquals(table, table.withoutChosen())
    }

    @Test
    fun `a blank page goes after the chosen ones, or at the end`() {
        val middle = table.toggled(2).withBlank()
        assertEquals(listOf(1, 2, 7, 3, 4, 5, 6), middle.ids())
        assertTrue(middle.sheets[2].isBlank)
        assertEquals(7, table.withBlank().sheets.last().id)
        assertEquals(8, table.withBlank().withBlank().sheets.last().id)
    }

    @Test
    fun `it is split where a new PDF begins`() {
        assertEquals(listOf(table.sheets), table.parts())
        val split = table.toggled(3).cut().toggled(6).cut()
        assertEquals(listOf(listOf(1, 2), listOf(3, 4, 5), listOf(6)), split.parts().map { part -> part.map { it.id } })
        assertTrue(split.isCut(3))
        assertFalse(split.isCut(4))
        // Again: together
        assertEquals(1, table.toggled(3).cut().toggled(3).cut().parts().size)
    }

    @Test
    fun `the first page is where the first PDF begins anyway`() {
        val split = table.toggled(1).cut()
        assertEquals(1, split.parts().size)
        // The cut goes with its page: without the pages before, there's nothing to split
        assertEquals(1, table.toggled(2).cut().toggled(1).withoutChosen().parts().size)
        assertEquals(emptyList<List<Sheet>>(), LightTable().parts())
    }

    @Test
    fun `after a page is taken out, the next PDF still begins`() {
        val left = table.toggled(3).cut().toggled(3).withoutChosen()
        assertEquals(listOf(listOf(1, 2), listOf(4, 5, 6)), left.parts().map { part -> part.map { it.id } })
    }

    @Test
    fun `a file goes with its pages`() = assertEquals(listOf(5, 6), table.without(7).ids())

    @Test
    fun `it tells the builder what to take`() {
        val pdf = PdfItem(7, "a.pdf", File("a"), 4)
        val photo = PdfItem(8, "b.jpg", File("b"), 2, isPicture = true)
        val sources = table.toggled(2).turned().withBlank().sheets.sources(listOf(pdf, photo))
        assertEquals(listOf(File("a"), File("a"), null, File("a"), File("a"), File("b"), File("b")), sources.map { it.file })
        assertEquals(listOf(1, 2, 0, 3, 4, 1, 2), sources.map { it.page })
        assertEquals(90, sources[1].turn)
        assertTrue(sources.last().isPicture)
    }

    // What is given to another app

    private val pdf = PdfItem(7, "Invoice.PDF", File("7"), 4)

    @Test
    fun `the new one is called like the first of the files`() {
        assertEquals(listOf("Invoice.pdf"), LightTable().added(7, 4).delivery(listOf(pdf))!!.names)
        val photo = PdfItem(8, "photo.jpg", File("8"), 1, isPicture = true)
        assertEquals(listOf("photo.pdf"), LightTable().added(8, 1).added(7, 4).delivery(listOf(pdf, photo))!!.names)
        assertEquals(listOf("Certificate v1.2.pdf"), LightTable().added(7, 1).delivery(listOf(pdf.copy(name = "Certificate v1.2")))!!.names)
        assertEquals(listOf("Invoice 1.pdf", "Invoice 2.pdf"), LightTable().added(7, 4).toggled(3).cut().delivery(listOf(pdf))!!.names)
    }

    @Test
    fun `the ones that can't be with others are shared on their own`() {
        val limited = PdfItem(8, "8.pdf", File("8"), 0, lock = Lock.AUTHOR, apart = File("8.open"))
        val delivery = LightTable().added(7, 4).delivery(listOf(pdf, limited))!!
        assertEquals(1, delivery.parts.size)
        assertEquals(listOf(8), delivery.apart.map { it.id })
        assertEquals(emptyList<List<Sheet>>(), LightTable().delivery(listOf(limited))!!.parts)
    }

    @Test
    fun `nothing is shared until every file can go`() {
        assertNull(LightTable().delivery(emptyList()))
        assertNull(LightTable().added(7, 4).delivery(listOf(pdf, PdfItem(8, "8.pdf", File("8"), 0, lock = Lock.PASSWORD))))
        // Its pages were all taken out
        assertNull(LightTable().delivery(listOf(pdf)))
    }
}
