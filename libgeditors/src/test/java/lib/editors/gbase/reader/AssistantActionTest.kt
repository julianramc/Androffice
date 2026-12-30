package lib.editors.gbase.reader

import lib.editors.gbase.reader.AssistantAction.FORMULA
import lib.editors.gbase.reader.AssistantAction.IMPROVE
import lib.editors.gbase.reader.AssistantAction.INSIGHTS
import lib.editors.gbase.reader.AssistantAction.NEW_SLIDES
import lib.editors.gbase.reader.AssistantAction.QUESTIONS
import lib.editors.gbase.reader.AssistantAction.SUMMARIZE
import lib.editors.gbase.reader.AssistantAction.TONE
import lib.editors.gbase.reader.AssistantAction.TO_SLIDES
import lib.editors.gbase.ribbon.RibbonKind
import org.junit.Assert.assertEquals
import org.junit.Test

class AssistantActionTest {

    @Test
    fun `each editor has its own`() {
        assertEquals(listOf(IMPROVE, TONE, SUMMARIZE, TO_SLIDES), AssistantAction.of(RibbonKind.DOCUMENT, editing = true))
        assertEquals(listOf(FORMULA, INSIGHTS), AssistantAction.of(RibbonKind.SHEET, editing = true))
        assertEquals(listOf(NEW_SLIDES, QUESTIONS, SUMMARIZE), AssistantAction.of(RibbonKind.SLIDES, editing = true))
    }

    @Test
    fun `while reading, only what writes nothing`() {
        assertEquals(listOf(SUMMARIZE, TO_SLIDES), AssistantAction.of(RibbonKind.DOCUMENT, editing = false))
        assertEquals(listOf(INSIGHTS), AssistantAction.of(RibbonKind.SHEET, editing = false))
        assertEquals(listOf(QUESTIONS, SUMMARIZE), AssistantAction.of(RibbonKind.SLIDES, editing = false))
    }

    @Test
    fun `over selected text, what is done with a piece of text`() {
        assertEquals(listOf(IMPROVE, TONE, SUMMARIZE), AssistantAction.ofSelection(editing = true))
        assertEquals(listOf(SUMMARIZE), AssistantAction.ofSelection(editing = false))
    }

    @Test
    fun `a presentation is made of the whole document, whatever is selected`() {
        assertEquals(setOf(TO_SLIDES, NEW_SLIDES, QUESTIONS), AssistantAction.entries.filter { it.isOfWhole }.toSet())
    }

    // lib.localai.text.AssistantTask, by its names
    @Test
    fun `the names the assistant knows`() {
        assertEquals(
            listOf("CORRECT", "TONE", "SUMMARIZE", "OUTLINE", "FORMULA", "INSIGHTS", "OUTLINE", "QUESTIONS"),
            listOf(IMPROVE, TONE, SUMMARIZE, TO_SLIDES, FORMULA, INSIGHTS, NEW_SLIDES, QUESTIONS).map { it.task }
        )
    }
}
