package lib.localai

import lib.localai.text.HandedText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class HandedTextTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { folder.newFile("assistant.txt").apply { writeText("Texto privado") } }

    @Test
    fun `The text is gone once the assistant closes`() {
        val text = HandedText(file)
        assertEquals("Texto privado", text.read())
        // Still there while it's open: Android may end the assistant and bring it back
        assertTrue(file.exists())
        text.close()
        assertFalse(file.exists())
    }

    @Test
    fun `What to insert stays for the editor, which deletes it`() {
        val text = HandedText(file)
        assertTrue(text.giveBack("Texto corregido"))
        text.close()
        assertEquals("Texto corregido", file.readText())
    }

    @Test
    fun `If it can't be written, nothing stays`() {
        val text = HandedText(File(folder.root, "no such folder/assistant.txt"))
        assertNull(text.read())
        assertFalse(text.giveBack("a"))
        text.close()
    }
}
