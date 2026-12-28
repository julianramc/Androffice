package lib.editors.base.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineStepsTest {

    private var time = 0L
    private val steps = EngineSteps { time }

    @Test
    fun `tells what it did and what it is at`() {
        steps.at("open") { time += 120 }
        val inside = steps.at("eoEngine.editPage") {
            time += 31_000
            steps.describe()
        }
        assertEquals("open: 120 ms\neoEngine.editPage: for 31000 ms now", inside)
        assertEquals("open: 120 ms\neoEngine.editPage: 31000 ms", steps.describe())
    }

    @Test
    fun `also what failed has ended`() {
        val failure = runCatching { steps.at("save") { time += 5; error("no") } }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
        assertEquals("save: 5 ms", steps.describe())
    }

    @Test
    fun `only the last ones`() {
        repeat(100) { steps.at("step $it") {} }
        val lines = steps.describe().lines()
        assertEquals(EngineSteps.MOST, lines.size)
        assertEquals("step 99: 0 ms", lines.last())
    }

    @Test
    fun `a script by what it calls, without the text it is given`() {
        assertEquals("eoEngine.commitText", EngineSteps.nameOf("eoEngine.commitText(\"eoEngine.x private\")"))
        assertEquals("eoEngine.canEditPage", EngineSteps.nameOf("String(eoEngine.canEditPage(0))"))
        assertEquals("script", EngineSteps.nameOf("\"private\".length"))
    }
}
