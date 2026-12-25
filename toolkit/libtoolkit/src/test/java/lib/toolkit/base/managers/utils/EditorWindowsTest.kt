package lib.toolkit.base.managers.utils

import lib.toolkit.base.managers.utils.EditorWindowLocks.Choice
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class EditorWindowsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var locks: EditorWindowLocks
    private val first = Any()
    private val second = Any()

    @Before
    fun setUp() {
        locks = EditorWindowLocks(File(folder.root, "windows"))
    }

    @After
    fun tearDown() {
        locks.release(EditorWindow.FIRST, first)
        locks.release(EditorWindow.FIRST, second)
        locks.release(EditorWindow.SECOND, second)
    }

    @Test
    fun `the first window, then the second, then none`() {
        assertEquals(Choice.Free(EditorWindow.FIRST), locks.choose("a"))
        assertTrue(locks.hold(EditorWindow.FIRST, first, "a"))
        assertEquals(Choice.Free(EditorWindow.SECOND), locks.choose("b"))
        assertTrue(locks.hold(EditorWindow.SECOND, second, "b"))
        assertEquals(Choice.None, locks.choose("c"))
        locks.release(EditorWindow.FIRST, first)
        assertEquals(Choice.Free(EditorWindow.FIRST), locks.choose("c"))
    }

    @Test
    fun `a document isn't opened twice, so that no window writes over the other's changes`() {
        locks.hold(EditorWindow.FIRST, first, "a")
        assertEquals(Choice.AlreadyOpen, locks.choose("a"))
        locks.release(EditorWindow.FIRST, first)
        assertEquals(Choice.Free(EditorWindow.FIRST), locks.choose("a"))
        // Without a file to compare
        locks.hold(EditorWindow.FIRST, first, "")
        assertEquals(Choice.Free(EditorWindow.SECOND), locks.choose(""))
    }

    @Test
    fun `a file is the same one by any of its addresses`() {
        val file = "/storage/emulated/0/Androffice/Carta de mamá.docx"
        listOf(
            "file:///storage/emulated/0/Androffice/Carta%20de%20mam%C3%A1.docx",
            "file:///sdcard/Androffice/Carta%20de%20mam%C3%A1.docx",
            "content://com.android.externalstorage.documents/document/primary%3AAndroffice%2FCarta%20de%20mam%C3%A1.docx",
            "content://com.android.externalstorage.documents/tree/primary%3AAndroffice/document/primary%3AAndroffice%2FCarta%20de%20mam%C3%A1.docx",
            "content://com.android.providers.downloads.documents/document/raw%3A%2Fstorage%2Femulated%2F0%2FAndroffice%2FCarta%20de%20mam%C3%A1.docx"
        ).forEach { assertEquals(file, EditorWindowLocks.address(it)) }
        assertEquals("/storage/1A2B-3C4D/a+b.xlsx", EditorWindowLocks.address("content://com.android.externalstorage.documents/document/1A2B-3C4D%3Aa+b.xlsx"))
        // Others only have their own
        listOf("content://com.google.android.apps.docs.storage/document/acc%3D1%3Bdoc%3D2", "content://com.android.providers.downloads.documents/document/msf%3A12", "", "%")
            .forEach { assertEquals(it, EditorWindowLocks.address(it)) }

        locks.hold(EditorWindow.FIRST, first, "file:///sdcard/a.docx")
        assertEquals(Choice.AlreadyOpen, locks.choose("content://com.android.externalstorage.documents/document/primary%3Aa.docx"))
    }

    @Test
    fun `a window goes from one activity to the next`() {
        locks.hold(EditorWindow.FIRST, first, "a")
        locks.hold(EditorWindow.FIRST, second, "a")
        locks.release(EditorWindow.FIRST, first)
        assertTrue(locks.isOpen(EditorWindow.FIRST))
        locks.release(EditorWindow.FIRST, second)
        assertFalse(locks.isOpen(EditorWindow.FIRST))
        assertNull(locks.documentIn(EditorWindow.FIRST))
        // Not held: nothing happens
        locks.release(EditorWindow.FIRST, second)
    }

    @Test
    fun `asking doesn't let go of a window of this process`() {
        locks.hold(EditorWindow.FIRST, first, "a")
        val others = EditorWindowLocks(File(folder.root, "windows"))
        assertTrue(others.isOpen(EditorWindow.FIRST))
        assertEquals("a", others.documentIn(EditorWindow.FIRST))
        assertTrue(others.isOpen(EditorWindow.FIRST))
        // Another process sees the lock
        val file = File(folder.root, "windows/first.lock")
        val process = ProcessBuilder(
            System.getProperty("java.home") + "/bin/java", "-cp", System.getProperty("java.class.path"), LockProbe::class.java.name, file.path
        ).start()
        assertEquals("locked", process.inputStream.bufferedReader().readText().trim())
    }

    @Test
    fun `each editor has its other window`() {
        assertEquals(EditorsContract.EDITOR_CELLS, EditorWindow.FIRST.className(EditorsContract.EDITOR_CELLS))
        assertEquals(EditorsContract.EDITOR_CELLS_SECOND, EditorWindow.SECOND.className(EditorsContract.EDITOR_CELLS))
        assertEquals(EditorsContract.PDF_SECOND, EditorWindow.SECOND.className(EditorsContract.PDF))
        assertEquals("another.Activity", EditorWindow.SECOND.className("another.Activity"))
    }
}

/** Another process that tries a lock. */
object LockProbe {
    @JvmStatic
    fun main(args: Array<String>) {
        val lock = java.io.RandomAccessFile(args[0], "rw").channel.tryLock()
        println(if (lock == null) "locked" else "free")
    }
}
