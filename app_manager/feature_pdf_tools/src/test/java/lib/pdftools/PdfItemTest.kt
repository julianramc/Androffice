package lib.pdftools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PdfItemTest {

    private fun pdf(id: Int, pages: Int = 4) = PdfItem(id, "$id.pdf", File("$id"), pages)
    private val picture = PdfItem(9, "photo.jpg", File("9"), 1, isPicture = true)

    @Test
    fun `it moves up and down among the others`() {
        val items = listOf(pdf(1), pdf(2), pdf(3))
        assertEquals(listOf(2, 1, 3), items.moved(2, -1).map { it.id })
        assertEquals(listOf(1, 3, 2), items.moved(2, 1).map { it.id })
        assertEquals(items, items.moved(1, -1))
        assertEquals(items, items.moved(3, 1))
        assertEquals(items, items.moved(7, 1))
    }

    @Test
    fun `all its pages turn together, or one`() {
        val turned = pdf(1, 3).turned()
        assertEquals(listOf(90, 90, 90), (1..3).map { turned.turn(it) })
        assertEquals(listOf(90, 180, 90), (1..3).map { turned.turned(2).turn(it) })
        assertEquals(0, turned.turned().turned().turned().turn(1))
        assertEquals(270, picture.turned().turned().turned().turn(1))
    }

    @Test
    fun `a page is left out and taken back`() {
        val without = pdf(1).toggled(2)
        assertEquals("1, 3-4", without.pages)
        assertEquals(setOf(1, 3, 4), without.chosen)
        assertEquals("", without.toggled(2).pages)
    }

    @Test
    fun `the last page can't be left out`() {
        val one = pdf(1).copy(pages = "3")
        assertEquals(one, one.toggled(3))
    }

    @Test
    fun `what was written wrong starts again from all of them`() {
        assertEquals("1-3", pdf(1).copy(pages = "9-x").toggled(4).pages)
    }

    @Test
    fun `it can't be used while it's locked or its pages are wrong`() {
        assertTrue(pdf(1).isValid)
        assertTrue(picture.isValid)
        assertFalse(pdf(1).copy(pages = "8").isValid)
        assertFalse(pdf(1).copy(lock = Lock.PASSWORD).isValid)
    }

    @Test
    fun `it tells the builder what to take`() {
        val source = pdf(1).copy(pages = "2-3").turned(3).source() as PdfSource.Pages
        assertEquals(setOf(2, 3), source.pages)
        assertEquals(mapOf(3 to 90), source.turns)
        assertEquals(90, (picture.turned().source() as PdfSource.Picture).turn)
        assertNull(pdf(1).copy(pages = "8").source())
    }

    @Test
    fun `a password that isn't the author's leaves its limits`() {
        val opened = pdf(1, 0).copy(lock = Lock.PASSWORD).tried(Lock.AUTHOR)
        assertEquals(Lock.AUTHOR, opened.lock)
        // Neither the one that opens it nor another one is the author's
        assertEquals(Lock.WRONG_AUTHOR, opened.tried(Lock.AUTHOR).lock)
        assertEquals(Lock.WRONG_AUTHOR, opened.tried(Lock.WRONG).lock)
        assertNull(opened.tried(null).lock)
        assertEquals(Lock.WRONG, pdf(1, 0).copy(lock = Lock.PASSWORD).tried(Lock.WRONG).lock)
    }

    @Test
    fun `the ones that can't be with others are shared on their own`() {
        val limited = pdf(2, 0).copy(lock = Lock.AUTHOR, apart = File("2.open"))
        val delivery = listOf(pdf(1), limited, picture).delivery()!!
        assertEquals(listOf(1, 9), delivery.together.map { it.id })
        assertEquals(listOf(2), delivery.apart.map { it.id })
        assertEquals(emptyList<PdfItem>(), listOf(limited).delivery()!!.together)
    }

    @Test
    fun `nothing is shared until every file can go`() {
        assertNull(emptyList<PdfItem>().delivery())
        assertNull(listOf(pdf(1), pdf(2, 0).copy(lock = Lock.PASSWORD)).delivery())
        assertNull(listOf(pdf(1), pdf(2).copy(pages = "8")).delivery())
    }

    @Test
    fun `the new one is called like the first of them`() {
        assertEquals("Invoice.pdf", listOf(pdf(1).copy(name = "Invoice.PDF"), picture).delivery()!!.name)
        assertEquals("photo.pdf", listOf(picture, pdf(1)).delivery()!!.name)
        assertEquals("Certificate v1.2.pdf", listOf(pdf(1).copy(name = "Certificate v1.2")).delivery()!!.name)
    }
}
