package lib.editors.base.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class SelectionStatsTest {

    @Test
    fun `reads what the engine gives`() {
        val stats = SelectionStats.parse("""{"count":5,"numbers":4,"sum":"1.250,5","average":"312,6","min":"-3","max":"900"}""")
        assertEquals(SelectionStats(5, 4, "1.250,5", "312,6", "-3", "900"), stats)
    }
}
