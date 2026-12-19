package lib.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class OfficeTextTest {

    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            entries.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    private fun read(kind: Kind, vararg entries: Pair<String, String>) = OfficeText.read(kind, ByteArrayInputStream(zip(*entries)))

    @Test
    fun readsTheParagraphsOfAWordDocument() {
        val document = """<w:document><w:body>
            <w:p><w:r><w:t>Contrato de </w:t></w:r><w:r><w:t xml:space="preserve">arriendo</w:t></w:r></w:p>
            <w:p><w:r><w:t>Canon:</w:t><w:tab/><w:t>$1.200.000 &amp; IVA</w:t></w:r></w:p>
            </w:body></w:document>"""
        assertEquals("Contrato de arriendo\nCanon:\t$1.200.000 & IVA", read(Kind.DOCX, "word/document.xml" to document))
    }

    @Test
    fun readsTheCellsOfASpreadsheet() {
        val shared = "<sst><si><t>Nombre</t></si><si><r><t>Pe</t></r><r><t>dro</t></r></si></sst>"
        val sheet = """<worksheet><sheetData><row><c t="s"><v>0</v></c><c t="s"><v>1</v></c><c><v>42</v></c>
            <c t="inlineStr"><is><t>Celda propia</t></is></c></row></sheetData></worksheet>"""
        val text = read(Kind.XLSX, "xl/sharedStrings.xml" to shared, "xl/worksheets/sheet1.xml" to sheet)
        assertTrue(text, text.contains("Nombre"))
        assertTrue(text, text.contains("Pedro"))
        assertTrue(text, text.contains("42"))
        assertTrue(text, text.contains("Celda propia"))
    }

    @Test
    fun readsTheSlidesInTheirOrder() {
        val slide = { text: String -> "<p:sld><a:p><a:r><a:t>$text</a:t></a:r></a:p></p:sld>" }
        val text = read(Kind.PPTX, "ppt/slides/slide10.xml" to slide("Diez"), "ppt/slides/slide2.xml" to slide("Dos"), "ppt/slides/slide1.xml" to slide("Uno"))
        assertEquals("Uno\nDos\nDiez", text)
    }

    @Test
    fun readsOpenDocuments() {
        val content = """<office:document-content><office:body><office:text>
            <text:h>Informe</text:h><text:p>Hola<text:s/>mundo</text:p></office:text></office:body></office:document-content>"""
        assertEquals("Informe\nHola mundo", read(Kind.ODF, "content.xml" to content))
    }

    @Test
    fun readsNumberedCharacters() {
        assertEquals("año é", OfficeText.xmlText("<p><t>a&#241;o &#xE9;</t></p>"))
    }

    @Test
    fun stopsAtTheLimit() {
        val document = "<w:document><w:p><w:t>" + "palabra ".repeat(1000) + "</w:t></w:p></w:document>"
        val text = OfficeText.read(Kind.DOCX, ByteArrayInputStream(zip("word/document.xml" to document)), limit = 100)
        assertEquals(100, text.length)
    }
}
