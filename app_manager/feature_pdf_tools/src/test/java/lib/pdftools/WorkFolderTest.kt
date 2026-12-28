package lib.pdftools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WorkFolderTest {

    @get:Rule
    val cache = TemporaryFolder()

    @Test
    fun `each screen has its own, and takes it away`() {
        val first = WorkFolder(cache.root, "tools")
        File(first.folder, "1").writeText("a")
        val second = WorkFolder(cache.root, "tools")
        File(second.folder, "1").writeText("b")
        assertEquals("a", File(first.folder, "1").readText())
        first.close()
        assertFalse(first.folder.exists())
        assertEquals("b", File(second.folder, "1").readText())
        second.close()
    }

    @Test
    fun `what was left by a screen that couldn't goes with the next one`() {
        val left = File(cache.root, "tools/old/1").apply { parentFile!!.mkdirs(); writeText("a") }
        // As it was before: files in the folder itself
        val older = File(cache.root, "tools/2").apply { writeText("a") }
        val other = File(cache.root, "unlock/3").apply { parentFile!!.mkdirs(); writeText("a") }
        WorkFolder(cache.root, "tools").use {
            assertFalse(left.exists())
            assertFalse(older.exists())
            assertTrue(other.exists())
        }
    }

    @Test
    fun `shared files stay until the next ones`() {
        val source = File(cache.root, "source").apply { writeText("a") }
        val (invoice, certificate) = SharedFiles.put(cache.root, listOf(source to "a.pdf", source to "a.pdf"))
        assertEquals("a", invoice.readText())
        assertEquals("a.pdf", invoice.name)
        assertEquals("a (2).pdf", certificate.name)
        val next = SharedFiles.put(cache.root, listOf(source to "../b.pdf")).single()
        assertFalse(invoice.exists())
        assertEquals("b.pdf", next.name)
        assertEquals(invoice.parentFile, next.parentFile)
    }

    @Test
    fun `shared files are forgotten after a while`() {
        val source = File(cache.root, "source").apply { writeText("a") }
        val shared = SharedFiles.put(cache.root, listOf(source to "a.pdf")).single()
        SharedFiles.forget(cache.root, now = System.currentTimeMillis() + 10 * 60 * 1000)
        assertTrue(shared.exists())
        SharedFiles.forget(cache.root, now = System.currentTimeMillis() + 2 * 60 * 60 * 1000)
        assertFalse(shared.exists())
    }

    @Test
    fun `a PDF is told by what it has`() {
        fun file(text: String) = File(cache.root, "f").apply { writeText(text) }
        assertTrue(file("%PDF-1.7\n").isPdf())
        assertTrue(file("\n\n%PDF-1.4\n").isPdf())
        assertFalse(file("JFIF").isPdf())
        assertFalse(file("").isPdf())
    }
}
