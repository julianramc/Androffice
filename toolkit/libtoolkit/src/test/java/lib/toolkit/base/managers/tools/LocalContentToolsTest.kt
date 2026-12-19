package lib.toolkit.base.managers.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LocalContentToolsTest {

    @get:Rule
    val files = TemporaryFolder()

    private fun folder(name: String, vararg documents: String) = files.newFolder(name).apply {
        documents.forEach { File(this, it).writeText(name) }
    }

    @Test
    fun `documents of the app's former folder move to the new one`() {
        File(folder("Euro-Office", "letter.docx"), "work").mkdir()
        File(files.root, "Euro-Office/work/plan.docx").writeText("plan")
        LocalContentTools.moveDocuments(File(files.root, "Euro-Office"), File(files.root, "Androffice"))
        assertEquals("Euro-Office", File(files.root, "Androffice/letter.docx").readText())
        assertEquals("plan", File(files.root, "Androffice/work/plan.docx").readText())
        assertFalse(File(files.root, "Euro-Office").exists())
    }

    @Test
    fun `a document of the new folder isn't replaced`() {
        folder("Euro-Office", "letter.docx")
        folder("Androffice", "letter.docx")
        LocalContentTools.moveDocuments(File(files.root, "Euro-Office"), File(files.root, "Androffice"))
        assertEquals("Androffice", File(files.root, "Androffice/letter.docx").readText())
        assertEquals("Euro-Office", File(files.root, "Androffice/letter (2).docx").readText())
    }

    @Test
    fun `nothing moves without a former folder or to itself`() {
        LocalContentTools.moveDocuments(File(files.root, "Euro-Office"), File(files.root, "Androffice"))
        assertFalse(File(files.root, "Androffice").exists())
        folder("Euro-Office", "letter.docx")
        LocalContentTools.moveDocuments(File(files.root, "Euro-Office"), File(files.root, "Euro-Office"))
        assertTrue(File(files.root, "Euro-Office/letter.docx").exists())
    }
}
