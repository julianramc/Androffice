package lib.convert

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class DocxWriterTest {

    private fun parts(bytes: ByteArray): Map<String, String> {
        val result = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                result[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
            }
        }
        return result
    }

    @Test
    fun hasTheFilesWordNeeds() {
        val parts = parts(DocxWriter.write(listOf("Hola")))
        assertEquals(setOf("[Content_Types].xml", "_rels/.rels", "word/document.xml"), parts.keys)
        assertTrue(parts.getValue("[Content_Types].xml").contains("wordprocessingml.document.main+xml"))
        assertTrue(parts.getValue("_rels/.rels").contains("word/document.xml"))
    }

    @Test
    fun eachLineIsAParagraphAndEachPageStartsOnANewPage() {
        val document = parts(DocxWriter.write(listOf("Uno\nDos", "Tres"))).getValue("word/document.xml")
        assertEquals(3, Regex("<w:p>").findAll(document).count() - 1)
        assertEquals(1, Regex("<w:br w:type=\"page\"/>").findAll(document).count())
        assertTrue(document.indexOf("Uno") < document.indexOf("Dos"))
        assertTrue(document.indexOf("Dos") < document.indexOf("Tres"))
    }

    @Test
    fun specialCharactersAreWrittenSafely() {
        val document = parts(DocxWriter.write(listOf("a < b & \"c\" ñ\u0001"))).getValue("word/document.xml")
        assertTrue(document, document.contains("a &lt; b &amp; &quot;c&quot; ñ"))
        assertFalse(document.contains("\u0001"))
        // Spaces at the ends are kept
        assertTrue(DocxWriter.paragraph("  sangría").contains("xml:space=\"preserve\""))
    }
}
