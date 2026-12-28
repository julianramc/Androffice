package lib.editors.gbase.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingBarsTest {

    private val bars = ReadingBars(distance = 24f).apply { enabled = true }

    @Test
    fun `reading on hides them, after some distance`() {
        assertFalse(bars.onScroll(10f, position = 110f, end = 1000f))
        assertFalse(bars.hidden)
        assertTrue(bars.onScroll(20f, position = 130f, end = 1000f))
        assertTrue(bars.hidden)
        assertFalse(bars.onScroll(200f, position = 330f, end = 1000f))
    }

    @Test
    fun `scrolling back shows them`() {
        bars.onScroll(100f, 200f, 1000f)
        assertFalse(bars.onScroll(-10f, 190f, 1000f))
        assertTrue(bars.hidden)
        assertTrue(bars.onScroll(-20f, 170f, 1000f))
        assertFalse(bars.hidden)
    }

    @Test
    fun `a change of direction starts counting again`() {
        bars.onScroll(20f, 120f, 1000f)
        bars.onScroll(-1f, 119f, 1000f)
        assertFalse(bars.onScroll(20f, 139f, 1000f))
        assertFalse(bars.hidden)
    }

    @Test
    fun `they are there at the document's start`() {
        bars.onScroll(100f, 200f, 1000f)
        assertTrue(bars.onScroll(-5f, 0f, 1000f))
        assertFalse(bars.hidden)
    }

    @Test
    fun `they stay away at its end, also with the room that leaves`() {
        bars.onScroll(100f, 990f, 1000f)
        assertFalse(bars.onScroll(30f, 1000f, 1000f))
        assertFalse(bars.onScroll(30f, 90f, 90f))
        assertTrue(bars.hidden)
        assertTrue(bars.onScroll(-30f, 60f, 90f))
    }

    @Test
    fun `short documents keep them`() {
        assertFalse(bars.onScroll(30f, 30f, 30f))
        assertFalse(bars.hidden)
    }

    @Test
    fun `a tap brings them back`() {
        assertFalse(bars.show())
        bars.onScroll(100f, 200f, 1000f)
        assertTrue(bars.show())
        assertFalse(bars.hidden)
        assertFalse(bars.onScroll(20f, 220f, 1000f))
    }

    @Test
    fun `not while editing`() {
        bars.onScroll(100f, 200f, 1000f)
        bars.enabled = false
        assertFalse(bars.hidden)
        assertFalse(bars.onScroll(100f, 300f, 1000f))
        assertFalse(bars.hidden)
    }

    @Test
    fun `the chapter is the last heading before the place`() {
        val chapters = listOf(Chapter("Introducción", 0, 40f), Chapter("Método", 2, 100f), Chapter("Medidas", 2, 200f), Chapter("Conclusión", 9, 0f))
        assertEquals(null, chapterAt(chapters, 0, 10f))
        assertEquals("Introducción", chapterAt(chapters, 1, 0f))
        assertEquals("Introducción", chapterAt(chapters, 2, 50f))
        assertEquals("Método", chapterAt(chapters, 2, 150f))
        assertEquals("Medidas", chapterAt(chapters, 8, 0f))
        assertEquals("Conclusión", chapterAt(chapters, 12, 0f))
        assertEquals(null, chapterAt(emptyList(), 3, 0f))
    }

    @Test
    fun `headings without a page don't count`() {
        assertEquals(null, chapterAt(listOf(Chapter("Sin lugar", -1, 0f)), 3, 0f))
    }
}
