package lib.home

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.GregorianCalendar

class NoteNameTest {

    @Test
    fun `a note is named with the day and the time it was begun, which sort by themselves`() {
        assertEquals("Nota dictada 2026-12-28 21.05.docx", noteName("Nota dictada", GregorianCalendar(2026, 11, 28, 21, 5)))
        assertEquals("Dictated note 2027-01-03 09.40.docx", noteName("Dictated note", GregorianCalendar(2027, 0, 3, 9, 40)))
    }
}
