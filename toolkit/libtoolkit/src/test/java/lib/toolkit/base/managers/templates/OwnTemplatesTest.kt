package lib.toolkit.base.managers.templates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class OwnTemplatesTest {

    @get:Rule
    val files = TemporaryFolder()

    private val templates by lazy { OwnTemplates(File(files.root, "templates")) }

    private fun document(text: String = "text") = files.newFile().apply { writeText(text) }

    private fun add(name: String, text: String = "text") = templates.add(name, "docx", document(text)) { it.write(1) }

    @Test
    fun `a template has its document, its name and its picture`() {
        assertTrue(templates.list().isEmpty())
        val added = add("Visit report", "contents")!!
        val found = templates.list().single()
        assertEquals("Visit report", found.name)
        assertEquals("docx", found.extension)
        assertEquals("contents", found.file.readText())
        assertNotNull(found.picture)
        assertEquals(added.file, found.file)
    }

    @Test
    fun `without a picture it's a template too`() {
        templates.add("Locked", "xlsx", document()) { throw IOException("not drawn") }
        assertNull(templates.list().single().picture)
    }

    @Test
    fun `one with the same name doesn't replace the other`() {
        add("Letter", "first")
        add("Letter", "second")
        assertEquals(setOf("Letter", "Letter (2)"), templates.list().map { it.name }.toSet())
    }

    @Test
    fun `names that can't be of files are changed`() {
        assertEquals("a-b", add("a/b")!!.name)
        assertNull(add("   "))
    }

    @Test
    fun `renaming takes its picture along`() {
        add("Letter")
        assertTrue(templates.rename(templates.list().single(), "Company letter"))
        val renamed = templates.list().single()
        assertEquals("Company letter", renamed.name)
        assertNotNull(renamed.picture)
        add("Letter")
        // Not over another one
        assertFalse(templates.rename(templates.list().first { it.name == "Letter" }, "Company letter"))
    }

    @Test
    fun `removing leaves nothing of it`() {
        add("Letter")
        templates.remove(templates.list().single())
        assertTrue(templates.list().isEmpty())
        assertTrue(File(files.root, "templates").listFiles()!!.isEmpty())
    }
}
