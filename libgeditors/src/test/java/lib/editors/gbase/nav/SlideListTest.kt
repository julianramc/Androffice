package lib.editors.gbase.nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SlideListTest {

    @Test
    fun `the first slide can't go up nor the last one down`() {
        assertEquals(null, slideAbove(0))
        assertEquals(1, slideAbove(2))
        assertEquals(3, slideBelow(2, count = 4))
        assertEquals(null, slideBelow(3, count = 4))
    }

    @Test
    fun `notes are only written when they changed`() {
        val draft = NotesDraft(slide = 2, before = "Say hello")
        assertEquals(null, draft.changed("Say hello"))
        assertEquals("Say hello!", draft.changed("Say hello!"))
        assertEquals("", draft.changed(""))
        // The engine's lines end otherwise than the field's
        assertEquals(null, NotesDraft(0, "one\r\ntwo\r").changed("one\ntwo"))
    }

    @Test
    fun `what was written is what was there the next time`() {
        val draft = NotesDraft(0, "a")
        assertEquals("b", draft.changed("b"))
        assertEquals(null, draft.kept("b").changed("b"))
    }

    @Test
    fun `a short line is a subject, several are a text`() {
        assertTrue(isTopic("The water cycle for children"))
        assertTrue(isTopic("  The water cycle\n"))
        assertFalse(isTopic("Evaporation\nCondensation\nRain"))
        assertFalse(isTopic("word ".repeat(100)))
        assertFalse(isTopic("  "))
    }
}
