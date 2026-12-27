package lib.localai

import lib.localai.text.AssistantTask
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantTaskTest {

    @Test
    fun `a selection is only replaced by its corrected or translated text`() {
        assertTrue(AssistantTask.CORRECT.canInsert(isSelection = true))
        assertTrue(AssistantTask.TRANSLATE.canInsert(isSelection = true))
        assertFalse(AssistantTask.SUMMARIZE.canInsert(isSelection = true))
        assertFalse(AssistantTask.ASK.canInsert(isSelection = true))
    }

    @Test
    fun `without a selection everything can be inserted`() {
        assertTrue(AssistantTask.entries.all { it.canInsert(isSelection = false) })
    }

    @Test
    fun `a text that was stopped halfway takes the place of nothing`() {
        assertFalse(AssistantTask.CORRECT.canInsert(isSelection = true, isDone = false))
        assertFalse(AssistantTask.TRANSLATE.canInsert(isSelection = false, isDone = false))
        assertTrue(AssistantTask.SUMMARIZE.canInsert(isSelection = false, isDone = false))
    }
}
