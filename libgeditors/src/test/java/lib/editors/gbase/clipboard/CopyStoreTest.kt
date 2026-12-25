package lib.editors.gbase.clipboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CopyStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val images by lazy { folder.newFolder("images").also { File(it, "photo.png").writeText("a photo") } }

    @Test
    fun `the other window gets all of it`() {
        val id = CopyStore(File(folder.root, "copies")).put("docData;abc", "document 1", images, listOf("photo.png", "missing.png"))!!
        val copy = CopyStore(File(folder.root, "copies")).get(id)!!
        assertEquals("docData;abc", copy.internal)
        assertEquals("document 1", copy.source)
        assertEquals(setOf("photo.png"), copy.pictures.keys)
        assertEquals("a photo", copy.pictures.getValue("photo.png").readText())
    }

    @Test
    fun `only the last copy is kept`() {
        val root = File(folder.root, "copies")
        val store = CopyStore(root)
        val first = store.put("one", "d", images, emptyList())!!
        val second = store.put("two", "d", images, emptyList())!!
        assertNotEquals(first, second)
        assertNull(store.get(first))
        assertEquals("two", store.get(second)?.internal)
        assertEquals(1, root.listFiles()!!.size)
    }

    @Test
    fun `names of others lead nowhere`() {
        val store = CopyStore(File(folder.root, "copies"))
        store.put("one", "d", images, listOf("../images/photo.png", "a/b.png", ""))!!.let { assertTrue(store.get(it)!!.pictures.isEmpty()) }
        File(folder.root, "internal").writeText("secret")
        assertNull(store.get(".."))
        assertNull(store.get("../images"))
        assertNull(store.get(""))
    }

    @Test
    fun `pictures get names of their own in the other document`() {
        val store = CopyStore(File(folder.root, "copies"))
        val copy = store.get(store.put("one", "document 1", images, listOf("photo.png"))!!)!!
        val target = folder.newFolder("other")
        File(target, "photo.png").writeText("another photo")
        assertEquals(emptyMap<String, String>(), copy.bringPictures("document 1", target))
        val names = copy.bringPictures("document 2", target)
        assertEquals(setOf("photo.png"), names.keys)
        val name = names.getValue("photo.png")
        assertNotEquals("photo.png", name)
        assertTrue(name.endsWith(".png"))
        assertEquals("a photo", File(target, name).readText())
        assertEquals("another photo", File(target, "photo.png").readText())
    }

    @Test
    fun `a full disk leaves nothing behind`() {
        val file = folder.newFile("not-a-folder")
        assertNull(CopyStore(File(file, "copies")).put("one", "d", images, emptyList()))
    }
}
