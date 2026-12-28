package lib.editors.gbase.show

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotesPagesTest {

    private val pages = NotesPages(16.0 / 9)

    @Test
    fun `the slide over its notes`() {
        assertEquals(497 to 280, pages.slideWidth to pages.slideHeight)
        assertTrue(pages.notesTop in (pages.margin + 280)..400)
        // Slides upright leave room too
        assertTrue(NotesPages(0.75).let { it.bottom - it.notesTop } > 300)
    }

    @Test
    fun `notes that fit are on one page`() {
        assertEquals(listOf(0 until 0), pages.split(emptyList()))
        assertEquals(listOf(0 until 3), pages.split(listOf(20, 40, 60)))
    }

    @Test
    fun `long notes go on on other pages`() {
        val lines = List(100) { (it + 1) * 20 }
        val split = pages.split(lines)
        assertEquals(lines.indices.toList(), split.flatten())
        assertEquals(4, split.size)
        // The first page has the slide, and the others more lines
        assertTrue(split[0].count() < split[1].count())
        assertEquals(37, split[1].count())
    }

    @Test
    fun `a line higher than the room doesn't stop it`() {
        assertEquals(listOf(0 until 0, 0 until 1, 1 until 2), pages.split(listOf(900, 920)))
    }
}
