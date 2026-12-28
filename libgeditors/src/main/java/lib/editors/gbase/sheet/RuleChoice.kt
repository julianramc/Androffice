package lib.editors.gbase.sheet

import lib.editors.base.engine.CellRule
import lib.editors.base.engine.CellRule.Type
import lib.editors.base.engine.Comparison

/** How the cells of a rule look, "RRGGBB" or "" to leave a color. */
data class RuleLook(val fill: String = "", val color: String = "", val bold: Boolean = false) {
    companion object {
        /** Excel's, which people know: red, yellow, green, blue; then letters only. */
        val ALL = listOf(
            RuleLook("FFC7CE", "9C0006"), RuleLook("FFEB9C", "9C5700"), RuleLook("C6EFCE", "006100"), RuleLook("DDEBF7", "1F4E78"),
            RuleLook(color = "C00000", bold = true), RuleLook(color = "006100", bold = true), RuleLook(bold = true)
        )
    }
}

/** Which cells a rule highlights, with how many [values] each asks for. */
enum class RuleChoice(
    val values: Int, private val type: Type,
    private val comparison: Comparison? = null, private val opposite: Boolean = false, private val period: String = ""
) {
    GREATER(1, Type.COMPARE, Comparison.GREATER), LESS(1, Type.COMPARE, Comparison.LESS), BETWEEN(2, Type.COMPARE, Comparison.BETWEEN),
    EQUALS(1, Type.COMPARE, Comparison.EQUALS), NOT_EQUALS(1, Type.COMPARE, Comparison.NOT_EQUALS),
    CONTAINS(1, Type.CONTAINS), NOT_CONTAINS(1, Type.NOT_CONTAINS), BEGINS(1, Type.BEGINS), ENDS(1, Type.ENDS),
    DUPLICATE(0, Type.DUPLICATE), UNIQUE(0, Type.UNIQUE),
    TOP(1, Type.TOP), BOTTOM(1, Type.TOP, opposite = true),
    ABOVE_AVERAGE(0, Type.AVERAGE), BELOW_AVERAGE(0, Type.AVERAGE, opposite = true),
    TODAY(0, Type.PERIOD, period = "today"), YESTERDAY(0, Type.PERIOD, period = "yesterday"), TOMORROW(0, Type.PERIOD, period = "tomorrow"),
    LAST_7_DAYS(0, Type.PERIOD, period = "last7Days"), THIS_WEEK(0, Type.PERIOD, period = "thisWeek"),
    THIS_MONTH(0, Type.PERIOD, period = "thisMonth"), LAST_MONTH(0, Type.PERIOD, period = "lastMonth"),
    BLANK(0, Type.BLANK), NOT_BLANK(0, Type.NOT_BLANK), ERROR(0, Type.ERROR), FORMULA(1, Type.FORMULA);

    /** Null while a value is missing or no number it can be. */
    fun rule(first: String, second: String, look: RuleLook): CellRule? {
        val one = first.trim()
        val other = second.trim()
        if (values > 0 && one.isEmpty() || values > 1 && other.isEmpty()) return null
        val rule = CellRule(type, fill = look.fill, color = look.color, bold = look.bold)
        return when (type) {
            Type.COMPARE -> rule.copy(comparison = comparison, value1 = one, value2 = if (values > 1) other else "")
            Type.FORMULA -> rule.copy(value1 = if (one.startsWith("=")) one else "=$one")
            Type.CONTAINS, Type.NOT_CONTAINS, Type.BEGINS, Type.ENDS -> rule.copy(text = one)
            Type.TOP -> one.toIntOrNull()?.takeIf { it in 1..MAX_RANK }?.let { rule.copy(rank = it, bottom = opposite) }
            Type.AVERAGE -> rule.copy(above = !opposite)
            Type.PERIOD -> rule.copy(period = period)
            else -> rule
        }
    }

    companion object {
        private const val MAX_RANK = 1000

        /** Null for those without a choice here (scales, bars, icons and others of files). */
        fun of(rule: CellRule): RuleChoice? = entries.firstOrNull {
            it.type == rule.type && when (rule.type) {
                Type.COMPARE -> it.comparison == rule.comparison
                Type.TOP -> it.opposite == rule.bottom
                Type.AVERAGE -> it.opposite != rule.above
                Type.PERIOD -> it.period == rule.period
                else -> true
            }
        }
    }
}
