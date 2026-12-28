package lib.editors.gbase.ui.activities

import android.content.Context
import android.widget.EditText
import android.widget.LinearLayout
import lib.editors.base.engine.CellLimits
import lib.editors.base.engine.CellLimits.Type
import lib.editors.base.engine.Comparison
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorState
import lib.editors.gbase.sheet.listSource
import lib.editors.gbase.sheet.listValues
import lib.editors.resources.R as Resources

/** What the selected cells take: a list to choose from, numbers or dates between others, a formula, and what they say. */
internal class CellLimitsPanel(
    context: Context,
    private val panels: PanelHost,
    private val edit: (EditorDocument.() -> EditorState) -> Unit
) : PanelBuilder<CellLimits>(context) {

    private var limits = CellLimits()
    // The list as it is typed: its values, or the cells that have them
    private var values = ""
    private var cells = ""

    fun show(current: CellLimits) {
        // Cells without the same limits get new ones
        limits = if (current.mixed) CellLimits() else current
        values = limits.values.joinToString("\n")
        cells = if (limits.type == Type.LIST && limits.values.isEmpty()) limits.value1.removePrefix("=") else ""
        open()
    }

    private fun open() {
        updaters.clear()
        lateinit var panel: PanelHost.Panel
        lateinit var typed: EditText
        lateinit var source: EditText
        lateinit var first: EditText
        lateinit var second: EditText
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(16), 0, dp(16), dp(24))
            scrollRow {
                for ((type, label) in TYPES) choice(context.getString(label), { it.type == type }) { change(limits.copy(type = type)) }
            }
            mainButton(Resources.string.editors_apply) {
                val result = result({ field, reason -> field.refuse(reason) }, typed, source, first, second) ?: return@mainButton
                panel.dismiss()
                edit { setLimits(result) }
            }
            typed = field(Resources.string.editors_limits_values, { values }, lines = 3) { values = it }
            source = field(Resources.string.editors_limits_cells, { cells }) { cells = it }
            row {
                val comparison = selector(Resources.string.editors_filter_rule_value, { context.getString(comparisonName(it.comparison)) }) { chooseComparison() }
                updaters += { (comparison.parent as LinearLayout).visibility = visible(it.type in COMPARED) }
            }
            first = field(Resources.string.editors_filter_rule_value, { it.value1 }) { limits = limits.copy(value1 = it) }
            second = field(Resources.string.editors_filter_rule_and, { it.value2 }) { limits = limits.copy(value2 = it) }
            val formula = field(Resources.string.editors_limits_formula, { it.value1 }) { limits = limits.copy(value1 = it) }
            updaters += {
                typed.showField(it.type == Type.LIST)
                source.showField(it.type == Type.LIST)
                first.showField(it.type in COMPARED)
                second.showField(it.type in COMPARED && it.comparison in RANGES)
                formula.showField(it.type == Type.CUSTOM)
            }
            val blank = switchRow(Resources.string.editors_limits_blank, { it.blank }) { limits = limits.copy(blank = it) }
            val prompt = field(Resources.string.editors_limits_prompt, { it.prompt.text }) { limits = limits.copy(prompt = limits.prompt.copy(text = it)) }
            val error = field(Resources.string.editors_limits_error, { it.error.text }) { limits = limits.copy(error = limits.error.copy(text = it)) }
            updaters += {
                blank.visibility = visible(it.type != Type.NONE)
                prompt.showField(it.type != Type.NONE)
                error.showField(it.type != Type.NONE)
            }
        }
        panel = panels.show(context.getString(Resources.string.editors_limits), content) {}
        updaters.forEach { it(limits) }
    }

    private fun visible(show: Boolean) = if (show) LinearLayout.VISIBLE else LinearLayout.GONE

    private fun change(changed: CellLimits) {
        limits = changed
        updaters.forEach { it(limits) }
    }

    // What the engine gets, or null after telling what is missing
    private fun result(refuse: (EditText, Int) -> Unit, typed: EditText, source: EditText, first: EditText, second: EditText): CellLimits? {
        when (limits.type) {
            Type.NONE -> return CellLimits()
            Type.LIST -> {
                val list = listValues(values)
                if (list.isNotEmpty()) return limits.copy(values = list, value1 = "", value2 = "")
                if (cells.isBlank()) refuse(typed, Resources.string.editors_limits_missing).also { return null }
                val range = listSource(cells) ?: refuse(source, Resources.string.editors_limits_wrong_cells).let { return null }
                return limits.copy(values = emptyList(), value1 = range, value2 = "")
            }
            Type.CUSTOM -> {
                val formula = limits.value1.trim()
                if (formula.isEmpty()) return null
                return limits.copy(value1 = if (formula.startsWith("=")) formula else "=$formula", value2 = "")
            }
            else -> {
                if (limits.value1.isBlank()) refuse(first, Resources.string.editors_limits_missing).also { return null }
                if (limits.comparison in RANGES && limits.value2.isBlank()) refuse(second, Resources.string.editors_limits_missing).also { return null }
                return limits
            }
        }
    }

    private fun chooseComparison() {
        val all = Comparison.entries.filter { it <= Comparison.NOT_BETWEEN }
        panels.choose(
            context.getString(Resources.string.editors_limits), all.map { context.getString(comparisonName(it)) }, all.indexOf(limits.comparison), onBack = ::open
        ) { limits = limits.copy(comparison = all[it]) }
    }

    private companion object {
        val TYPES = listOf(
            Type.NONE to Resources.string.editors_limits_none, Type.LIST to Resources.string.editors_limits_list,
            Type.WHOLE to Resources.string.editors_limits_whole, Type.DECIMAL to Resources.string.editors_limits_decimal,
            Type.DATE to Resources.string.editors_limits_date, Type.TIME to Resources.string.editors_limits_time,
            Type.LENGTH to Resources.string.editors_limits_length, Type.CUSTOM to Resources.string.editors_limits_custom
        )
        val COMPARED = setOf(Type.WHOLE, Type.DECIMAL, Type.DATE, Type.TIME, Type.LENGTH)
        val RANGES = setOf(Comparison.BETWEEN, Comparison.NOT_BETWEEN)
    }
}

/** What a comparison is called in the panels of spreadsheets. */
internal fun comparisonName(comparison: Comparison): Int = when (comparison) {
    Comparison.EQUALS -> Resources.string.editors_filter_rule_equals
    Comparison.NOT_EQUALS -> Resources.string.editors_filter_rule_not_equals
    Comparison.GREATER -> Resources.string.editors_filter_rule_greater
    Comparison.GREATER_OR_EQUAL -> Resources.string.editors_filter_rule_greater_equal
    Comparison.LESS -> Resources.string.editors_filter_rule_less
    Comparison.LESS_OR_EQUAL -> Resources.string.editors_filter_rule_less_equal
    Comparison.BETWEEN -> Resources.string.editors_filter_rule_between
    Comparison.NOT_BETWEEN -> Resources.string.editors_filter_rule_not_between
    Comparison.CONTAINS -> Resources.string.editors_filter_rule_contains
    Comparison.NOT_CONTAINS, Comparison.NOT_BEGINS, Comparison.NOT_ENDS -> Resources.string.editors_filter_rule_not_contains
    Comparison.BEGINS -> Resources.string.editors_filter_rule_begins
    Comparison.ENDS -> Resources.string.editors_filter_rule_ends
}
