package lib.editors.gbase.sheet

import lib.editors.base.engine.Comparison
import lib.editors.base.engine.FilterCondition
import lib.editors.base.engine.FilterCondition.Kind
import lib.editors.base.engine.FilterCondition.Test as Compared
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterRuleTest {

    @Test
    fun `each kind of column has its own tests`() {
        assertTrue(FilterRule.of(Kind.TEXT).containsAll(listOf(FilterRule.CONTAINS, FilterRule.BEGINS, FilterRule.EQUALS)))
        assertFalse(FilterRule.GREATER in FilterRule.of(Kind.TEXT))
        assertTrue(FilterRule.of(Kind.NUMBER).containsAll(listOf(FilterRule.GREATER, FilterRule.BETWEEN, FilterRule.TOP, FilterRule.ABOVE_AVERAGE)))
        assertTrue(FilterRule.of(Kind.DATE).containsAll(listOf(FilterRule.LESS, FilterRule.TODAY, FilterRule.THIS_MONTH, FilterRule.BETWEEN)))
        assertFalse(FilterRule.TOP in FilterRule.of(Kind.DATE))
    }

    @Test
    fun `a condition from a test and its values`() {
        assertEquals(FilterCondition(Kind.TEXT, first = Compared(Comparison.CONTAINS, "ana")), FilterRule.CONTAINS.condition(Kind.TEXT, " ana ", ""))
        assertEquals(
            FilterCondition(Kind.NUMBER, first = Compared(Comparison.GREATER_OR_EQUAL, "2"), second = Compared(Comparison.LESS_OR_EQUAL, "9")),
            FilterRule.BETWEEN.condition(Kind.NUMBER, "2", "9")
        )
        assertEquals(FilterCondition.Top(5, bottom = true), FilterRule.BOTTOM.condition(Kind.NUMBER, "5", "")!!.top)
        assertEquals("thisMonth", FilterRule.THIS_MONTH.condition(Kind.DATE, "", "")!!.dynamic)
    }

    @Test
    fun `none without the values it needs`() {
        assertNull(FilterRule.CONTAINS.condition(Kind.TEXT, " ", ""))
        assertNull(FilterRule.BETWEEN.condition(Kind.NUMBER, "2", ""))
        assertNull(FilterRule.TOP.condition(Kind.NUMBER, "many", ""))
        assertNull(FilterRule.TOP.condition(Kind.NUMBER, "0", ""))
        assertNull("sdkjs takes up to 500", FilterRule.TOP.condition(Kind.NUMBER, "501", ""))
    }

    @Test
    fun `the test of a condition, with its values`() {
        FilterRule.entries.forEach { test ->
            val condition = test.condition(Kind.NUMBER, "3", "8")!!
            val (found, first, second) = FilterRule.of(condition)!!
            assertEquals(test, found)
            if (test.values > 0) assertEquals(test.name, "3", first)
            if (test.values > 1) assertEquals(test.name, "8", second)
        }
        assertNull("one without a test here", FilterRule.of(FilterCondition(and = false, first = Compared(Comparison.CONTAINS, "a"), second = Compared(Comparison.BEGINS, "b"))))
        assertNull(FilterRule.of(FilterCondition()))
    }
}
