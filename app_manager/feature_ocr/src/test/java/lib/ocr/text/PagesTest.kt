package lib.ocr.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PagesTest {

    @Test
    fun `a page with almost no text is read from its picture`() {
        assertTrue(Pages.needsOcr(""))
        assertTrue(Pages.needsOcr("  12 \n 3 "))
        assertTrue(Pages.needsOcr("Página 1 de 2"))
        assertFalse(Pages.needsOcr("Este documento ya tiene su texto, así que no hace falta leerlo."))
    }

    @Test
    fun `pages are joined with a blank line, without the empty ones`() {
        assertEquals("uno\n\ndos", Pages.join(listOf(" uno\n", "  ", "", "dos")))
        assertEquals("", Pages.join(emptyList()))
    }

    @Test
    fun `PDFs are told from pictures by how they start`() {
        assertTrue(Pages.isPdf("%PDF-1.7\n%âãÏÓ".toByteArray()))
        assertTrue(Pages.isPdf("\n\n%PDF-1.4".toByteArray()))
        assertFalse(Pages.isPdf(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())))
        assertFalse(Pages.isPdf(ByteArray(0)))
    }
}
