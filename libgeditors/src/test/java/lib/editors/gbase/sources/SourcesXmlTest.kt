package lib.editors.gbase.sources

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SourcesXmlTest {

    @Test
    fun `writes and reads Word OpenXML bibliography sources with special characters`() {
        val sources = listOf(
            Source(
                tag = "Paz26",
                kind = SourceKind.BOOK,
                authors = "Paz, Ana; Gil, Juan",
                year = "2026",
                title = "Café & Cacao <Colombia>",
                publisher = "Editorial \"Andes\""
            ),
            Source(
                tag = "Roa25",
                kind = SourceKind.ARTICLE,
                authors = "Banco Central",
                year = "2025",
                title = "Tasas y crédito",
                within = "Revista Económica",
                volume = "14",
                issue = "2",
                pages = "10-25",
                url = "https://ejemplo.org/a?x=1&y=2"
            )
        )

        val xml = SourcesXml.write(sources)
        assertTrue(xml.contains("xmlns:b=\"http://schemas.openxmlformats.org/officeDocument/2006/bibliography\""))
        assertTrue(xml.contains("Café &amp; Cacao &lt;Colombia&gt;"))
        assertTrue(xml.contains("<b:Corporate>Banco Central</b:Corporate>"))

        val parsed = SourcesXml.parse(xml)
        assertEquals(sources, parsed)
    }

    @Test
    fun `empty or malformed xml yields empty list`() {
        assertEquals(emptyList<Source>(), SourcesXml.parse(""))
        assertEquals(emptyList<Source>(), SourcesXml.parse("   "))
    }
}
