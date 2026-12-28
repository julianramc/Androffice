package lib.editors.gbase.draft

import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VersionStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private var now = 1_800_000_000_000L
    private val root by lazy { File(folder.root, "versions") }
    private val versions by lazy { VersionStore(root, maxBytes = 1000) { now } }
    private var files = 0

    private fun file(text: String) = File(folder.root, "file${files++}").apply { writeText(text) }

    private fun save(before: String, after: String, minutesLater: Long = 60): Boolean {
        now += TimeUnit.MINUTES.toMillis(minutesLater)
        return versions.keep(file(before), file(after), "docx")
    }

    private fun of(text: String) = versions.of(file(text)).map { it.file.readText() }

    @Test
    fun `a save keeps what it replaced`() {
        assertTrue(save("one", "two"))
        val version = versions.of(file("two")).single()
        assertEquals("one", version.file.readText())
        assertEquals("docx", version.file.extension)
        assertEquals(now, version.replacedAt)
        assertEquals(3, version.size)
    }

    @Test
    fun `the versions of a document go on through its saves, the newest first`() {
        save("one", "two")
        save("two", "three")
        assertEquals(listOf("two", "one"), of("three"))
        // Only what the document is now finds them
        assertEquals(emptyList<String>(), of("two"))
        assertEquals(1, root.listFiles()!!.size)
    }

    @Test
    fun `saves soon after each other keep the first`() {
        save("one", "two")
        assertFalse(save("two", "three", minutesLater = 3))
        assertEquals(listOf("one"), of("three"))
        assertTrue(save("three", "four", minutesLater = 8))
        assertEquals(listOf("three", "one"), of("four"))
    }

    @Test
    fun `what an old version replaces is kept however soon`() {
        save("one", "two")
        save("two", "three", minutesLater = 1)
        now += 1000
        assertTrue(versions.keep(file("three"), file("one"), "docx", always = true))
        assertEquals(listOf("three", "one"), of("one"))
    }

    @Test
    fun `an old version saved again keeps the one it replaced`() {
        save("one", "two")
        save("two", "one")
        assertEquals(listOf("two", "one"), of("one"))
    }

    @Test
    fun `nothing is kept of a save that changed nothing or of an empty file`() {
        assertFalse(save("one", "one"))
        assertFalse(save("", "one"))
        assertEquals(emptyList<String>(), of("one"))
    }

    @Test
    fun `each document has its own`() {
        save("one", "two")
        save("uno", "dos")
        assertEquals(listOf("one"), of("two"))
        assertEquals(listOf("uno"), of("dos"))
    }

    @Test
    fun `only the last ones stay, and for a time`() {
        for (number in 0..VersionStore.MOST + 3) save("$number", "${number + 1}")
        assertEquals(VersionStore.MOST, of("${VersionStore.MOST + 4}").size)
        now += TimeUnit.DAYS.toMillis(VersionStore.DAYS)
        save("other", "changed")
        assertEquals(listOf("other"), of("changed"))
        assertEquals(0, of("${VersionStore.MOST + 4}").size)
        assertEquals(1, root.listFiles()!!.size)
    }

    @Test
    fun `they don't fill the device`() {
        save("a".repeat(400), "b".repeat(400))
        save("b".repeat(400), "c".repeat(400))
        save("c".repeat(400), "d")
        assertEquals(listOf("c".repeat(400), "b".repeat(400)), of("d"))
        // One that is too large isn't kept, and the ones before stay its document's
        assertFalse(save("d", "e".repeat(900), minutesLater = 1))
        assertFalse(save("e".repeat(900), "f"))
        assertEquals(2, of("f").size)
    }

    @Test
    fun `forgets those of a document`() {
        save("one", "two")
        save("uno", "dos")
        versions.forget(file("two"))
        assertEquals(emptyList<String>(), of("two"))
        assertEquals(listOf("uno"), of("dos"))
    }
}
