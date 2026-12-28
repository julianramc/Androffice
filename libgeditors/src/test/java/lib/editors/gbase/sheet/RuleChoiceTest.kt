package lib.editors.gbase.sheet

import lib.editors.base.engine.CellRule
import lib.editors.base.engine.CellRule.Type
import lib.editors.base.engine.Comparison
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleChoiceTest {

    private val look = RuleLook.ALL.first()

    @Test
    fun `a rule from a choice, its values and a look`() {
        assertEquals(
            CellRule(Type.COMPARE, comparison = Comparison.GREATER, value1 = "5", fill = look.fill, color = look.color, bold = look.bold),
            RuleChoice.GREATER.rule(" 5 ", "", look)
        )
        val between = RuleChoice.BETWEEN.rule("1", "9", look)!!
        assertEquals(listOf("1", "9"), listOf(between.value1, between.value2))
        assertEquals("ana", RuleChoice.CONTAINS.rule("ana", "", look)!!.text)
        assertEquals(true to 3, RuleChoice.BOTTOM.rule("3", "", look)!!.let { it.bottom to it.rank })
        assertEquals(false, RuleChoice.BELOW_AVERAGE.rule("", "", look)!!.above)
        assertEquals("last7Days", RuleChoice.LAST_7_DAYS.rule("", "", look)!!.period)
        assertEquals("a formula begins with =", "=B2>5", RuleChoice.FORMULA.rule("B2>5", "", look)!!.value1)
    }

    @Test
    fun `none without its values`() {
        assertNull(RuleChoice.EQUALS.rule("", "", look))
        assertNull(RuleChoice.BETWEEN.rule("1", " ", look))
        assertNull(RuleChoice.TOP.rule("0", "", look))
        assertNull(RuleChoice.TOP.rule("ten", "", look))
        assertNull(RuleChoice.TOP.rule("1001", "", look))
    }

    @Test
    fun `the choice of a rule`() {
        for (choice in RuleChoice.entries) assertEquals(choice, RuleChoice.of(choice.rule("2", "3", look)!!))
        assertNull(RuleChoice.of(CellRule(Type.SCALE)))
    }

    @Test
    fun `looks differ`() {
        assertEquals(RuleLook.ALL.size, RuleLook.ALL.toSet().size)
        assertTrue(RuleLook.ALL.all { it.fill.isNotEmpty() || it.color.isNotEmpty() || it.bold })
    }
}
