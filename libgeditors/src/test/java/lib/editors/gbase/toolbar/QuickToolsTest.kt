package lib.editors.gbase.toolbar

import lib.editors.gbase.ribbon.RibbonKind
import lib.editors.gbase.ribbon.RibbonTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickToolsTest {

    private fun all(kind: RibbonKind, dictates: Boolean = true, assists: Boolean = true) =
        QuickTools.of(kind, dictates, assists).run { first + after }

    @Test
    fun `documents have styles, lists, colours, indents, dictation and the AI at one touch`() {
        assertEquals(
            listOf(
                RibbonTool.HEADING_1, RibbonTool.HEADING_2, RibbonTool.NORMAL, RibbonTool.BULLETS, RibbonTool.NUMBERS, RibbonTool.TEXT_COLOR,
                RibbonTool.HIGHLIGHT, RibbonTool.INDENT_LESS, RibbonTool.INDENT_MORE, RibbonTool.DICTATE, RibbonTool.ASSIST
            ), all(RibbonKind.DOCUMENT)
        )
    }

    // A phone shows few of them beside the side tools' tabs
    @Test
    fun `nothing of a document is put before bold, italic and underline`() {
        assertEquals(emptyList<RibbonTool>(), QuickTools.of(RibbonKind.DOCUMENT, dictates = true, assists = true).first)
    }

    @Test
    fun `sheets have formats of numbers, cells and formulas`() {
        assertTrue(
            all(RibbonKind.SHEET).containsAll(
                listOf(
                    RibbonTool.CURRENCY, RibbonTool.PERCENT, RibbonTool.DECIMALS_MORE, RibbonTool.DECIMALS_LESS, RibbonTool.MERGE, RibbonTool.WRAP,
                    RibbonTool.BORDERS, RibbonTool.FILL, RibbonTool.FUNCTIONS, RibbonTool.FREEZE_ROW, RibbonTool.ASSIST
                )
            )
        )
    }

    @Test
    fun `presentations have slides, and what goes on them`() {
        assertTrue(
            all(RibbonKind.SLIDES).containsAll(
                listOf(
                    RibbonTool.NEW_SLIDE, RibbonTool.DUPLICATE_SLIDE, RibbonTool.SLIDE_LAYOUT, RibbonTool.TEXT_BOX, RibbonTool.SHAPE,
                    RibbonTool.NOTES, RibbonTool.TRANSITION, RibbonTool.SHOW, RibbonTool.ASSIST
                )
            )
        )
    }

    @Test
    fun `none twice, and none that the toolbar has already`() {
        val own = setOf(RibbonTool.BOLD, RibbonTool.ITALIC, RibbonTool.UNDERLINE, RibbonTool.PAINTER, RibbonTool.ALIGN_LEFT, RibbonTool.SUM, RibbonTool.DATA, RibbonTool.PEN)
        for (kind in RibbonKind.entries) {
            val tools = all(kind)
            assertEquals(tools.size, tools.toSet().size)
            assertTrue(tools.none { it in own })
        }
    }

    @Test
    fun `without a microphone or an AI, not their buttons`() {
        for (kind in RibbonKind.entries) {
            val tools = all(kind, dictates = false, assists = false)
            assertFalse(RibbonTool.DICTATE in tools)
            assertFalse(RibbonTool.ASSIST in tools)
        }
    }
}
