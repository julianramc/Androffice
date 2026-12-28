package lib.editors.gbase.drag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DropsTest {

    @Test
    fun `text and pictures of any app go in a document`() {
        assertTrue(Drops.takes(listOf("text/plain")))
        assertTrue(Drops.takes(listOf("text/html", "text/plain")))
        assertTrue(Drops.takes(listOf("image/jpeg")))
    }

    @Test
    fun `other things don't`() {
        assertFalse(Drops.takes(emptyList()))
        assertFalse(Drops.takes(listOf("application/pdf")))
        assertFalse(Drops.takes(listOf("text/vnd.android.intent")))
        assertFalse(Drops.takes(listOf("text/uri-list")))
    }

    @Test
    fun `text let go in its own document is moved, and what is from elsewhere stays there too`() {
        assertEquals(Drop.MOVE, Drops.of(own = true, cells = false, picture = false))
        assertEquals(Drop.PASTE, Drops.of(own = false, cells = false, picture = false))
        assertEquals(Drop.PASTE, Drops.of(own = false, cells = true, picture = false))
        assertEquals(Drop.PICTURE, Drops.of(own = false, cells = false, picture = true))
    }

    @Test
    fun `cells aren't moved in their own sheet, nor pictures in theirs`() {
        assertNull(Drops.of(own = true, cells = true, picture = false))
        assertNull(Drops.of(own = true, cells = false, picture = true))
    }

    @Test
    fun `what the finger takes shows how it starts`() {
        assertEquals("Hello", Drops.label("  Hello \n"))
        assertEquals("First line…", Drops.label("First line\nSecond line"))
        assertEquals("One, two…", Drops.label("One, two\tthree", 8))
        assertEquals("One two three four…", Drops.label("One two three four five", 18))
        assertEquals("", Drops.label(" \n "))
    }
}
