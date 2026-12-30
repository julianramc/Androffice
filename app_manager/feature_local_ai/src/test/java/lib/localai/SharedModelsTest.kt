package lib.localai

import lib.localai.model.SharedModels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SharedModelsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val shared by lazy { folder.newFolder(SharedModels.FOLDER) }
    private val own by lazy { folder.newFolder("own") }

    private fun file(parent: File, name: String, text: String) = File(parent, name).apply { writeText(text) }

    @Test
    fun `What is being copied, or isn't a model, is none`() {
        file(shared, "a.gguf", "GGUF...")
        file(shared, ".b.gguf.co.electria.app.parte", "GGUF...")
        file(shared, "c.gguf", "<html>")
        file(shared, "d.task", "GGUF...")
        file(shared, "with space.gguf", "GGUF...")
        assertEquals(listOf("a.gguf"), SharedModels.list(shared).map { it.name })
        assertEquals(emptyList<File>(), SharedModels.list(null))
        assertFalse(SharedModels.isName("../a.gguf"))
    }

    @Test
    fun `Names are the ones that every app takes`() {
        assertEquals("Mi-modelo--1.gguf", SharedModels.fileName("Mi modelo (1.GGUF"))
        assertEquals("model.gguf", SharedModels.fileName(null))
        assertEquals("model.gguf", SharedModels.fileName(".gguf"))
        listOf("Ñandú de prueba.gguf", "n".repeat(300), "..a.gguf").forEach { assertTrue(it, SharedModels.isName(SharedModels.fileName(it))) }
    }

    @Test
    fun `A file is found from where any process sees it`() {
        assertEquals("Download/a b.gguf", SharedModels.pathInStorage("/storage/emulated/0/Download/a b.gguf"))
        assertEquals("Download/a.gguf", SharedModels.pathInStorage("/mnt/user/0/emulated/0/Download/a.gguf"))
        assertEquals("a.gguf", SharedModels.pathInStorage("/data/media/0/a.gguf"))
        assertNull(SharedModels.pathInStorage("/storage/1A2B-3C4D/a.gguf"))
        assertNull(SharedModels.pathInStorage("/storage/emulated/0/Android/data/other.app/files/a.gguf"))
        assertNull(SharedModels.pathInStorage("pipe:[123]"))
    }

    @Test
    fun `Only a whole model takes its place, and none takes another's`() {
        val target = File(shared, "a.gguf")
        val sum = SharedModels.sum("GGUF1".byteInputStream())
        assertNull(SharedModels.store("GGUF2".byteInputStream(), target, "app", sum))
        assertNull(SharedModels.store("<html>".byteInputStream(), target, "app"))
        assertEquals(0, shared.list()!!.size)
        assertEquals(sum, SharedModels.store("GGUF1".byteInputStream(), target, "app", sum))
        assertNull(SharedModels.store("GGUF2".byteInputStream(), target, "app"))
        assertEquals("GGUF1", target.readText())
        assertEquals(listOf("a.gguf"), shared.list()!!.toList())
    }

    @Test
    fun `A model that is moved is there once`() {
        val target = File(shared, "a.gguf")
        assertTrue(SharedModels.move(file(own, "a.gguf", "GGUF1"), target, "app"))
        assertEquals("GGUF1", target.readText())
        // Another app had put it there
        assertTrue(SharedModels.move(file(own, "a.gguf", "GGUF1"), target, "app"))
        assertEquals(0, own.list()!!.size)
        assertNotNull(target.readText())
    }

    @Test
    fun `One that would take another's place stays where it is`() {
        val target = file(shared, "a.gguf", "GGUF2")
        val mine = file(own, "a.gguf", "GGUF1")
        assertFalse(SharedModels.move(mine, target, "app"))
        assertEquals("GGUF1" to "GGUF2", mine.readText() to target.readText())
    }
}
