package lib.editors.gbase.panel

import org.junit.Assert.assertEquals
import org.junit.Test

class SidePaneWidthTest {

    private val tablet = 1280
    private val width = SidePaneWidth(null)

    @Test
    fun `panels beside the document have their own width until it is changed`() {
        assertEquals(360, width.on(tablet))
        assertEquals(480, SidePaneWidth(480).on(tablet))
    }

    @Test
    fun `the document keeps at least half of the screen`() {
        assertEquals(500, width.held(500, tablet))
        assertEquals(640, width.held(900, tablet))
        assertEquals(400, width.held(900, 800))
    }

    @Test
    fun `a panel is never too narrow for what it has`() {
        assertEquals(280, width.held(100, tablet))
        assertEquals(360, width.on(720))
    }

    @Test
    fun `let go, the width stays for the next panels, in other screens too`() {
        assertEquals(600, width.dropped(600, tablet))
        assertEquals(600, width.on(tablet))
        assertEquals(400, width.on(800))
        assertEquals(600, width.on(tablet))
    }

    @Test
    fun `a tap makes it wide and then as it was at first`() {
        assertEquals(640, width.tapped(tablet))
        assertEquals(360, width.tapped(tablet))
        width.dropped(300, tablet)
        assertEquals(640, width.tapped(tablet))
    }
}
