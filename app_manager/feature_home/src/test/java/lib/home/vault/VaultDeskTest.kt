package lib.home.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File

class VaultDeskTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val vault by lazy { Vault(File(folder.root, "vault"), rounds = 1000) }
    private val key by lazy { vault.create("p".toCharArray()) }
    private val place by lazy { File(folder.root, "cache/vault-open") }
    private val desk by lazy { VaultDesk(vault, place) }

    private fun add(text: String) = vault.add(key, folder.newFile().apply { writeText(text) }, "Plan.docx")
    private fun textOf(entry: Vault.Entry) = ByteArrayOutputStream().also { vault.read(key, entry.id, it) }.toString("UTF-8")

    @Test
    fun `an edited document goes back sealed and nothing stays out`() {
        val entry = add("before")
        val file = desk.take(key, entry)
        assertEquals("Plan.docx", file.name)
        assertEquals("before", file.readText())
        file.writeText("after")
        // What the editor made meanwhile
        File(place, "editor-output").apply { mkdirs() }.resolve("copy.docx").writeText("after")
        assertTrue(desk.giveBack(key))
        assertEquals("after", textOf(entry))
        assertEquals(0, place.listFiles()!!.size)
    }

    @Test
    fun `one that was only read stays as it was`() {
        val entry = add("before")
        val date = vault.list(key).single().date
        desk.take(key, entry)
        assertFalse(desk.giveBack(key))
        assertEquals(date, vault.list(key).single().date)
    }

    @Test
    fun `what was left open when the app ended comes back the next time`() {
        val entry = add("before")
        desk.take(key, entry).writeText("written before the battery ran out")
        val later = VaultDesk(Vault(File(folder.root, "vault")), place)
        assertTrue(later.giveBack(vault.open("p".toCharArray())!!))
        assertEquals("written before the battery ran out", textOf(entry))
    }

    @Test
    fun `an empty file isn't taken for the document`() {
        val entry = add("before")
        desk.take(key, entry).writeText("")
        assertFalse(desk.giveBack(key))
        assertEquals("before", textOf(entry))
    }

    @Test
    fun `what was shared can be read for a while`() {
        val file = desk.share(key, add("text"))
        desk.clearShared()
        desk.giveBack(key)
        assertEquals("text", file.readText())
        file.parentFile!!.setLastModified(System.currentTimeMillis() - 3_600_000)
        desk.clearShared()
        assertFalse(file.exists())
    }
}
