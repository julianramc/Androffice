package lib.ocr.office

import lib.ocr.text.ScanBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanDocxTest {

    private fun document(vararg pages: List<ScanBlock>) = parts(ScanDocx.write(pages.toList())).getValue("word/document.xml")

    @Test
    fun `it has the parts Word needs, and all are XML`() {
        val parts = parts(ScanDocx.write(listOf(listOf(ScanBlock.Paragraph("Hola")))))
        assertEquals(setOf("[Content_Types].xml", "_rels/.rels", "word/document.xml", "word/styles.xml", "word/numbering.xml", "word/_rels/document.xml.rels"), parts.keys)
        parts.values.forEach(::xml)
    }

    @Test
    fun `titles have their styles and items their marks`() {
        val document = document(listOf(ScanBlock.Paragraph("Title", 1), ScanBlock.Paragraph("Part", 2), ScanBlock.Paragraph("Text"), ScanBlock.Item("One")))
        assertTrue(document.contains("""<w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t xml:space="preserve">Title</w:t></w:r></w:p>"""))
        assertTrue(document.contains("""<w:pStyle w:val="Heading2"/>"""))
        assertTrue(document.contains("""<w:p><w:r><w:t xml:space="preserve">Text</w:t></w:r></w:p>"""))
        assertTrue(document.contains("""<w:numPr><w:ilvl w:val="0"/><w:numId w:val="1"/></w:numPr>"""))
    }

    @Test
    fun `each page starts on a new one`() {
        val document = document(listOf(ScanBlock.Paragraph("One")), emptyList(), listOf(ScanBlock.Paragraph("Three", 1)))
        assertEquals(1, Regex("<w:pageBreakBefore/>").findAll(document).count())
        // In the order Word wants: the style first
        assertTrue(document.contains("""<w:pStyle w:val="Heading1"/><w:pageBreakBefore/>"""))
        assertTrue(document(listOf(ScanBlock.Paragraph("One")), listOf(ScanBlock.Table(listOf(listOf("a", "b"))))).contains("""<w:br w:type="page"/>"""))
    }

    @Test
    fun `a table has its cells and the names of its columns in bold`() {
        val document = document(listOf(ScanBlock.Table(listOf(listOf("Item", "Price"), listOf("Pens", "3")))))
        assertEquals(2, Regex("<w:tr>").findAll(document).count())
        assertEquals(4, Regex("<w:tc>").findAll(document).count())
        assertEquals(2, Regex("<w:gridCol ").findAll(document).count())
        assertEquals(2, Regex("<w:b/>").findAll(document).count())
        // Word wants a paragraph after a table
        assertTrue(document.contains("</w:tbl><w:p/>"))
        xml(document)
    }

    @Test
    fun `text is kept as it is`() {
        val document = document(listOf(ScanBlock.Paragraph("a < b & \"c\" ñ\u0001"), ScanBlock.Paragraph("one\ttwo")))
        assertTrue(document.contains("a &lt; b &amp; &quot;c&quot; ñ</w:t>"))
        assertTrue(document.contains("one</w:t><w:tab/><w:t"))
        assertFalse(document.contains('\u0001'))
        xml(document)
    }

    @Test
    fun `a document of nothing opens too`() = xml(document())
}
