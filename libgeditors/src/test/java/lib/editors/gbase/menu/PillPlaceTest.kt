package lib.editors.gbase.menu

import org.junit.Assert.assertEquals
import org.junit.Test

class PillPlaceTest {

    private fun place(left: Int, top: Int, right: Int, bottom: Int) =
        pillPlace(PillArea(left, top, right, bottom), pillWidth = 300, pillHeight = 50, viewWidth = 400, viewHeight = 800, gap = 10)

    @Test
    fun `above what is selected, in its middle`() = assertEquals(PillPlace(50, 240), place(150, 300, 250, 340))

    @Test
    fun `never out of the sides`() {
        assertEquals(PillPlace(10, 240), place(0, 300, 40, 340))
        assertEquals(PillPlace(90, 240), place(360, 300, 400, 340))
    }

    @Test
    fun `below it when there is no room above`() = assertEquals(PillPlace(50, 90), place(150, 20, 250, 80))

    @Test
    fun `near the top when it fills the view`() = assertEquals(PillPlace(50, 10), place(150, -300, 250, 1200))

    @Test
    fun `wider than the view, from its start`() =
        assertEquals(10, pillPlace(PillArea(100, 300, 200, 320), 500, 50, 400, 800, 10).x)

    @Test
    fun `as many colours as fit beside the buttons`() {
        assertEquals(4, dotsThatFit(4, dot = 32, buttons = 200, width = 400))
        assertEquals(2, dotsThatFit(4, dot = 32, buttons = 200, width = 270))
        assertEquals(0, dotsThatFit(4, dot = 32, buttons = 200, width = 180))
    }
}
