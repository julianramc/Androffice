package lib.localai

import lib.localai.model.AiModel
import lib.localai.model.InstalledModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class ModelChoiceTest {

    private val light = InstalledModel(AiModel.LIGHT, File("light.task"))
    private val standard = InstalledModel(AiModel.STANDARD, File("standard.task"))
    private val own = InstalledModel(File("models/own/Mío.task"), maxTokens = 2048, isChatMl = false)

    @Test
    fun `The model chosen is used, also if there is a better one`() {
        assertEquals(light, InstalledModel.active(listOf(light, standard, own), light.id))
        assertEquals(own, InstalledModel.active(listOf(light, standard, own), own.id))
    }

    @Test
    fun `Without a choice, the best one of the app`() {
        assertEquals(standard, InstalledModel.active(listOf(light, standard, own), null))
        assertEquals(own, InstalledModel.active(listOf(own), null))
        assertNull(InstalledModel.active(emptyList(), null))
    }

    @Test
    fun `The one of all apps before the app's own`() {
        val shared = InstalledModel(AiModel.GEMMA_E4B, File("ModelosIA/${AiModel.GEMMA_E4B.fileName}"))
        assertEquals(shared, InstalledModel.active(listOf(light, standard, shared), null))
        assertEquals(standard, InstalledModel.active(listOf(light, standard, shared), standard.id))
        assertEquals(true to true, shared.isGguf to shared.isShared)
        assertEquals(false to false, light.isGguf to light.isShared)
        assertEquals("shared/a.gguf", InstalledModel(File("ModelosIA/a.gguf"), maxTokens = 4096, isChatMl = true).id)
    }

    @Test
    fun `The same if the one chosen is gone`() {
        assertEquals(light, InstalledModel.active(listOf(light, own), standard.id))
    }

    @Test
    fun `Each has its own name for the settings`() {
        assertEquals(listOf("LIGHT", "STANDARD", "own/Mío.task"), listOf(light, standard, own).map { it.id })
        assertEquals("Mío", own.name)
        assertEquals(1280, light.maxTokens)
    }

    @Test
    fun `The user's files get names that any storage takes`() {
        assertEquals("Mi modelo_v2.task", InstalledModel.fileName("Mi modelo_v2.task"))
        assertEquals("a_b_c.task", InstalledModel.fileName("a/b:c.TASK"))
        assertEquals("model.task", InstalledModel.fileName(null))
        assertEquals("model.task", InstalledModel.fileName(".task"))
        assertEquals("Mi-modelo.gguf", InstalledModel.fileName("Mi modelo.GGUF"))
        assertEquals("gemma.task", InstalledModel.fileName("gemma"))
        assertEquals(80, InstalledModel.fileName("n".repeat(300) + ".task").length)
    }
}
