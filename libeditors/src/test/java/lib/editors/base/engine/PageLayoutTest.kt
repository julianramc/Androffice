package lib.editors.base.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageLayoutTest {

    @Test
    fun `parses a table's sizes and parts`() {
        assertNull(TableLayout.parse("null"))
        assertEquals(
            TableLayout(50.5, 8.0, true, canSplit = true, parts = setOf(TablePart.HEADER_ROW, TablePart.BANDED_ROWS)),
            TableLayout.parse("""{"columnWidth": 50.5, "rowHeight": 8, "headerRow": true, "canSplit": true, "look": {"FirstRow": true, "LastRow": false, "BandHor": true}}""")
        )
        // Cells of different sizes, on a slide
        assertEquals(TableLayout(), TableLayout.parse("""{"columnWidth": null, "rowHeight": null, "headerRow": null, "canSplit": false, "look": {}}"""))
    }

    @Test
    fun `a style's changes are only what changed`() {
        val old = StyleFormat.parse(
            """{"font": "Arial", "size": 16, "bold": true, "italic": false, "underline": false, "color": "2E74B5", "align": 1, "lineRule": 1, "line": 1.08, "before": 4.2, "after": 0}"""
        )!!
        assertEquals(StyleFormat("Arial", 16.0, bold = true, color = "2E74B5", line = 1.08, beforeMm = 4.2), old)
        assertEquals("{}", old.changesFrom(old).toString())
        val changes = old.copy(size = 20.0, bold = false, align = Alignment.CENTER, line = 1.5).changesFrom(old)
        assertEquals(setOf("size", "bold", "align", "line", "lineRule"), changes.keys().asSequence().toSet())
        assertEquals(20.0, changes.getDouble("size"), 0.0)
        assertEquals(2, changes.getInt("align"))
    }

    @Test
    fun `parses the ruler with its tabs in order`() {
        val ruler = PageRuler.parse(
            """{"page": 0, "width": 210, "height": 297, "left": 30, "right": 180, "top": 20, "bottom": 277, "pageLeft": 30, "pageRight": 180,
                "indentLeft": 10, "indentRight": 5, "first": -10, "tabs": [{"at": 80, "type": 7}, {"at": 40, "type": 8}], "everyTab": 12.5}"""
        )!!
        assertEquals(listOf(TabStop(40.0, TabStop.LEFT), TabStop(80.0, TabStop.RIGHT)), ruler.tabs)
        assertEquals(-10.0, ruler.first, 0.0)
        assertEquals(12.5, ruler.everyTabMm, 0.0)
        assertNull(PageRuler.parse("null"))
    }
}
