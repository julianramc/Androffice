package lib.toolkit.base.managers.covers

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

class CoverStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val directory by lazy { File(folder.root, "covers") }
    private val store by lazy { CoverStore(directory, most = 3) }

    private val a = "a".repeat(40)

    private fun keep(key: String, page: Int = 0, pages: Int = 0, content: String = "picture") =
        store.keep(key, page, pages) { it.write(content.toByteArray()) }

    @Test
    fun `what is kept is found with the page that was read`() {
        assertNull(store.find(a))
        assertTrue(keep(a, page = 18, pages = 64))
        val cover = store.find(a)!!
        assertEquals("picture", cover.file.readText())
        assertEquals(18, cover.page)
        assertEquals(64, cover.pages)
        assertTrue(cover.hasPlace)
        assertEquals(18 / 64f, cover.progress, 0.0001f)
    }

    @Test
    fun `a document has one cover, the last`() {
        keep(a, 1, 10, "old")
        keep(a, 5, 10, "new")
        assertEquals("new", store.find(a)!!.file.readText())
        assertEquals(5, store.find(a)!!.page)
        assertEquals(1, directory.listFiles()!!.size)
    }

    @Test
    fun `a page at a time has no progress to tell`() {
        keep(a, 1, 1)
        assertFalse(store.find(a)!!.hasPlace)
        keep(a, 0, 0)
        assertFalse(store.find(a)!!.hasPlace)
        assertEquals(0f, store.find(a)!!.progress, 0f)
    }

    @Test
    fun `in a view without pages it tells how far down it was left`() {
        keep(a, Cover.shareOf(0.354f), 0)
        val cover = store.find(a)!!
        assertTrue(cover.hasPlace)
        assertEquals(354, cover.page)
        assertEquals(0.354f, cover.progress, 0.0001f)
        assertEquals(1000, Cover.shareOf(1.2f))
    }

    @Test
    fun `a page after the last is the last`() {
        keep(a, 70, 64)
        assertEquals(64, store.find(a)!!.page)
        assertEquals(1f, store.find(a)!!.progress, 0f)
    }

    @Test
    fun `what can't be drawn leaves the cover there was`() {
        keep(a, 2, 5)
        assertFalse(store.keep(a, 3, 5) { throw IOException() })
        assertEquals(2, store.find(a)!!.page)
        assertEquals(1, directory.listFiles()!!.size)
    }

    @Test
    fun `the oldest ones go when there are too many`() {
        listOf("1", "2", "3", "4").forEachIndexed { at, name ->
            keep(name.repeat(40))
            store.find(name.repeat(40))!!.file.setLastModified(1_000_000L + at * 10_000)
        }
        keep("5".repeat(40))
        assertNull(store.find("1".repeat(40)))
        assertNull(store.find("2".repeat(40)))
        assertNotNull(store.find("3".repeat(40)))
        assertNotNull(store.find("5".repeat(40)))
    }

    @Test
    fun `it is taken away, and other files there are nothing`() {
        keep(a)
        File(directory, "notes.txt").writeText("x")
        File(directory, "$a-x-y.webp").writeText("x")
        store.remove(a)
        assertNull(store.find(a))
        store.clear()
        assertEquals(0, directory.listFiles()!!.size)
    }

    @Test
    fun `a renamed document keeps its cover and page`() {
        val b = "b".repeat(40)
        keep(a, 5, 10, "its own")
        keep(b, 1, 2, "of one that was there before")
        store.move(a, b)
        assertNull(store.find(a))
        assertEquals("its own", store.find(b)!!.file.readText())
        assertEquals(5, store.find(b)!!.page)
        assertEquals(1, directory.listFiles()!!.size)
        // Nothing to move changes nothing
        store.move(a, b)
        store.move(b, b)
        assertEquals("its own", store.find(b)!!.file.readText())
    }
}
