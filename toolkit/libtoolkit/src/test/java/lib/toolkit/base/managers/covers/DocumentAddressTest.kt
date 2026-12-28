package lib.toolkit.base.managers.covers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DocumentAddressTest {

    private val addresses = DocumentAddress(providerAuthority = "com.example.asc.provider", storage = "/storage/emulated/0")

    private val path = "/storage/emulated/0/Documents/My report.docx"

    @Test
    fun `a file has one path however it is written`() {
        assertEquals(path, addresses.path(path))
        assertEquals(path, addresses.path("file:///storage/emulated/0/Documents/My%20report.docx"))
        assertEquals(path, addresses.path("/sdcard/Documents/My report.docx"))
        assertEquals(path, addresses.path("content://com.example.asc.provider/external_files/Documents/My%20report.docx"))
    }

    @Test
    fun `a file picked with Android's picker or in a folder of it too`() {
        assertEquals(path, addresses.path("content://com.android.externalstorage.documents/document/primary%3ADocuments%2FMy%20report.docx"))
        assertEquals(
            path,
            addresses.path("content://com.android.externalstorage.documents/tree/primary%3ADocuments/document/primary%3ADocuments%2FMy%20report.docx")
        )
    }

    @Test
    fun `documents of clouds, other storages and other apps have no path here`() {
        assertNull(addresses.path("content://com.google.android.apps.docs.storage/document/acc%3D1%3Bdoc%3D22"))
        assertNull(addresses.path("content://com.android.externalstorage.documents/document/1A2B-3C4D%3Aa.docx"))
        assertNull(addresses.path("content://com.other.provider/external_files/a.docx"))
        assertNull(addresses.path("content://com.example.asc.provider/cache/a.docx"))
        assertNull(addresses.path(""))
    }

    @Test
    fun `copies made to open a document are told from documents`() {
        assertEquals(true, addresses.isCopy("content://com.example.asc.provider/cache/incoming/1/a.docx"))
        assertEquals(false, addresses.isCopy("content://com.example.asc.provider/external_files/a.docx"))
        assertEquals(false, addresses.isCopy(path))
    }

    @Test
    fun `a percent sign that isn't an escape stays`() {
        assertEquals("/storage/emulated/0/50% off.xlsx", addresses.path("/storage/emulated/0/50% off.xlsx"))
        assertEquals("/storage/emulated/0/50% off.xlsx", addresses.path("file:///storage/emulated/0/50% off.xlsx"))
        assertEquals("/storage/emulated/0/a+b.xlsx", addresses.path("file:///storage/emulated/0/a+b.xlsx"))
    }

    @Test
    fun `the key is the same for the same document and tells nothing about it`() {
        val key = addresses.key(path)
        assertEquals(key, addresses.key("content://com.example.asc.provider/external_files/Documents/My%20report.docx"))
        assertNotEquals(key, addresses.key("/storage/emulated/0/Documents/Other.docx"))
        assertEquals(true, key.matches(Regex("[0-9a-f]{40}")))
        assertNotEquals(
            addresses.key("content://com.google.android.apps.docs.storage/document/1"),
            addresses.key("content://com.google.android.apps.docs.storage/document/2")
        )
    }
}
