package lib.convert

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversionsTest {

    private fun formats(name: String) = Conversions.targets(name).map { it.format }

    @Test
    fun documentsGoToTheOtherTextFormats() {
        assertEquals(listOf("pdf", "odt", "rtf", "txt", "md"), formats("Informe.docx"))
        assertEquals(listOf("pdf", "docx", "rtf", "txt", "md"), formats("notas.ODT"))
        assertEquals(listOf("pdf", "docx", "odt", "rtf", "txt", "md"), formats("viejo.doc"))
        assertEquals(listOf("pdf", "docx", "odt", "rtf", "txt"), formats("apuntes.md"))
        assertTrue(Conversions.targets("Informe.docx").all { it.way == Way.EDITOR && it.editor == Editor.DOCUMENTS })
    }

    @Test
    fun spreadsheetsAndPresentations() {
        assertEquals(listOf("pdf", "ods", "csv"), formats("cuentas.xlsx"))
        assertEquals(listOf("pdf", "xlsx", "ods"), formats("datos.csv"))
        assertEquals(listOf("pdf", "odp"), formats("charla.pptx"))
        assertEquals(Editor.SLIDES, Conversions.targets("charla.ppt").first().editor)
    }

    @Test
    fun pdfsGoToWordExcelTextAndPictures() {
        val targets = Conversions.targets("escaneo.pdf")
        assertEquals(listOf("docx", "xlsx", "txt", "jpg"), targets.map { it.format })
        assertEquals(listOf(Way.PDF_TO_WORD, Way.PDF_TO_EXCEL, Way.PDF_TO_TEXT, Way.PDF_TO_PICTURES), targets.map { it.way })
    }

    @Test
    fun otherFilesCantBeConverted() {
        assertEquals(emptyList<String>(), formats("foto.jpg"))
        assertEquals(emptyList<String>(), formats("sin-extension"))
    }

    @Test
    fun theNewFileHasTheSameNameAndTheNewFormat() {
        assertEquals("Informe.pdf", Conversions.newName("Informe.docx", "pdf"))
        assertEquals("archivo.v2.odt", Conversions.newName("archivo.v2.docx", "odt"))
        assertEquals("sin nombre.txt", Conversions.newName("sin nombre", "txt"))
        assertEquals("escaneo - página 3.jpg", Conversions.pictureName("escaneo.pdf", 3, "página"))
    }

    @Test
    fun knowsTheMimeTypes() {
        assertEquals("application/pdf", Conversions.mimeType("pdf"))
        assertEquals("application/vnd.openxmlformats-officedocument.wordprocessingml.document", Conversions.mimeType("docx"))
        assertEquals("text/csv", Conversions.mimeType("csv"))
        assertEquals("text/markdown", Conversions.mimeType("md"))
        assertEquals("application/octet-stream", Conversions.mimeType("xyz"))
    }
}
