package lib.editors.gbase.ribbon

import lib.editors.base.engine.Alignment
import lib.editors.base.engine.CellFormat
import lib.editors.base.engine.TextFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RibbonTest {

    @Test
    fun `on wide windows, not on a phone's on its side`() {
        assertFalse(Ribbon.fits(411, 891))
        assertFalse(Ribbon.fits(800, 1280))
        assertFalse(Ribbon.fits(891, 411))
        assertTrue(Ribbon.fits(891, 600))
        assertTrue(Ribbon.fits(1280, 800))
    }

    @Test
    fun `every editor writes and inserts, only sheets have data`() {
        for (kind in RibbonKind.entries) {
            val tabs = Ribbon.tabs(kind)
            assertEquals(listOf(RibbonTab.HOME, RibbonTab.INSERT), tabs.take(2))
            assertEquals(kind == RibbonKind.SHEET, RibbonTab.DATA in tabs)
            assertTrue(RibbonTab.REVIEW in tabs)
        }
    }

    @Test
    fun `each tool is there once, and what the plan asks at one touch`() {
        for (kind in RibbonKind.entries) {
            val tools = Ribbon.home(kind).flatten()
            assertEquals(tools.size, tools.toSet().size)
            assertTrue(tools.containsAll(listOf(RibbonTool.PASTE_TEXT, RibbonTool.PAINTER, RibbonTool.FONT, RibbonTool.SIZE, RibbonTool.TEXT_COLOR)))
        }
        assertTrue(Ribbon.home(RibbonKind.DOCUMENT).flatten().containsAll(listOf(RibbonTool.STYLE, RibbonTool.BULLETS, RibbonTool.INDENT_MORE, RibbonTool.ALIGN_JUSTIFY)))
        assertFalse(RibbonTool.STYLE in Ribbon.home(RibbonKind.SLIDES).flatten())
        assertTrue(Ribbon.home(RibbonKind.SHEET).flatten().containsAll(listOf(RibbonTool.FILL, RibbonTool.BORDERS, RibbonTool.NUMBER_FORMAT, RibbonTool.SUM)))
    }

    @Test
    fun `sizes grow and shrink as Word's`() {
        assertEquals(12.0, Ribbon.nextSize(11.0, up = true), 0.0)
        assertEquals(14.0, Ribbon.nextSize(12.0, up = true), 0.0)
        assertEquals(12.0, Ribbon.nextSize(13.0, up = false), 0.0)
        assertEquals(80.0, Ribbon.nextSize(72.0, up = true), 0.0)
        assertEquals(72.0, Ribbon.nextSize(80.0, up = false), 0.0)
        assertEquals(7.0, Ribbon.nextSize(8.0, up = false), 0.0)
        assertEquals(1.0, Ribbon.nextSize(1.0, up = false), 0.0)
        // Text of several sizes has none
        assertEquals(0.0, Ribbon.nextSize(0.0, up = true), 0.0)
    }

    @Test
    fun `what is on at the cursor`() {
        val text = RibbonFormat.of(TextFormat(bold = true, baseline = 2, list = 1, alignment = Alignment.JUSTIFY, fontName = "Arial", fontSize = 11.0))
        assertEquals(setOf(RibbonTool.BOLD, RibbonTool.SUPERSCRIPT, RibbonTool.NUMBERS, RibbonTool.ALIGN_JUSTIFY), RibbonTool.entries.filter(text::isOn).toSet())
        assertEquals("Arial", text.font)
        val cell = RibbonFormat.of(CellFormat(italic = true, wrap = true, merged = true, alignment = Alignment.RIGHT, numFormatType = 8))
        assertEquals(setOf(RibbonTool.ITALIC, RibbonTool.WRAP, RibbonTool.MERGE, RibbonTool.ALIGN_RIGHT), RibbonTool.entries.filter(cell::isOn).toSet())
        assertEquals(8, cell.numberFormat)
    }
}
