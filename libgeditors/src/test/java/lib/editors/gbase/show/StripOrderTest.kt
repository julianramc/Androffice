package lib.editors.gbase.show

import org.junit.Assert.assertEquals
import org.junit.Test

class StripOrderTest {

    private val order = StripOrder(listOf(50f, 150f, 250f, 350f), 1)

    @Test
    fun `where a slide goes by where it is let go`() {
        assertEquals(listOf(0, 1, 1, 2, 3), listOf(20f, 60f, 240f, 260f, 900f).map(order::target))
    }

    @Test
    fun `the others make room`() {
        assertEquals(listOf(0, 0, -1, -1), List(4) { order.shift(it, 3) })
        assertEquals(listOf(1, 0, 0, 0), List(4) { order.shift(it, 0) })
        assertEquals(listOf(0, 0, 0, 0), List(4) { order.shift(it, 1) })
    }

    @Test
    fun `the taps animations play with`() {
        assertEquals(listOf(0, 1, 1, 2), clicksOf(listOf(false, true, false, true)))
    }
}
