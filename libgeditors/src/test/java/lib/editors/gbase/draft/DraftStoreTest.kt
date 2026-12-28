package lib.editors.gbase.draft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

class DraftStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private var now = 1_000_000_000_000L
    private val root by lazy { File(folder.root, "drafts") }
    private val drafts by lazy { DraftStore(root) { now } }

    private fun original(text: String, name: String = "original.pdf") = File(folder.root, name).apply { writeText(text) }

    @Test
    fun `a file has the draft that was kept for it, whatever it is called`() {
        val key = DraftStore.key(original("the file"))!!
        assertTrue(drafts.keep(key) { it.writeText("edited"); true })
        val draft = drafts.find(DraftStore.key(original("the file", "sent again.pdf"))!!)!!
        assertEquals("edited", draft.file.readText())
        assertEquals(now, draft.keptAt)
    }

    @Test
    fun `another file has none`() {
        drafts.keep(DraftStore.key(original("the file"))!!) { it.writeText("edited"); true }
        assertNotEquals(DraftStore.key(original("the file")), DraftStore.key(original("the file, changed")))
        assertNull(drafts.find(DraftStore.key(original("the file, changed"))!!))
    }

    @Test
    fun `a new draft takes the place of the one before`() {
        val key = DraftStore.key(original("the file"))!!
        drafts.keep(key) { it.writeText("first"); true }
        now += 5000
        drafts.keep(key) { it.writeText("second"); true }
        assertEquals("second", drafts.find(key)!!.file.readText())
        assertEquals(now, drafts.find(key)!!.keptAt)
    }

    @Test
    fun `one that couldn't be written leaves the one before`() {
        val key = DraftStore.key(original("the file"))!!
        drafts.keep(key) { it.writeText("first"); true }
        assertFalse(drafts.keep(key) { it.writeText("half of"); false })
        assertFalse(drafts.keep(key) { throw IllegalStateException("no room") })
        assertFalse(drafts.keep(key) { true })
        assertEquals("first", drafts.find(key)!!.file.readText())
    }

    @Test
    fun `a draft that was used is gone`() {
        val key = DraftStore.key(original("the file"))!!
        drafts.keep(key) { it.writeText("edited"); true }
        drafts.remove(key)
        assertNull(drafts.find(key))
        assertTrue(root.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `old drafts and too many of them are cleared`() {
        val keys = (1..DraftStore.MOST + 3).map { DraftStore.key(original("file $it"))!! }
        for (key in keys) {
            now += 1000
            drafts.keep(key) { it.writeText(key); true }
        }
        assertNull(drafts.find(keys.first()))
        assertEquals(DraftStore.MOST, keys.count { drafts.find(it) != null })
        now += TimeUnit.DAYS.toMillis(DraftStore.DAYS + 1L)
        drafts.keep(keys.first()) { it.writeText("new"); true }
        assertEquals(1, keys.count { drafts.find(it) != null })
    }

    @Test
    fun `keys don't lead out of the folder`() {
        assertFalse(drafts.keep("../elsewhere") { it.writeText("x"); true })
        assertNull(drafts.find("../original.pdf"))
        assertNull(DraftStore.key(File(folder.root, "not there")))
    }
}
