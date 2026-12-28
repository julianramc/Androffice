package lib.editors.gbase.wait

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineWaitTest {

    private val seen = mutableListOf<String>()
    private val reopened = CompletableDeferred<Unit>()

    private fun waiting(vararg answers: Boolean): EngineWait {
        val left = answers.toMutableList()
        return EngineWait(
            show = { seen += "show" },
            hide = { seen += "hide" },
            ask = {
                seen += "ask"
                if (left.isEmpty()) {
                    try {
                        awaitCancellation()
                    } finally {
                        seen += "taken away"
                    }
                }
                left.removeAt(0)
            },
            reopen = {
                seen += "reopen"
                reopened.complete(Unit)
            },
            shownAfterMs = 20,
            patienceMs = 60
        )
    }

    @Test
    fun `what is quick shows nothing`() = runBlocking {
        assertEquals(7, waiting().during { 7 })
        delay(100)
        assertEquals(listOf("hide"), seen)
    }

    @Test
    fun `what takes a moment is told, until it is done`() = runBlocking {
        waiting().during { delay(45) }
        delay(100)
        assertEquals(listOf("show", "hide"), seen)
    }

    @Test
    fun `what doesn't end can be waited for, and it is asked again`() = runBlocking {
        waiting(true, true, false).during { reopened.await() }
        assertEquals(listOf("show", "ask", "ask", "ask", "reopen", "hide"), seen)
    }

    @Test
    fun `the question goes away when it is done after all`() = runBlocking {
        waiting().during { delay(150) }
        assertEquals(listOf("show", "ask"), seen.take(2))
        assertEquals(setOf("taken away", "hide"), seen.drop(2).toSet())
    }

    @Test
    fun `what fails isn't waited for any more`() = runBlocking {
        val failure = runCatching { waiting().during { error("no") } }.exceptionOrNull()
        assertTrue("$failure", failure is IllegalStateException)
        delay(100)
        assertEquals(listOf("hide"), seen)
    }
}
