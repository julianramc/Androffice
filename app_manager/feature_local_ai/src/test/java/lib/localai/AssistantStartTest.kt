package lib.localai

import lib.localai.text.AssistantStart
import lib.localai.text.AssistantTask
import lib.localai.text.AssistantTask.ASK
import lib.localai.text.AssistantTask.CORRECT
import lib.localai.text.AssistantTask.FORMULA
import lib.localai.text.AssistantTask.OUTLINE
import lib.localai.text.AssistantTask.TONE
import org.junit.Assert.assertEquals
import org.junit.Test

class AssistantStartTest {

    private fun start(task: String?, prompt: String = "", tasks: List<AssistantTask> = AssistantTask.entries, isFree: Boolean = false) =
        AssistantStart.of(task, prompt, tasks, isFree)

    @Test
    fun `without a task it waits for one`() {
        assertEquals(AssistantStart(), start(null))
        assertEquals(AssistantStart(), start("SOMETHING_ELSE"))
        // Nor one that there is nothing for
        assertEquals(AssistantStart(), start("CORRECT", tasks = listOf(TONE)))
    }

    @Test
    fun `a task begins at once`() = assertEquals(AssistantStart(run = CORRECT), start("CORRECT"))

    @Test
    fun `the tone is no question to show`() {
        assertEquals(AssistantStart(run = TONE, argument = "FRIENDLY"), start("TONE", "FRIENDLY"))
        // Without one it is chosen first
        assertEquals(AssistantStart(choose = TONE), start("TONE"))
    }

    @Test
    fun `a formula is described first`() {
        assertEquals(AssistantStart(writesFormula = true), start("FORMULA"))
        assertEquals(AssistantStart(run = FORMULA, argument = "the total", question = "the total", writesFormula = true), start("FORMULA", "the total"))
    }

    @Test
    fun `slides about a subject`() = assertEquals(AssistantStart(run = OUTLINE, argument = "Rain"), start("OUTLINE", "Rain", isFree = true))

    @Test
    fun `a question without a document is asked, and one about a document waits to be sent`() {
        assertEquals(AssistantStart(run = ASK, argument = "Hello", question = "Hello"), start(null, "Hello", isFree = true))
        assertEquals(AssistantStart(question = "Hello"), start(null, "Hello"))
    }
}
