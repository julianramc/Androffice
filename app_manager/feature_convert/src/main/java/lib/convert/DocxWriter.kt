package lib.convert

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A plain Word document (docx) of pages of text: each line a paragraph, each page on a new page. */
object DocxWriter {

    private const val CONTENT_TYPES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

    private const val RELATIONSHIPS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

    private const val PAGE_BREAK = "<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>"

    fun write(pages: List<String>): ByteArray {
        val body = StringBuilder()
        pages.forEachIndexed { index, page ->
            if (index > 0) body.append(PAGE_BREAK)
            page.trimEnd().split('\n').forEach { body.append(paragraph(it.trimEnd('\r'))) }
        }
        val document = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>$body<w:sectPr/></w:body></w:document>"""
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            listOf("[Content_Types].xml" to CONTENT_TYPES, "_rels/.rels" to RELATIONSHIPS, "word/document.xml" to document).forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    /** A line as a paragraph; tabs as Word's. */
    fun paragraph(line: String): String {
        if (line.isEmpty()) return "<w:p/>"
        val runs = line.split('\t').joinToString("<w:tab/>") { part ->
            if (part.isEmpty()) "" else "<w:t xml:space=\"preserve\">${escape(part)}</w:t>"
        }
        return "<w:p><w:r>$runs</w:r></w:p>"
    }

    // XML can't have most control characters
    private fun escape(text: String): String = buildString(text.length) {
        for (char in text) {
            when {
                char == '&' -> append("&amp;")
                char == '<' -> append("&lt;")
                char == '>' -> append("&gt;")
                char == '"' -> append("&quot;")
                char < ' ' || char == '\uFFFE' || char == '\uFFFF' -> Unit
                else -> append(char)
            }
        }
    }
}
