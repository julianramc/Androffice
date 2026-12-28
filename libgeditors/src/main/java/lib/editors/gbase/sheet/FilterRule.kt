package lib.editors.gbase.sheet

import lib.editors.base.engine.Comparison
import lib.editors.base.engine.FilterCondition
import lib.editors.base.engine.FilterCondition.Kind

/** The conditions a column's filter can have, with how many [values] each asks for. */
enum class FilterRule(val values: Int, private val comparison: Comparison? = null, private val dynamic: String? = null) {
    EQUALS(1, Comparison.EQUALS), NOT_EQUALS(1, Comparison.NOT_EQUALS),
    CONTAINS(1, Comparison.CONTAINS), NOT_CONTAINS(1, Comparison.NOT_CONTAINS), BEGINS(1, Comparison.BEGINS), ENDS(1, Comparison.ENDS),
    GREATER(1, Comparison.GREATER), GREATER_OR_EQUAL(1, Comparison.GREATER_OR_EQUAL),
    LESS(1, Comparison.LESS), LESS_OR_EQUAL(1, Comparison.LESS_OR_EQUAL), BETWEEN(2),
    TOP(1), BOTTOM(1), ABOVE_AVERAGE(0, dynamic = "aboveAverage"), BELOW_AVERAGE(0, dynamic = "belowAverage"),
    TODAY(0, dynamic = "today"), YESTERDAY(0, dynamic = "yesterday"), TOMORROW(0, dynamic = "tomorrow"),
    THIS_WEEK(0, dynamic = "thisWeek"), LAST_WEEK(0, dynamic = "lastWeek"), THIS_MONTH(0, dynamic = "thisMonth"), LAST_MONTH(0, dynamic = "lastMonth"),
    THIS_QUARTER(0, dynamic = "thisQuarter"), THIS_YEAR(0, dynamic = "thisYear"), LAST_YEAR(0, dynamic = "lastYear");

    /** Null while a value is missing or no number it can be. */
    fun condition(kind: Kind, first: String, second: String): FilterCondition? {
        val one = first.trim()
        val other = second.trim()
        if (values > 0 && one.isEmpty() || values > 1 && other.isEmpty()) return null
        return when {
            this == BETWEEN -> FilterCondition(
                kind, first = FilterCondition.Test(Comparison.GREATER_OR_EQUAL, one), second = FilterCondition.Test(Comparison.LESS_OR_EQUAL, other)
            )
            this == TOP || this == BOTTOM ->
                one.toIntOrNull()?.takeIf { it in 1..MAX_TOP }?.let { FilterCondition(kind, top = FilterCondition.Top(it, bottom = this == BOTTOM)) }
            dynamic != null -> FilterCondition(kind, dynamic = dynamic)
            else -> FilterCondition(kind, first = FilterCondition.Test(comparison!!, one))
        }
    }

    companion object {
        private const val MAX_TOP = 500

        fun of(kind: Kind): List<FilterRule> = when (kind) {
            Kind.TEXT -> listOf(CONTAINS, NOT_CONTAINS, BEGINS, ENDS, EQUALS, NOT_EQUALS)
            Kind.NUMBER -> listOf(GREATER, GREATER_OR_EQUAL, LESS, LESS_OR_EQUAL, BETWEEN, EQUALS, NOT_EQUALS, TOP, BOTTOM, ABOVE_AVERAGE, BELOW_AVERAGE)
            Kind.DATE -> listOf(
                TODAY, YESTERDAY, TOMORROW, THIS_WEEK, LAST_WEEK, THIS_MONTH, LAST_MONTH, THIS_QUARTER, THIS_YEAR, LAST_YEAR,
                LESS, GREATER, BETWEEN, EQUALS
            )
        }

        /** The test [condition] is, with its values; null for others (two texts, one or the other). */
        fun of(condition: FilterCondition): Triple<FilterRule, String, String>? {
            condition.top?.let { return Triple(if (it.bottom) BOTTOM else TOP, it.count.toString(), "").takeIf { _ -> !it.percent } }
            condition.dynamic?.let { name -> return entries.firstOrNull { it.dynamic == name }?.let { Triple(it, "", "") } }
            val first = condition.first ?: return null
            val second = condition.second
            if (second != null) {
                val isRange = condition.and && first.comparison == Comparison.GREATER_OR_EQUAL && second.comparison == Comparison.LESS_OR_EQUAL
                return if (isRange) Triple(BETWEEN, first.value, second.value) else null
            }
            return entries.firstOrNull { it.comparison == first.comparison }?.let { Triple(it, first.value, "") }
        }
    }
}
