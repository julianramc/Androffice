package lib.toolkit.base.managers.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudDocumentsTest {

    private val docx = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    private val xlsx = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    @Test
    fun `the picker's provider tells the cloud`() {
        assertEquals(CloudDocuments.App.GOOGLE_DRIVE, CloudDocuments.app("com.google.android.apps.docs.storage"))
        assertEquals(CloudDocuments.App.ONEDRIVE, CloudDocuments.app("com.microsoft.skydrive.content.StorageAccessProvider"))
        assertEquals(CloudDocuments.App.DROPBOX, CloudDocuments.app("com.dropbox.product.android.dbapp.document_provider.documents"))
    }

    @Test
    fun `any other provider is another app`() {
        assertEquals(CloudDocuments.App.OTHER, CloudDocuments.app("com.android.externalstorage.documents"))
        assertEquals(CloudDocuments.App.OTHER, CloudDocuments.app(null))
    }

    @Test
    fun `a Google Doc is exported as Word before PDF`() {
        assertEquals(docx, CloudDocuments.exportType(listOf("application/pdf", "text/plain", docx)))
    }

    @Test
    fun `a Google Sheet is exported as Excel`() {
        assertEquals(xlsx, CloudDocuments.exportType(listOf("application/x-vnd.oasis.opendocument.spreadsheet", xlsx, "application/pdf")))
    }

    @Test
    fun `the offered type is kept as written, whatever its case and parameters`() {
        assertEquals("Text/Plain; charset=UTF-8", CloudDocuments.exportType(listOf("image/png", "Text/Plain; charset=UTF-8")))
    }

    @Test
    fun `nothing the editors open, nothing to export`() {
        assertNull(CloudDocuments.exportType(listOf("image/png", "application/zip")))
        assertNull(CloudDocuments.exportType(null))
    }

    @Test
    fun `the last opened document comes first`() {
        val recents = RecentCloudFiles().opened("content://a/1", "Uno.docx", 1).opened("content://a/2", "Dos.xlsx", 2)
        assertEquals(listOf("Dos.xlsx", "Uno.docx"), recents.entries.map { it.name })
    }

    @Test
    fun `opening a document again moves it up without repeating it`() {
        val recents = RecentCloudFiles()
            .opened("content://a/1", "Uno.docx", 1)
            .opened("content://a/2", "Dos.xlsx", 2)
            .opened("content://a/1", "Uno renombrado.docx", 3)
        assertEquals(listOf("content://a/1", "content://a/2"), recents.entries.map { it.uri })
        assertEquals("Uno renombrado.docx", recents.entries.first().name)
    }

    @Test
    fun `only the newest are kept`() {
        val recents = (1..5).fold(RecentCloudFiles(max = 3)) { list, n -> list.opened("content://a/$n", "$n.pdf", n.toLong()) }
        assertEquals(listOf("5.pdf", "4.pdf", "3.pdf"), recents.entries.map { it.name })
    }

    @Test
    fun `a document can be taken off the list`() {
        val recents = RecentCloudFiles().opened("content://a/1", "Uno.docx", 1).opened("content://a/2", "Dos.xlsx", 2)
        assertEquals(listOf("Uno.docx"), recents.removed("content://a/2").entries.map { it.name })
    }

    @Test
    fun `the list survives being written and read back`() {
        val recents = RecentCloudFiles()
            .opened("content://com.google.android.apps.docs.storage/document/acc%3D1%3Bdoc%3D2", "Acta\tde\nreunión.docx", 10)
            .opened("content://a/2", "Dos.xlsx", 20)
        val read = RecentCloudFiles.decode(recents.encode())
        assertEquals(listOf("content://a/2", "content://com.google.android.apps.docs.storage/document/acc%3D1%3Bdoc%3D2"), read.entries.map { it.uri })
        assertEquals("Acta de reunión.docx", read.entries.last().name)
        assertEquals(10L, read.entries.last().time)
    }

    @Test
    fun `damaged lines are skipped`() {
        val read = RecentCloudFiles.decode("garbage\nx\tcontent://a/1\tUno.docx\n5\tcontent://a/2\tDos.docx\n7\t\tsin direccion")
        assertEquals(listOf("Dos.docx"), read.entries.map { it.name })
        assertTrue(RecentCloudFiles.decode(null).entries.isEmpty())
    }

    @Test
    fun `an address that would break the list is not kept`() {
        val recents = RecentCloudFiles().opened("content://a/1\nx", "Uno.docx", 1)
        assertTrue(recents.entries.isEmpty())
    }

    @Test
    fun `a renamed document stays in its place with its time`() {
        val files = RecentCloudFiles().opened("content://a/1", "Old.docx", 10).opened("content://a/2", "Other.docx", 20)
        val renamed = files.renamed("content://a/1", "content://a/3", "New.docx")
        assertEquals(listOf("Other.docx", "New.docx"), renamed.entries.map { it.name })
        assertEquals(RecentCloudFiles.Entry("content://a/3", "New.docx", 10), renamed.entries.last())
        // One that isn't listed doesn't get in
        assertEquals(files.entries, files.renamed("content://a/9", "content://a/3", "New.docx").entries)
    }
}
