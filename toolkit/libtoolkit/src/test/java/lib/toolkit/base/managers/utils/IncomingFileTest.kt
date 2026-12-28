package lib.toolkit.base.managers.utils

import lib.toolkit.base.managers.tools.FileExtensions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class IncomingFileTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun file(content: ByteArray) = folder.newFile().apply { writeBytes(content) }

    private fun zip(vararg entries: Pair<String, String>) = folder.newFile().apply {
        ZipOutputStream(outputStream()).use { zip ->
            entries.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
            }
        }
    }

    @Test
    fun `the extension of the name comes first`() {
        assertEquals(FileExtensions.MD, IncomingFile.extension("notes.md", "text/plain", file("# Hi".toByteArray())))
    }

    @Test
    fun `without one in the name the type tells it`() {
        assertEquals(FileExtensions.XLSX, IncomingFile.extension("DOC-WA0001.", FileExtensions.XLSX.mimeType, file(ByteArray(0))))
    }

    @Test
    fun `a name ending in an unknown extension doesn't hide the type`() {
        assertEquals(FileExtensions.PDF, IncomingFile.extension("invoice v1.2", "application/pdf", file(ByteArray(0))))
    }

    @Test
    fun `a download without name or type is recognized by its content`() {
        val octets = "application/octet-stream"
        assertEquals(FileExtensions.PDF, IncomingFile.extension("1234", octets, file("%PDF-1.7\n".toByteArray())))
        assertEquals(FileExtensions.RTF, IncomingFile.extension("1234", octets, file("{\\rtf1".toByteArray())))
        assertEquals(FileExtensions.TXT, IncomingFile.extension("1234", octets, file("año, ñandú\n".toByteArray())))
        assertEquals(FileExtensions.DOCX, IncomingFile.extension("1234", octets, zip("word/document.xml" to "")))
        assertEquals(FileExtensions.XLSX, IncomingFile.extension("1234", null, zip("[Content_Types].xml" to "", "xl/workbook.xml" to "")))
        assertEquals(FileExtensions.PPTX, IncomingFile.extension("1234", null, zip("ppt/presentation.xml" to "")))
        assertEquals(FileExtensions.ODT, IncomingFile.extension("1234", null, zip("mimetype" to FileExtensions.ODT.mimeType)))
    }

    @Test
    fun `an office file sent as a zip is an office file`() {
        assertEquals(FileExtensions.DOCX, IncomingFile.extension("1234", "application/zip", zip("word/document.xml" to "")))
    }

    @Test
    fun `other content is unknown`() {
        assertEquals(FileExtensions.UNKNOWN, IncomingFile.extension("1234", null, file(byteArrayOf(0, 1, 2, 3))))
        assertEquals(FileExtensions.UNKNOWN, IncomingFile.extension("1234", null, file(ByteArray(0))))
        assertEquals(FileExtensions.UNKNOWN, IncomingFile.extension("1234", null, zip("photo.jpg" to "")))
        assertEquals(FileExtensions.UNKNOWN, IncomingFile.extension("1234", null, file("PK\u0003\u0004broken".toByteArray())))
    }

    @Test
    fun `a name never leaves its folder`() {
        assertEquals("evil.docx", IncomingFile.safeName("../../shared_prefs/evil.docx"))
        assertEquals("evil.docx", IncomingFile.safeName("..\\evil.docx"))
        assertEquals("document", IncomingFile.safeName(".."))
        assertEquals("document", IncomingFile.safeName(" "))
        assertEquals("a_b_.txt", IncomingFile.safeName("a:b\u0000.txt"))
    }

    @Test
    fun `a long name keeps its extension`() {
        val name = IncomingFile.safeName("ñ".repeat(300) + ".docx")
        assertTrue(name.endsWith(".docx"))
        assertTrue(name.toByteArray().size <= 200)
    }

    @Test
    fun `the file name gets the extension it lacks`() {
        assertEquals("Report.docx", IncomingFile.fileName("Report", FileExtensions.DOCX))
        assertEquals("Report.DOCX", IncomingFile.fileName("Report.DOCX", FileExtensions.DOCX))
        assertEquals("invoice v1.2.pdf", IncomingFile.fileName("invoice v1.2", FileExtensions.PDF))
        assertEquals("DOC-WA0001.pdf", IncomingFile.fileName("DOC-WA0001.", FileExtensions.PDF))
    }

    @Test
    fun `a file never replaces another of its name`() {
        val first = IncomingFile.uniqueFile(folder.root, "a.b.pdf").apply { writeText("1") }
        val second = IncomingFile.uniqueFile(folder.root, "a.b.pdf").apply { writeText("2") }
        assertEquals("a.b.pdf", first.name)
        assertEquals("a.b (2).pdf", second.name)
        assertEquals("a.b (3).pdf", IncomingFile.uniqueFile(folder.root, "a.b.pdf").name)
    }

    @Test
    fun `each file gets its own folder and old ones are deleted`() {
        val inbox = File(folder.root, "inbox")
        val old = IncomingFile.newFolder(inbox).apply {
            File(this, "a.pdf").writeText("a")
            setLastModified(1_000)
        }
        val recent = IncomingFile.newFolder(inbox)
        val newest = IncomingFile.newFolder(inbox)
        assertNotEquals(recent, newest)
        assertFalse(old.exists())
        assertTrue(recent.isDirectory && newest.isDirectory)
    }

    @Test
    fun `the app's own files are private`() {
        val data = folder.newFolder("data")
        val secret = File(data, "shared_prefs/accounts.xml")
        assertTrue(IncomingFile.isPrivate("file", null, secret.path, listOf(data), "app.provider"))
        assertTrue(IncomingFile.isPrivate("file", null, "${folder.root}/other/../data/a", listOf(data), "app.provider"))
        assertTrue(IncomingFile.isPrivate("content", "app.provider", "/files/accounts.xml", listOf(data), "app.provider"))
        assertTrue(IncomingFile.isPrivate("content", "0@app.provider", "/files/accounts.xml", listOf(data), "app.provider"))
        listOf("Android/data/app/files/a.xml", "android/data/a", "./Android/data/a", "Docs/../Android/data/a", "/Android/data/a", "").forEach {
            assertTrue(it, IncomingFile.isPrivate("content", "app.provider", "/external_files/$it", listOf(data), "app.provider"))
        }
        assertTrue(IncomingFile.isPrivate("http", "example.com", "/a.pdf", listOf(data), "app.provider"))
    }

    @Test
    fun `other apps' files and what this app shares are not private`() {
        val data = folder.newFolder("data")
        assertFalse(IncomingFile.isPrivate("file", null, File(folder.root, "database/a.pdf").path, listOf(data), "app.provider"))
        assertFalse(IncomingFile.isPrivate("content", "com.whatsapp.provider.media", "/item/1", listOf(data), "app.provider"))
        assertFalse(IncomingFile.isPrivate("content", "app.provider", "/cache/editor-share/a.pdf", listOf(data), "app.provider"))
        assertFalse("a new document", IncomingFile.isPrivate("content", "app.provider", "/external_files/Androffice/a.xlsx", listOf(data), "app.provider"))
    }
}
