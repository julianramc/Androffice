package lib.home.vault

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlin.random.Random

class VaultTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val directory by lazy { File(folder.root, "vault") }
    // Fewer rounds than the app's: tests don't have to wait
    private val vault by lazy { Vault(directory, rounds = 1000) }

    private fun source(bytes: ByteArray): File = folder.newFile().apply { writeBytes(bytes) }
    private fun Vault.read(key: Vault.Key, id: String): ByteArray = ByteArrayOutputStream().also { read(key, id, it) }.toByteArray()

    @Test
    fun `only its password opens it`() {
        assertFalse(vault.exists)
        val key = vault.create("Clave-2027".toCharArray())
        assertTrue(vault.exists)
        assertArrayEquals(key.bytes, Vault(directory).open("Clave-2027".toCharArray())!!.bytes)
        assertNull(vault.open("clave-2027".toCharArray()))
        assertNull(vault.open("".toCharArray()))
        assertThrows(IllegalStateException::class.java) { vault.create("other".toCharArray()) }
    }

    @Test
    fun `documents of any size come back as they were`() {
        val key = vault.create("p".toCharArray())
        // Empty, within a part, exactly some parts and past them
        for (size in listOf(0, 1, 5000, 65536, 65537, 131072, 300_000)) {
            val bytes = Random(size).nextBytes(size)
            val entry = vault.add(key, source(bytes), "Document $size.docx")
            assertArrayEquals("$size bytes", bytes, vault.read(key, entry.id))
            assertEquals(size.toLong(), vault.list(key).single { it.id == entry.id }.size)
        }
    }

    @Test
    fun `neither the name nor the content can be read in its files`() {
        val key = vault.create("p".toCharArray())
        vault.add(key, source("The secret of the contract".toByteArray()), "Contract with Ana.docx")
        for (file in directory.walk().filter { it.isFile }) {
            val text = file.readText(Charsets.ISO_8859_1)
            assertFalse("secret" in text || "Ana" in text || "Ana" in file.name)
        }
        assertEquals(listOf("Contract with Ana.docx"), vault.list(key).map { it.name })
    }

    @Test
    fun `the same document twice isn't the same file`() {
        val key = vault.create("p".toCharArray())
        val source = source(ByteArray(1000))
        val (a, b) = List(2) { vault.add(key, source, "a.docx").id }
        assertNotEquals(File(directory, "$a.data").readBytes().toList(), File(directory, "$b.data").readBytes().toList())
    }

    @Test
    fun `a damaged, cut or swapped file is told, not given`() {
        val key = vault.create("p".toCharArray())
        val first = vault.add(key, source(ByteArray(200_000) { it.toByte() }), "a.docx")
        val file = File(directory, "${first.id}.data")
        val whole = file.readBytes()
        file.writeBytes(whole.copyOf().also { it[100_000] = (it[100_000] + 1).toByte() })
        assertThrows(IOException::class.java) { vault.read(key, first.id) }
        // Without its last part, at the end of another one
        file.writeBytes(whole.copyOf(32 + 2 * (65536 + 16)))
        assertThrows(IOException::class.java) { vault.read(key, first.id) }
        file.writeBytes(ByteArray(0))
        assertThrows(IOException::class.java) { vault.read(key, first.id) }
        file.writeBytes(whole)
        assertEquals(200_000, vault.read(key, first.id).size)
    }

    @Test
    fun `another vault's key opens nothing`() {
        val key = vault.create("p".toCharArray())
        val entry = vault.add(key, source(byteArrayOf(1, 2)), "a.docx")
        val other = Vault(File(folder.root, "other"), rounds = 1000).create("p".toCharArray())
        assertThrows(IOException::class.java) { vault.read(other, entry.id) }
        assertTrue(vault.list(other).isEmpty())
    }

    @Test
    fun `what was edited takes its place, and a name can change`() {
        val key = vault.create("p".toCharArray())
        val entry = vault.add(key, source("one".toByteArray()), "a.docx")
        vault.replace(key, entry.id, source("two and more".toByteArray()))
        vault.rename(key, entry.id, "b.docx")
        assertEquals("two and more", String(vault.read(key, entry.id)))
        assertEquals(listOf("b.docx"), vault.list(key).map { it.name })
        vault.remove(entry.id)
        assertTrue(vault.list(key).isEmpty())
        assertEquals(1, directory.listFiles()!!.size)
    }

    @Test
    fun `with another password the documents stay`() {
        val key = vault.create("old".toCharArray())
        val entry = vault.add(key, source("text".toByteArray()), "a.docx")
        vault.changePassword(key, "new".toCharArray())
        assertNull(vault.open("old".toCharArray()))
        assertEquals("text", String(vault.read(vault.open("new".toCharArray())!!, entry.id)))
    }

    @Test
    fun `a document that couldn't be written whole isn't there`() {
        val key = vault.create("p".toCharArray())
        assertThrows(IOException::class.java) { vault.add(key, File(folder.root, "nothing.docx"), "a.docx") }
        assertTrue(vault.list(key).isEmpty())
        assertEquals(1, directory.listFiles()!!.size)
    }
}
