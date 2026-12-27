package lib.localai

import lib.localai.model.AiSettings
import lib.localai.model.Engine
import lib.localai.model.GpuCheck
import lib.localai.model.Running
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AiSettingsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var file: File

    @Before
    fun setUp() {
        file = File(folder.root, "deep/ai.properties")
    }

    private fun settings(device: String = "phone 1") = AiSettings(file, device)

    @Test
    fun `Nothing is chosen at first, and the GPU is off`() {
        assertFalse(settings().gpu)
        assertNull(settings().chosen)
        assertNull(settings().running)
        assertNull(settings().check("LIGHT"))
    }

    @Test
    fun `What one screen chooses, another one reads`() {
        val here = settings()
        val there = settings()
        here.gpu = true
        there.chosen = "own/Mi modelo.task"
        assertTrue(there.gpu)
        assertEquals("own/Mi modelo.task", here.chosen)
        here.chosen = null
        assertNull(there.chosen)
    }

    @Test
    fun `How the GPU did is kept for each model`() {
        settings().save("LIGHT", GpuCheck.Works(gpuMs = 900, cpuMs = 2100))
        settings().save("STANDARD", GpuCheck.Failed)
        settings().save("own/a.task", GpuCheck.Works(gpuMs = 900, cpuMs = null))
        assertEquals(GpuCheck.Works(900, 2100), settings().check("LIGHT"))
        assertEquals(GpuCheck.Failed, settings().check("STANDARD"))
        assertEquals(GpuCheck.Works(900, null), settings().check("own/a.task"))
    }

    @Test
    fun `It's tried again after an update of the device`() {
        settings().save("LIGHT", GpuCheck.Failed)
        assertNull(settings("phone 2").check("LIGHT"))
    }

    @Test
    fun `A deleted model leaves nothing`() {
        val settings = settings()
        settings.chosen = "LIGHT"
        settings.save("LIGHT", GpuCheck.Failed)
        settings.save("STANDARD", GpuCheck.Failed)
        settings.forget("LIGHT")
        assertNull(settings.chosen)
        assertNull(settings.check("LIGHT"))
        assertEquals(GpuCheck.Failed, settings.check("STANDARD"))
    }

    @Test
    fun `What was running stays there if the assistant dies`() {
        settings().running = Running("own/a b.task", Engine.GPU)
        assertEquals(Running("own/a b.task", Engine.GPU), settings().running)
        settings().running = null
        assertNull(settings().running)
    }

    @Test
    fun `A damaged file is like none`() {
        settings().gpu = true
        file.writeText("gpu=\\u00zz\nrunning=?\n")
        assertFalse(settings().gpu)
        assertNull(settings().running)
        settings().gpu = true
        assertTrue(settings().gpu)
    }
}
