package lib.localai

import lib.localai.model.AiModel
import lib.localai.model.SharedModels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AiModelTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `models are downloaded over https at a fixed version`() {
        AiModel.entries.forEach {
            assertTrue(it.url, Regex("https://huggingface\\.co/(litert-community|ggml-org)/[^/]+/resolve/[0-9a-f]{40}/[^/]+\\.(task|gguf)").matches(it.url))
            assertEquals(64, it.sha256.length)
        }
    }

    @Test
    fun `those that apps share have names that all of them take`() {
        val shared = AiModel.entries.filter { it.isShared }
        assertEquals(listOf(AiModel.GEMMA_E2B, AiModel.GEMMA_E4B), shared)
        shared.forEach { assertTrue(it.fileName, SharedModels.isName(it.fileName)) }
    }

    @Test
    fun `only the file with the expected content is accepted`() {
        val file = folder.newFile().apply { writeText("abc") }
        val sha256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        assertTrue(AiModel.isIntact(file, 3, sha256))
        assertFalse(AiModel.isIntact(file, 4, sha256))
        assertFalse(AiModel.isIntact(file, 3, "0".repeat(64)))
        assertFalse(AiModel.isIntact(File(folder.root, "missing"), 3, sha256))
    }

    @Test
    fun `an intact download is kept, a damaged one deleted`() {
        val sha256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        val part = File(folder.root, "model.part").apply { writeText("abc") }
        val target = File(folder.root, "model")
        assertTrue(AiModel.accept(part, target, 3, sha256))
        assertEquals("abc", target.readText())
        assertFalse(part.exists())

        target.delete()
        part.writeText("abd")
        assertFalse(AiModel.accept(part, target, 3, sha256))
        assertFalse(part.exists() || target.exists())
    }
}
