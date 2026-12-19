package lib.editors.gbase.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class OcrSourceTest {

    @Test
    fun `a PDF that is shown is read`() {
        assertEquals(File("a.pdf"), OcrSource.pdf(viewed = File("a.pdf"), edited = null, isPdfEditor = false))
        assertEquals(File("b.PDF"), OcrSource.pdf(viewed = File("b.PDF"), edited = File("c.docx"), isPdfEditor = false))
    }

    @Test
    fun `a PDF in the PDF editor is read`() =
        assertEquals(File("a.pdf"), OcrSource.pdf(viewed = null, edited = File("a.pdf"), isPdfEditor = true))

    @Test
    fun `other documents are not`() {
        assertNull(OcrSource.pdf(viewed = File("a.djvu"), edited = null, isPdfEditor = false))
        assertNull(OcrSource.pdf(viewed = File("a.xps"), edited = null, isPdfEditor = false))
        assertNull(OcrSource.pdf(viewed = null, edited = File("a.docx"), isPdfEditor = false))
        assertNull(OcrSource.pdf(viewed = null, edited = File("a.pdf"), isPdfEditor = false))
        assertNull(OcrSource.pdf(viewed = null, edited = null, isPdfEditor = true))
    }
}
