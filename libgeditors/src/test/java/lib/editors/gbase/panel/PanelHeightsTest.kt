package lib.editors.gbase.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PanelHeightsTest {

    private val heights = PanelHeights()

    @Test
    fun `a panel opens over half the screen, or as high as the last one was left`() {
        assertEquals(PanelHeight.HALF, heights.height)
        heights.dropped(0.86f, 0f)
        assertEquals(PanelHeight.FULL, heights.height)
    }

    @Test
    fun `let go it takes the nearest height`() {
        assertEquals(PanelHeight.COMPACT, heights.dropped(0.40f, 0f))
        assertEquals(PanelHeight.HALF, heights.dropped(0.50f, 0f))
        assertEquals(PanelHeight.HALF, heights.dropped(0.70f, 0f))
        assertEquals(PanelHeight.FULL, heights.dropped(0.75f, 0f))
    }

    @Test
    fun `thrown up or down it goes to the next one that way`() {
        assertEquals(PanelHeight.FULL, heights.dropped(0.57f, 2f))
        assertEquals(PanelHeight.HALF, heights.dropped(0.36f, 2f))
        assertEquals(PanelHeight.COMPACT, heights.dropped(0.53f, -2f))
        assertEquals(PanelHeight.FULL, heights.dropped(0.95f, 2f))
    }

    @Test
    fun `dragged or thrown below the lowest height it closes, and the next one opens as before`() {
        heights.dropped(0.86f, 0f)
        assertNull(heights.dropped(0.18f, 0f))
        assertNull(heights.dropped(0.33f, -2f))
        assertEquals(PanelHeight.FULL, heights.height)
    }

    @Test
    fun `a tap on the handle goes through the heights`() {
        assertEquals(PanelHeight.FULL, heights.tapped())
        assertEquals(PanelHeight.COMPACT, heights.tapped())
        assertEquals(PanelHeight.HALF, heights.tapped())
    }

    @Test
    fun `while it's dragged it stays on the screen`() {
        assertEquals(0.9f, PanelHeights.held(1.4f), 0f)
        assertEquals(0.5f, PanelHeights.held(0.5f), 0f)
        assertEquals(0.05f, PanelHeights.held(-0.4f), 0f)
    }
}
