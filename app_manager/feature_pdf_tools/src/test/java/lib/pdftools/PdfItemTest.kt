package lib.pdftools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class PdfItemTest {

    private val locked = PdfItem(1, "1.pdf", File("1"), 0, lock = Lock.PASSWORD)

    @Test
    fun `a password that isn't the author's leaves its limits`() {
        val opened = locked.tried(Lock.AUTHOR)
        assertEquals(Lock.AUTHOR, opened.lock)
        // Neither the one that opens it nor another one is the author's
        assertEquals(Lock.WRONG_AUTHOR, opened.tried(Lock.AUTHOR).lock)
        assertEquals(Lock.WRONG_AUTHOR, opened.tried(Lock.WRONG).lock)
        assertNull(opened.tried(null).lock)
        assertEquals(Lock.WRONG, locked.tried(Lock.WRONG).lock)
    }
}
