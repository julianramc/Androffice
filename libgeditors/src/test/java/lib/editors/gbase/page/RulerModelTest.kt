package lib.editors.gbase.page

import lib.editors.base.engine.PageRuler
import lib.editors.base.engine.TabStop
import lib.editors.gbase.page.RulerModel.Change
import lib.editors.gbase.page.RulerModel.Grab
import lib.editors.gbase.page.RulerModel.Handle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RulerModelTest {

    // An A4 page with margins of 30 mm, a paragraph 10 mm in with a hanging first line and two tabs
    private fun ruler(indentLeft: Double = 10.0, first: Double = -5.0, indentRight: Double = 0.0, tabs: List<TabStop> = listOf(TabStop(40.0, TabStop.LEFT), TabStop(80.0, TabStop.RIGHT))) =
        PageRuler(0, 210.0, 297.0, 30.0, 180.0, 25.0, 272.0, 30.0, 180.0, indentLeft, indentRight, first, tabs, 12.5)

    private val model = RulerModel(ruler())

    @Test
    fun `where the handles are on the page`() {
        assertEquals(35.0, model.place(Grab(Handle.FIRST_LINE)), 0.0)
        assertEquals(40.0, model.place(Grab(Handle.LEFT)), 0.0)
        assertEquals(180.0, model.place(Grab(Handle.RIGHT)), 0.0)
        assertEquals(110.0, model.place(Grab(Handle.TAB, 1)), 0.0)
        assertEquals(272.0, model.place(Grab(Handle.MARGIN_BOTTOM)), 0.0)
    }

    @Test
    fun `the first line is taken above, the indents below`() {
        val together = RulerModel(ruler(indentLeft = 10.0, first = 0.0))
        assertEquals(Grab(Handle.FIRST_LINE), together.at(41.0, upper = true, reachMm = 5.0))
        assertEquals(Grab(Handle.LEFT), together.at(41.0, upper = false, reachMm = 5.0))
        assertEquals(Grab(Handle.RIGHT), together.at(178.0, upper = false, reachMm = 5.0))
        // Above it, where no handle is, the page's margin
        assertEquals(Grab(Handle.MARGIN_RIGHT), together.at(178.0, upper = true, reachMm = 5.0))
        assertEquals(Grab(Handle.TAB, 0), together.at(72.0, upper = false, reachMm = 5.0))
        assertNull(together.at(90.0, upper = false, reachMm = 5.0))
    }

    @Test
    fun `indents go by quarter centimeters and leave room for the text`() {
        assertEquals(Change.Indents(12.5, 0.0, -5.0), model.moved(Grab(Handle.LEFT), 42.1))
        assertEquals(Change.Indents(10.0, 0.0, 5.0), model.moved(Grab(Handle.FIRST_LINE), 45.4))
        assertEquals(Change.Indents(10.0, 20.0, -5.0), model.moved(Grab(Handle.RIGHT), 160.0))
        assertEquals(Change.Indents(140.0, 0.0, -5.0), model.moved(Grab(Handle.LEFT), 205.0))
        // Out into the margin, not off the page
        assertEquals(Change.Indents(-20.0, 0.0, 0.0), RulerModel(ruler(0.0, 0.0)).moved(Grab(Handle.LEFT), 10.0))
        assertEquals(Change.Indents(-30.0, 0.0, 0.0), RulerModel(ruler(0.0, 0.0)).moved(Grab(Handle.LEFT), -10.0))
    }

    @Test
    fun `tabs are moved, added, changed and pulled off`() {
        assertEquals(Change.Tabs(listOf(TabStop(80.0, TabStop.RIGHT), TabStop(100.0, TabStop.LEFT))), model.moved(Grab(Handle.TAB, 0), 129.4))
        assertEquals(Change.Tabs(listOf(TabStop(40.0, TabStop.LEFT), TabStop(60.0, TabStop.LEFT), TabStop(80.0, TabStop.RIGHT))), model.withTab(90.0))
        assertNull(model.withTab(20.0))
        assertNull(model.withTab(200.0))
        assertEquals(Change.Tabs(listOf(TabStop(80.0, TabStop.RIGHT))), model.withoutTab(0))
        assertEquals(Change.Tabs(listOf(TabStop(40.0, TabStop.CENTER), TabStop(80.0, TabStop.RIGHT))), model.withTabType(0, TabStop.CENTER))
    }

    @Test
    fun `margins stay on the page and leave room`() {
        assertEquals(Change.Margins(20.0, 25.0, 30.0, 25.0), model.moved(Grab(Handle.MARGIN_LEFT), 20.4))
        assertEquals(Change.Margins(30.0, 25.0, 10.0, 25.0), model.moved(Grab(Handle.MARGIN_RIGHT), 199.0))
        assertEquals(Change.Margins(30.0, 0.0, 30.0, 25.0), model.moved(Grab(Handle.MARGIN_TOP), -8.0))
        assertEquals(Change.Margins(30.0, 25.0, 30.0, 242.0), model.moved(Grab(Handle.MARGIN_BOTTOM), 10.0))
    }

    @Test
    fun `its numbers count from the text's side`() {
        assertEquals(listOf(-3, -2, -1, 0, 1), RulerModel.centimeters(30.0, 0.0, 41.0))
        assertEquals("3.5", RulerModel.text(35.0, '.'))
        assertEquals("4", RulerModel.text(40.0, '.'))
        assertEquals("0.25", RulerModel.text(2.5, '.'))
    }
}
