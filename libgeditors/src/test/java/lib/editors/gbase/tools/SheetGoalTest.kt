package lib.editors.gbase.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SheetGoalTest {

    @Test
    fun `cells and numbers as they are typed`() {
        val goal = SheetGoal.of(" b7", "1500,5", "\$C\$2")!!
        assertEquals("B7", goal.formula)
        assertEquals(1500.5, goal.value, 0.0)
        assertEquals("C2", goal.changing)
        assertEquals(-3.25, SheetGoal.of("A1", "-3.25", "A2")!!.value, 0.0)
        assertEquals(1500.0, SheetGoal.of("A1", "1 500", "A2")!!.value, 0.0)
    }

    @Test
    fun `nothing else`() {
        assertNull(SheetGoal.of("total", "5", "A2"))
        assertNull(SheetGoal.of("A1", "five", "A2"))
        assertNull(SheetGoal.of("A1", "1,500,000", "A2"))
        assertNull(SheetGoal.of("A1", "5", ""))
        assertNull("the formula's own cell", SheetGoal.of("A1", "5", "a1"))
    }
}
