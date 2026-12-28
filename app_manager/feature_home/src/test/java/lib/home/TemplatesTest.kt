package lib.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

class TemplatesTest {

    private val assets = File("src/main/assets/gallery")

    @Test
    fun `each template is there in both languages, with its picture`() {
        for (language in Template.LANGUAGES) for (template in Template.entries) {
            val document = File(assets, template.document(language).removePrefix("gallery/"))
            assertTrue(document.path, document.isFile)
            assertTrue(File(assets, template.picture(language).removePrefix("gallery/")).isFile)
            ZipFile(document).use { zip -> assertTrue(zip.getEntry("[Content_Types].xml") != null) }
        }
    }

    @Test
    fun `nothing else is in the app's file`() {
        val listed = Template.LANGUAGES.flatMap { language -> Template.entries.flatMap { listOf(it.document(language), it.picture(language)) } }.toSet()
        assertEquals(listed, assets.walk().filter { it.isFile }.map { "gallery/" + it.relativeTo(assets).invariantSeparatorsPath }.toSet())
    }

    @Test
    fun `other languages have them in English`() {
        assertEquals("gallery/es/budget.xlsx", Template.BUDGET.document("es"))
        assertEquals("gallery/en/budget.xlsx", Template.BUDGET.document("fr"))
    }

    @Test
    fun `there are some of each kind`() {
        for (kind in listOf(DocumentKind.DOCS, DocumentKind.CELLS, DocumentKind.SLIDES)) assertTrue(Template.entries.count { it.kind == kind } >= 3)
        assertEquals(DocumentKind.SLIDES, Template.PITCH.kind)
    }
}
