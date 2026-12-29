package lib.editors.gbase.sidebar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SideDrawerTest {

    private val document = sideTabs(SideKind.DOCUMENT)
    private val drawer = SideDrawer().apply { setTabs(document) }

    @Test
    fun `a theme opens its tools and closes them`() {
        assertNull(drawer.open)
        drawer.tap(SideTab.INSERT)
        assertEquals(SideTab.INSERT, drawer.open)
        drawer.tap(SideTab.REVIEW)
        assertEquals(SideTab.REVIEW, drawer.open)
        drawer.tap(SideTab.REVIEW)
        assertNull(drawer.open)
    }

    @Test
    fun `opened without a theme it has the last one`() {
        drawer.show()
        assertEquals(SideTab.HOME, drawer.open)
        drawer.tap(SideTab.VIEW)
        drawer.close()
        drawer.show()
        assertEquals(SideTab.VIEW, drawer.open)
    }

    @Test
    fun `the tools of what is selected leave with it`() {
        drawer.tap(SideTab.INSERT)
        drawer.setTabs(sideTabs(SideKind.DOCUMENT, inTable = true))
        // What one is at stays
        assertEquals(SideTab.INSERT, drawer.open)
        drawer.tap(SideTab.TABLE)
        drawer.setTabs(document)
        assertEquals(SideTab.INSERT, drawer.open)
    }

    @Test
    fun `closed, it opens at the tools of what is selected`() {
        drawer.setTabs(sideTabs(SideKind.DOCUMENT, drawing = true))
        assertNull(drawer.open)
        drawer.show()
        assertEquals(SideTab.DRAWING, drawer.open)
    }

    @Test
    fun `after a tool the document is in sight, unless there is more to choose`() {
        drawer.show()
        drawer.used(stays = true)
        assertEquals(SideTab.HOME, drawer.open)
        drawer.used(stays = false)
        assertNull(drawer.open)
        // Beside the document it covers nothing
        drawer.docked = true
        drawer.show()
        drawer.used(stays = false)
        assertEquals(SideTab.HOME, drawer.open)
    }

    @Test
    fun `hidden, it is out of the way until it is asked for`() {
        drawer.show()
        drawer.isHidden = true
        assertNull(drawer.open)
        assertFalse(drawer.showsRail)
        drawer.show()
        assertTrue(drawer.showsRail)
        drawer.close()
        assertFalse(drawer.showsRail)
    }

    @Test
    fun `back closes it before it leaves`() {
        assertFalse(drawer.back())
        drawer.show()
        assertTrue(drawer.back())
        assertNull(drawer.open)
    }
}
