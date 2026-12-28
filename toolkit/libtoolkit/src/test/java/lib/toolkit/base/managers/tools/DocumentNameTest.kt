package lib.toolkit.base.managers.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DocumentNameTest {

    @Test
    fun `the extension stays, as it's written`() {
        assertEquals("Plan 2027.docx", renamed("Plan.docx", "Plan 2027"))
        assertEquals("Plan 2027.DOCX", renamed("Plan.DOCX", "Plan 2027.docx"))
        assertEquals("v1.2.docx", renamed("Plan.docx", "v1.2"))
        assertEquals("notes", renamed("readme", "notes"))
    }

    @Test
    fun `what a name can't have is left out`() {
        assertEquals("a-b c.pdf", renamed("x.pdf", "  a/b\n c "))
        assertEquals("What-.pdf", renamed("x.pdf", "What?"))
        assertEquals("hidden.pdf", renamed("x.pdf", "...hidden"))
    }

    @Test
    fun `no name or the same one changes nothing`() {
        assertNull(renamed("Plan.docx", "Plan"))
        assertNull(renamed("Plan.docx", " Plan.docx "))
        assertNull(renamed("Plan.docx", "   "))
        assertNull(renamed("Plan.docx", ".docx"))
        assertNull(renamed("Plan.docx", "///"))
    }

    @Test
    fun `a very long name is cut, not refused`() {
        val name = renamed("x.docx", "ñ".repeat(400))!!
        assertEquals(true, name.toByteArray().size <= 240)
        assertEquals(true, name.endsWith("ñ.docx"))
    }
}
