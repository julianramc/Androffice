package lib.localai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import lib.localai.model.Engine
import lib.localai.model.FallbackGenerator
import lib.localai.model.GpuCheck
import lib.localai.model.GpuTrial
import lib.localai.model.ProcessDied
import lib.localai.model.withProcessor
import lib.localai.text.TextGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GpuTest {

    private var now = 0L
    private val log = ArrayList<String>()

    private inner class Model(val engine: Engine, val ms: Long, val answer: suspend (String) -> String) : TextGenerator, AutoCloseable {
        override val maxTokens = 1280
        override fun countTokens(text: String) = text.length / 4
        override suspend fun generate(system: String, prompt: String, onText: (String) -> Unit): String {
            log += "$engine"
            now += ms
            return answer(prompt).also(onText)
        }
        override fun close() { log += "close $engine" }
    }

    private fun right(engine: Engine) = Model(engine, if (engine == Engine.GPU) 900 else 2100) { "Lima." }

    // The trial

    @Test
    fun `Tries the GPU, and measures it against the processor`() = runTest {
        val check = GpuTrial(::right) { now }.run()
        assertEquals(GpuCheck.Works(gpuMs = 900, cpuMs = 2100), check)
        // Never both in memory
        assertTrue(log.indexOf("close GPU") < log.indexOf("CPU"))
        assertEquals("close CPU", log.last())
    }

    @Test
    fun `A GPU that can't take the model has failed`() = runTest {
        assertEquals(GpuCheck.Failed, GpuTrial({ if (it == Engine.GPU) error("no OpenCL") else right(it) }) { now }.run())
        assertTrue(log.isEmpty())
    }

    @Test
    fun `So has one that writes nonsense, or breaks while it writes`() = runTest {
        assertEquals(GpuCheck.Failed, GpuTrial({ Model(it, 1) { "ÃÃÃ!!!" } }) { now }.run())
        assertEquals(GpuCheck.Failed, GpuTrial({ Model(it, 1) { error("lost") } }) { now }.run())
        assertEquals(2, log.count { it == "close GPU" })
    }

    @Test
    fun `The GPU counts also if the processor can't be measured`() = runTest {
        assertEquals(GpuCheck.Works(900, null), GpuTrial({ if (it == Engine.CPU) error("") else right(it) }) { now }.run())
    }

    @Test
    fun `A processor that takes too long isn't waited for`() = runTest {
        val check = GpuTrial({ if (it == Engine.CPU) Model(it, 0) { delay(3_600_000); "Lima" } else right(it) }) { now }.run()
        assertEquals(GpuCheck.Works(900, null), check)
        assertEquals("close CPU", log.last())
        assertTrue(currentTime < 200_000)
    }

    @Test
    fun `It's only worth it if it's faster`() {
        assertTrue(GpuCheck.Works(900, 2100).isWorthIt)
        assertFalse(GpuCheck.Works(2100, 900).isWorthIt)
        assertTrue(GpuCheck.Works(900, null).isWorthIt)
        assertFalse(GpuCheck.Failed.isWorthIt)
    }

    // While working

    private var fallbacks = 0

    private fun fallback(first: Engine = Engine.GPU, open: (Engine) -> Model) = FallbackGenerator(first, open) { fallbacks++ }

    @Test
    fun `Uses the GPU while it works`() = runTest {
        val generator = fallback(open = ::right)
        assertEquals("Lima.", generator.generate("", "") {})
        assertEquals(Engine.GPU, generator.engine)
        assertEquals(0, fallbacks)
        generator.close()
        assertEquals(listOf("GPU", "close GPU"), log)
    }

    @Test
    fun `Loads the model on the processor if the GPU can't`() = runTest {
        val generator = fallback { if (it == Engine.GPU) throw OutOfMemoryError() else right(it) }
        assertEquals(Engine.CPU, generator.engine)
        assertEquals(1, fallbacks)
        assertEquals("Lima.", generator.generate("", "") {})
    }

    @Test
    fun `Writes the same answer on the processor if the GPU breaks`() = runTest {
        val texts = ArrayList<String>()
        val generator = fallback { engine -> if (engine == Engine.GPU) Model(engine, 1) { error("lost") } else Model(engine, 1) { it.uppercase() } }
        assertEquals("ASKED", generator.generate("", "asked") { texts += it })
        assertEquals(listOf("GPU", "close GPU", "CPU"), log)
        assertEquals(listOf("ASKED"), texts)
        assertEquals(Engine.CPU, generator.engine)
        assertEquals(1, fallbacks)
    }

    @Test
    fun `The GPU isn't to blame for what the processor can't do either`() = runTest {
        assertThrows(IllegalStateException::class.java) { fallback { error("damaged") } }
        val generator = fallback { Model(it, 1) { error("too long") } }
        try {
            generator.generate("", "") {}
            fail()
        } catch (_: IllegalStateException) {
        }
        assertEquals(0, fallbacks)
    }

    @Test
    fun `Stopping isn't a failure`() = runTest {
        val generator = fallback { Model(it, 1) { awaitCancellation() } }
        val job = launch { generator.generate("", "") {} }
        runCurrent()
        job.cancel()
        job.join()
        assertEquals(Engine.GPU, generator.engine)
        assertEquals(listOf("GPU"), log)
    }

    @Test
    fun `A GPU that cancels by itself has failed`() = runTest {
        val generator = fallback { if (it == Engine.GPU) Model(it, 1) { throw CancellationException("by the library") } else right(it) }
        assertEquals("Lima.", generator.generate("", "") {})
        assertEquals(1, fallbacks)
    }

    // When its process dies

    @Test
    fun `Does the work again on the processor if the GPU ends the process`() = runTest {
        val tried = ArrayList<Engine>()
        val result = withProcessor(Engine.GPU, onGpuDied = { fallbacks++ }) { engine ->
            tried += engine
            if (engine == Engine.GPU) throw ProcessDied() else "done"
        }
        assertEquals("done", result)
        assertEquals(listOf(Engine.GPU, Engine.CPU), tried)
        assertEquals(1, fallbacks)
    }

    @Test
    fun `If the processor's one dies too, there is nothing else to try`() = runTest {
        var tries = 0
        try {
            withProcessor(Engine.CPU, onGpuDied = { fallbacks++ }) { tries++; throw ProcessDied() }
            fail()
        } catch (_: ProcessDied) {
        }
        assertEquals(1, tries)
        assertEquals(0, fallbacks)
    }
}
