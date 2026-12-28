package lib.editors.gbase.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LeftPlaceTest {

    @Test
    fun `it goes once to the page the document was left at`() {
        val place = LeftPlace(page = 18)
        assertEquals(17, place.take(pages = 64))
        assertNull(place.take(pages = 64))
    }

    @Test
    fun `it waits until that page is laid out`() {
        val place = LeftPlace(page = 18)
        assertNull(place.take(pages = 3))
        assertNull(place.take(pages = 17))
        assertEquals(17, place.take(pages = 18))
    }

    @Test
    fun `who does something before stays where they are`() {
        val place = LeftPlace(page = 18)
        assertNull(place.take(pages = 3))
        place.forget()
        assertNull(place.take(pages = 64))
    }

    @Test
    fun `the first page is where documents open`() {
        assertNull(LeftPlace(page = 1).take(pages = 64))
        assertNull(LeftPlace(page = 0).take(pages = 64))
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
