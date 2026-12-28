package lib.home.provider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DocumentTreeTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val root by lazy { folder.newFolder("documents") }
    private val tree by lazy { DocumentTree(root) }

    private fun put(path: String, date: Long = 0) = File(root, path).apply {
        parentFile!!.mkdirs()
        writeText(path)
        setLastModified(1_000_000_000_000 + date * 1000)
    }

    @Before
    fun files() {
        put("Report.docx", 1)
        put("Work/Bills/March.xlsx", 9)
        put("Work/Plan.pdf", 5)
        put(".hidden/key.txt", 20)
    }

    @Test
    fun `a file has an id by its place in the folder`() {
        assertEquals("/", tree.idOf(root))
        assertEquals("/Work/Plan.pdf", tree.idOf(File(root, "Work/Plan.pdf")))
        assertEquals(File(root, "Work/Plan.pdf").canonicalFile, tree.file("/Work/Plan.pdf"))
        assertEquals(root.canonicalFile, tree.file("/"))
    }

    @Test
    fun `nothing out of the folder can be reached`() {
        folder.newFile("secret.txt")
        assertNull(tree.file("/../secret.txt"))
        assertNull(tree.file("/Work/../../secret.txt"))
        assertNull(tree.file("../secret.txt"))
        assertNull(tree.file("/.hidden/key.txt"))
        // One whose name begins like the folder's
        folder.newFolder("documents2").resolve("other.txt").writeText("x")
        assertNull(tree.file("/../documents2/other.txt"))
        assertNull(tree.file("/Nothing.docx"))
    }

    @Test
    fun `a link in it that leads out isn't followed`() {
        val secret = folder.newFile("secret.txt")
        java.nio.file.Files.createSymbolicLink(File(root, "link.txt").toPath(), secret.toPath())
        assertNull(tree.file("/link.txt"))
        assertFalse(tree.children("/").any { it.name == "link.txt" })
    }

    @Test
    fun `what a folder has, without what is hidden`() =
        assertEquals(setOf("Report.docx", "Work"), tree.children("/").map { it.name }.toSet())

    @Test
    fun `a folder holds what is in it, at any depth`() {
        assertTrue(tree.isInside("/Work", "/Work/Bills/March.xlsx"))
        assertTrue(tree.isInside("/", "/Report.docx"))
        assertFalse(tree.isInside("/Work", "/Report.docx"))
        assertFalse(tree.isInside("/Wor", "/Work"))
    }

    @Test
    fun `the last ones and a search look in every folder`() {
        assertEquals(listOf("March.xlsx", "Plan.pdf"), tree.latest(2).map { it.name })
        assertEquals(listOf("March.xlsx"), tree.search("mar", 10).map { it.name })
    }

    @Test
    fun `what is new has a name of its own, and no name leads elsewhere`() {
        assertEquals("Report (2).docx", tree.newFile("/", "Report.docx")!!.name)
        assertEquals("New.docx", tree.newFile("/Work", "New.docx")!!.name)
        assertEquals(File(root, "Work").canonicalFile, tree.newFile("/Work", "../../New.docx")!!.parentFile)
        assertNull(tree.newFile("/Report.docx", "New.docx"))
    }
}
