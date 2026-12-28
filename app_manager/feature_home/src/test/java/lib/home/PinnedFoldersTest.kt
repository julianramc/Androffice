package lib.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinnedFoldersTest {

    private val drive = "content://com.google.android.apps.docs.storage/tree/a%3D1"
    private val phone = "content://com.android.externalstorage.documents/tree/primary%3ADocuments"

    @Test
    fun `folders stay in the order they were pinned`() {
        val folders = PinnedFolders().pinned(drive, "Projects").pinned(phone, "Documents")
        assertEquals(listOf("Projects", "Documents"), folders.list.map { it.name })
        assertTrue(folders.isPinned(drive))
    }

    @Test
    fun `pinned again it stays where it is, with its name of now`() {
        val folders = PinnedFolders().pinned(drive, "Projects").pinned(phone, "Documents").pinned(drive, "Projects 2027")
        assertEquals(listOf("Projects 2027", "Documents"), folders.list.map { it.name })
    }

    @Test
    fun `an unpinned folder is gone`() {
        val folders = PinnedFolders().pinned(drive, "Projects").unpinned(drive)
        assertFalse(folders.isPinned(drive))
        assertTrue(folders.list.isEmpty())
    }

    @Test
    fun `a renamed folder stays in its place with its new address`() {
        val folders = PinnedFolders().pinned(drive, "Projects").pinned(phone, "Documents").renamed(drive, "$drive-2", "Work")
        assertEquals(listOf("Work", "Documents"), folders.list.map { it.name })
        assertEquals("$drive-2", folders.list.first().uri)
        assertEquals(1, PinnedFolders().pinned(phone, "Documents").renamed(drive, "x", "y").list.size)
    }

    @Test
    fun `they come back as they were kept`() {
        val folders = PinnedFolders().pinned(drive, "Año\t2027\n").pinned(phone, "Documents")
        val again = PinnedFolders.decode(folders.encode())
        assertEquals(listOf("Año 2027", "Documents"), again.list.map { it.name })
        assertEquals(listOf(drive, phone), again.list.map { it.uri })
        assertTrue(PinnedFolders.decode(null).list.isEmpty())
        assertTrue(PinnedFolders.decode("nothing of this").list.isEmpty())
    }

    @Test
    fun `a full list takes no more`() {
        var folders = PinnedFolders()
        repeat(30) { folders = folders.pinned("content://x/tree/$it", "$it") }
        assertEquals(PinnedFolders.MAX, folders.list.size)
        assertEquals("0", folders.list.first().name)
        assertTrue(folders.isFull)
    }
}
