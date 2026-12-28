package lib.editors.gbase.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LeftPlaceTest {

    @Test
    fun `it goes once to the page the document was left at`() {
        val place = LeftPlace(page = 18, of = 64)
        assertEquals(17, place.take(pages = 64))
        assertNull(place.take(pages = 64))
    }

    @Test
    fun `it waits until that page is laid out`() {
        val place = LeftPlace(page = 18, of = 64)
        assertNull(place.take(pages = 3))
        assertNull(place.take(pages = 17))
        assertEquals(17, place.take(pages = 18))
    }

    @Test
    fun `who does something before stays where they are`() {
        val place = LeftPlace(page = 18, of = 64)
        assertNull(place.take(pages = 3))
        place.forget()
        assertNull(place.take(pages = 64))
        assertNull(place.takeShare())
    }

    @Test
    fun `without pages it goes on as far down as it was`() {
        val place = LeftPlace(page = 350, of = 0)
        assertEquals(0.35f, place.takeShare()!!, 0.001f)
        assertNull(place.takeShare())
        assertNull(LeftPlace(page = 0, of = 0).takeShare())
    }

    @Test
    fun `a document left in one view goes on near there in the other`() {
        assertEquals(0.5f, LeftPlace(page = 33, of = 64).takeShare()!!, 0.001f)
        assertNull(LeftPlace(page = 1, of = 64).takeShare())
        // How many pages there are has to be known
        val place = LeftPlace(page = 500, of = 0)
        assertNull(place.take(pages = 10, isWhole = false))
        assertEquals(32, place.take(pages = 64))
    }

    @Test
    fun `the first page is where documents open`() {
        assertNull(LeftPlace(page = 1, of = 64).take(pages = 64))
        assertNull(LeftPlace(page = 0, of = 0).take(pages = 64))
    }

    @Test
    fun `a cover is as high as the page, within what a card shows`() {
        assertEquals(CoverSize(480, 679), CoverSize.of(210.0, 297.0))
        assertEquals(CoverSize(480, 270), CoverSize.of(254.0, 142.875))
        // A long receipt or a banner: only its start, or a low strip
        assertEquals(CoverSize(480, 960), CoverSize.of(80.0, 900.0))
        assertEquals(CoverSize(480, 120), CoverSize.of(900.0, 80.0))
        assertEquals(CoverSize(480, 679), CoverSize.of(0.0, 0.0))
    }
}
