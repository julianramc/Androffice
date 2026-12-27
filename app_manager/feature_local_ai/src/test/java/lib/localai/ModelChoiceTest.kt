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
    fun `The same if the one chosen is gone`() {
        assertEquals(light, InstalledModel.active(listOf(light, own), standard.id))
    }

    @Test
    fun `Each has its own name for the settings`() {
        assertEquals(listOf("LIGHT", "STANDARD", "own/Mío.task"), listOf(light, standard, own).map { it.id })
        assertEquals("Mío", own.name)
        assertEquals(1280, light.maxTokens)
    }
}
