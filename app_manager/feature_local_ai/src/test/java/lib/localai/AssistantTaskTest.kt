package lib.localai

import lib.localai.text.AssistantTask
import lib.localai.text.AssistantTask.ASK
import lib.localai.text.AssistantTask.CORRECT
import lib.localai.text.AssistantTask.EXPLAIN
import lib.localai.text.AssistantTask.FACTS
import lib.localai.text.AssistantTask.INSIGHTS
import lib.localai.text.AssistantTask.QUESTIONS
import lib.localai.text.AssistantTask.SUMMARIZE
import lib.localai.text.AssistantTask.TRANSLATE
import lib.localai.text.DocumentKind
import org.junit.Assert.assertEquals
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

    @Test
    fun `each kind of document has the tasks that make sense for it`() {
        assertEquals(listOf(SUMMARIZE, CORRECT, TRANSLATE, FACTS, EXPLAIN), AssistantTask.of(DocumentKind.TEXT))
        assertEquals(listOf(SUMMARIZE, FACTS, EXPLAIN, TRANSLATE, CORRECT), AssistantTask.of(DocumentKind.PDF))
        assertEquals(listOf(INSIGHTS, EXPLAIN, SUMMARIZE, TRANSLATE, CORRECT), AssistantTask.of(DocumentKind.CELLS))
        assertEquals(listOf(SUMMARIZE, QUESTIONS, CORRECT, TRANSLATE, EXPLAIN), AssistantTask.of(DocumentKind.SLIDES))
        // Questions are written, not tapped
        assertTrue(DocumentKind.entries.none { ASK in AssistantTask.of(it) })
    }

    @Test
    fun `an unknown kind is a text`() {
        assertEquals(DocumentKind.PDF, DocumentKind.of("PDF"))
        assertEquals(DocumentKind.TEXT, DocumentKind.of(null))
        assertEquals(DocumentKind.TEXT, DocumentKind.of("other"))
    }
}
