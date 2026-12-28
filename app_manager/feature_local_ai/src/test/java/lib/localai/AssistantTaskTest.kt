package lib.localai

import lib.localai.text.AssistantTask
import lib.localai.text.AssistantTask.ASK
import lib.localai.text.AssistantTask.CORRECT
import lib.localai.text.AssistantTask.DATA
import lib.localai.text.AssistantTask.EXPLAIN
import lib.localai.text.AssistantTask.EXPLAIN_FORMULA
import lib.localai.text.AssistantTask.FACTS
import lib.localai.text.AssistantTask.FORMULA
import lib.localai.text.AssistantTask.INSIGHTS
import lib.localai.text.AssistantTask.OUTLINE
import lib.localai.text.AssistantTask.QUESTIONS
import lib.localai.text.AssistantTask.SUMMARIZE
import lib.localai.text.AssistantTask.TONE
import lib.localai.text.AssistantTask.TRANSLATE
import lib.localai.text.DataKind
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
        assertTrue(AssistantTask.TONE.canInsert(isSelection = true))
    }

    @Test
    fun `without a selection everything can be inserted`() {
        // Except what a formula does: it goes in no cell
        assertEquals(listOf(EXPLAIN_FORMULA), AssistantTask.entries.filter { !it.canInsert(isSelection = false) })
    }

    @Test
    fun `a text that was stopped halfway takes the place of nothing`() {
        assertFalse(AssistantTask.CORRECT.canInsert(isSelection = true, isDone = false))
        assertFalse(AssistantTask.TRANSLATE.canInsert(isSelection = false, isDone = false))
        assertTrue(AssistantTask.SUMMARIZE.canInsert(isSelection = false, isDone = false))
    }

    @Test
    fun `each kind of document has the tasks that make sense for it`() {
        assertEquals(listOf(SUMMARIZE, CORRECT, TONE, TRANSLATE, FACTS, EXPLAIN, OUTLINE), AssistantTask.of(DocumentKind.TEXT))
        assertEquals(listOf(SUMMARIZE, FACTS, EXPLAIN, TRANSLATE, OUTLINE, CORRECT), AssistantTask.of(DocumentKind.PDF))
        assertEquals(listOf(FORMULA, EXPLAIN_FORMULA, INSIGHTS, EXPLAIN, SUMMARIZE, TRANSLATE, CORRECT), AssistantTask.of(DocumentKind.CELLS))
        assertEquals(listOf(SUMMARIZE, QUESTIONS, OUTLINE, CORRECT, TONE, TRANSLATE, EXPLAIN), AssistantTask.of(DocumentKind.SLIDES))
        // A bill is opened for its amounts
        assertEquals(listOf(DATA, SUMMARIZE, EXPLAIN), AssistantTask.of(DocumentKind.PDF, DataKind.INVOICE).take(3))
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
