package lib.editors.gbase.ui.activities

import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.editors.base.engine.ColumnFilter
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorEngine
import lib.editors.base.engine.EditorState
import lib.editors.base.engine.FilterCondition
import lib.editors.base.engine.FilterState
import lib.editors.base.engine.SheetState
import lib.editors.gbase.R
import lib.editors.gbase.sheet.FilterRule
import lib.editors.gbase.tools.FilterChoice
import lib.editors.resources.R as Resources

/**
 * Spreadsheets: sums of the numbers next to a cell, sorting and filters (the toolbar's Σ and funnel,
 * the headings' arrows), and what else is done with a table's data: formats by value, lists and
 * limits, pivot tables, small charts.
 */
internal class DataUi(
    private val context: Context,
    private val scope: CoroutineScope,
    private val document: () -> EditorDocument?,
    private val panels: PanelHost,
    private val showFunctions: () -> Unit,
    /** Enters what is being typed first. */
    private val edit: (EditorDocument.() -> EditorState) -> Unit
) {

    /** The sheet as it is now. */
    private var sheet: SheetState? = null

    val filters get() = sheet?.filters ?: FilterState()

    /** The active cell is in a pivot table. */
    val inPivot get() = sheet?.inPivot == true

    private val limits by lazy { CellLimitsPanel(context, panels, edit) }
    private val rules by lazy { CellRulesPanel(context, scope, document, panels, edit) }
    private val pivots by lazy { PivotPanel(context, panels, edit) }

    fun update(state: SheetState) {
        val previous = sheet
        sheet = state
        if (previous != null && (previous.name != state.name || previous.active != state.active || !previous.selectsAs(state))) rules.onSelection()
    }

    private fun SheetState.selectsAs(other: SheetState) = c1 == other.c1 && r1 == other.r1 && c2 == other.c2 && r2 == other.r2

    fun showSumMenu(anchor: View) = menu(anchor, ::fillSumMenu)

    fun showDataMenu(anchor: View) = menu(anchor, ::fillDataMenu)

    fun fillSumMenu(menu: Menu) = with(Items(menu)) {
        item(Resources.string.editors_sum_sum) { edit { insertSum("SUM") } }
        item(Resources.string.editors_sum_average) { edit { insertSum("AVERAGE") } }
        item(Resources.string.editors_sum_count) { edit { insertSum("COUNT") } }
        item(Resources.string.editors_sum_max) { edit { insertSum("MAX") } }
        item(Resources.string.editors_sum_min) { edit { insertSum("MIN") } }
        item(Resources.string.editors_functions) { showFunctions() }
    }

    /** The rows around the active cell, by its column. */
    fun sort(descending: Boolean) = edit { sortRows(descending) }

    fun fillDataMenu(menu: Menu) = with(Items(menu)) {
        item(Resources.string.editors_data_ascending) { edit { sortRows(descending = false) } }
        item(Resources.string.editors_data_descending) { edit { sortRows(descending = true) } }
        if (filters.here) item(Resources.string.editors_filter_column) { showFilter() }
        if (filters.active) item(Resources.string.editors_filter_clear) { edit { clearFilters() } }
        val hasFilter = filters.here || filters.ranges.isNotEmpty()
        item(if (hasFilter) Resources.string.editors_filter_remove else Resources.string.editors_filter_add) { edit { toggleFilter() } }
        item(Resources.string.editors_rules) { showRules() }
        item(Resources.string.editors_limits_menu) { showLimits() }
        item(Resources.string.editors_pivot) { showPivot() }
        if (inPivot) item(Resources.string.editors_pivot_refresh) { edit { refreshPivots() } }
        item(Resources.string.editors_sparklines) { chooseSparklines() }
    }

    /** Formats by value. */
    fun showRules() = rules.show()

    /** What the cells take: a list to choose from, or limits. */
    fun showLimits() = read({ limits() }) { limits.show(it) }

    /** The pivot table at the cursor, or a new one of the table around it. */
    fun showPivot() {
        if (inPivot) return read({ pivot() }) { existing -> existing?.let { pivots.change(it) } }
        read({ pivotSource() }) { source ->
            if (source.fields.isEmpty()) return@read toast(Resources.string.editors_pivot_no_data)
            val taken = sheet?.sheets.orEmpty().map { it.name }
            val name = generateSequence(1) { it + 1 }.map { context.getString(Resources.string.editors_pivot_sheet, it) }.first { it !in taken }
            pivots.create(source, name)
        }
    }

    fun chooseSparklines() = read({ hasSparklines() }) { there ->
        val types = listOf("line", "column", "winLoss")
        val names = listOf(Resources.string.editors_sparklines_line, Resources.string.editors_sparklines_column, Resources.string.editors_sparklines_win_loss) +
            if (there) listOf(Resources.string.editors_sparklines_remove) else emptyList()
        panels.choose(context.getString(Resources.string.editors_sparklines), names.map { context.getString(it) }, -1) { index ->
            edit { types.getOrNull(index)?.let { addSparklines(it) } ?: removeSparklines() }
        }
    }

    /** The list of the active cell, to choose its value from. */
    fun showChoices() = read({ cellChoices() }) { choices ->
        val hint = if (choices.size > SEARCH_FROM) context.getString(Resources.string.editors_filter_search) else null
        panels.choose(context.getString(Resources.string.editors_choices), choices, choices.indexOf(sheet?.text), searchHint = hint) { index ->
            edit { setCellText(choices[index]) }
        }
    }

    // What the engine says, after the commands sent before
    private fun <T> read(what: EditorDocument.() -> T, onRead: (T) -> Unit) {
        val document = document() ?: return
        scope.launch {
            val result = withContext(EditorEngine.dispatcher) { runCatching { document.what() } }
            result.onSuccess(onRead)
        }
    }

    private fun toast(text: Int) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    /** The filter of the active cell's column, with a new one on the table around it if there is none. */
    fun filterHere() {
        if (!filters.here) edit { toggleFilter() }
        showFilter()
    }

    /** The values of the active cell's column, to choose whose rows show. */
    fun showFilter() {
        scope.launch {
            val filter = withContext(EditorEngine.dispatcher) { runCatching { document()?.columnFilter() }.getOrNull() } ?: return@launch
            showFilter(filter)
        }
    }

    private fun showFilter(filter: ColumnFilter) {
        lateinit var panel: PanelHost.Panel
        val choice = FilterChoice(filter.values)
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val apply = Button(context, null, 0, R.style.EditorMainButton).apply {
            setText(Resources.string.editors_filter_apply)
            setOnClickListener {
                panel.dismiss()
                val everything = choice.result().all { it }
                edit { setColumnFilter(if (everything) choice.result().map { true } else choice.result()) }
            }
        }
        fun box(text: String, onToggle: () -> Unit) = CheckBox(context).apply {
            this.text = text
            textSize = 16f
            minHeight = dp(48)
            setOnClickListener { onToggle() }
        }

        lateinit var update: () -> Unit
        val all = box(context.getString(Resources.string.editors_filter_all)) {
            choice.chooseAll(choice.all != true)
            update()
        }
        // Long lists: the first ones, the search finds the others
        val boxes = filter.values.indices.take(MAX_VALUES).associateWith { index ->
            box(filter.values[index].text.ifEmpty { context.getString(Resources.string.editors_filter_empty) }) {
                choice.toggle(index)
                update()
            }
        }.toMutableMap()
        update = {
            all.isChecked = choice.all == true
            all.isVisible = choice.visible.isNotEmpty()
            val visible = choice.visible.take(MAX_VALUES).toSet()
            for (index in visible) {
                if (index !in boxes) {
                    boxes[index] = box(filter.values[index].text) {
                        choice.toggle(index)
                        update()
                    }.also { list.addView(it) }
                }
            }
            for ((index, view) in boxes) {
                view.isVisible = index in visible
                view.isChecked = choice.isShown(index)
            }
            apply.isEnabled = choice.canApply
        }
        list.addView(all)
        boxes.values.forEach { list.addView(it) }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(16), dp(8), dp(16), dp(16))
            if (filter.values.size > SEARCH_FROM) addView(EditText(context).apply {
                setHint(Resources.string.editors_filter_search)
                isSingleLine = true
                setCompoundDrawablesRelativeWithIntrinsicBounds(ContextCompat.getDrawable(context, Resources.drawable.ic_editor_search), null, null, null)
                compoundDrawablePadding = dp(8)
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                    override fun afterTextChanged(text: Editable?) {
                        choice.search(text.toString())
                        update()
                    }
                })
            })
            addView(conditionRow(filter), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            // Above the values: always in reach
            addView(apply, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(list)
        }
        update()
        panel = panels.show(context.getString(Resources.string.editors_filter_of, filter.name), content) {}
    }

    // ---------------------------------------------------------------------------------
    // By condition

    private fun conditionRow(filter: ColumnFilter) = TextView(context).apply {
        setText(Resources.string.editors_filter_condition)
        textSize = 16f
        gravity = Gravity.CENTER_VERTICAL
        minHeight = dp(48)
        setCompoundDrawablesRelativeWithIntrinsicBounds(
            ContextCompat.getDrawable(context, Resources.drawable.ic_editor_filter), null, ContextCompat.getDrawable(context, Resources.drawable.ic_editor_chevron_right), null
        )
        compoundDrawablePadding = dp(8)
        setBackgroundResource(R.drawable.editor_tool_background)
        setOnClickListener { read({ filterCondition() }) { condition -> condition?.let { chooseCondition(filter, it) } } }
    }

    private fun chooseCondition(filter: ColumnFilter, condition: FilterCondition) {
        val rules = FilterRule.of(condition.kind)
        val current = FilterRule.of(condition)
        val names = rules.map { ruleName(it, condition.kind) }
        panels.choose(context.getString(Resources.string.editors_filter_of, filter.name), names, rules.indexOf(current?.first)) { index ->
            val rule = rules[index]
            val before = current?.takeIf { it.first == rule }
            if (rule.values == 0) rule.condition(condition.kind, "", "")?.let { edit { setFilterCondition(it) } }
            else askValues(rule, condition.kind, names[index], before?.second.orEmpty(), before?.third.orEmpty())
        }
    }

    private fun askValues(rule: FilterRule, kind: FilterCondition.Kind, name: String, first: String, second: String) {
        lateinit var dialog: AlertDialog
        val fields = (0 until rule.values).map { index ->
            EditText(context).apply {
                isSingleLine = true
                setText(if (index == 0) first else second)
                setHint(
                    when {
                        index > 0 -> Resources.string.editors_filter_rule_and
                        rule == FilterRule.TOP || rule == FilterRule.BOTTOM -> Resources.string.editors_filter_rule_count
                        else -> Resources.string.editors_filter_rule_value
                    }
                )
            }
        }
        fun condition() = rule.condition(kind, fields[0].text.toString(), fields.getOrNull(1)?.text?.toString().orEmpty())
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(20), 0, dp(20), 0)
            fields.forEach { addView(it) }
        }
        dialog = EditorDialog(context).setTitle(name).setView(body)
            .setPositiveButton(Resources.string.editors_filter_apply) { _, _ -> condition()?.let { edit { setFilterCondition(it) } } }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        val ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        ok.isEnabled = condition() != null
        fields.forEach { field -> field.doAfterTextChanged { ok.isEnabled = condition() != null } }
        fields[0].requestFocus()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
    }

    private fun ruleName(rule: FilterRule, kind: FilterCondition.Kind): String = context.getString(
        when (rule) {
            FilterRule.EQUALS -> Resources.string.editors_filter_rule_equals
            FilterRule.NOT_EQUALS -> Resources.string.editors_filter_rule_not_equals
            FilterRule.CONTAINS -> Resources.string.editors_filter_rule_contains
            FilterRule.NOT_CONTAINS -> Resources.string.editors_filter_rule_not_contains
            FilterRule.BEGINS -> Resources.string.editors_filter_rule_begins
            FilterRule.ENDS -> Resources.string.editors_filter_rule_ends
            FilterRule.GREATER -> if (kind == FilterCondition.Kind.DATE) Resources.string.editors_filter_rule_after else Resources.string.editors_filter_rule_greater
            FilterRule.GREATER_OR_EQUAL -> Resources.string.editors_filter_rule_greater_equal
            FilterRule.LESS -> if (kind == FilterCondition.Kind.DATE) Resources.string.editors_filter_rule_before else Resources.string.editors_filter_rule_less
            FilterRule.LESS_OR_EQUAL -> Resources.string.editors_filter_rule_less_equal
            FilterRule.BETWEEN -> Resources.string.editors_filter_rule_between
            FilterRule.TOP -> Resources.string.editors_filter_rule_top
            FilterRule.BOTTOM -> Resources.string.editors_filter_rule_bottom
            FilterRule.ABOVE_AVERAGE -> Resources.string.editors_filter_rule_above
            FilterRule.BELOW_AVERAGE -> Resources.string.editors_filter_rule_below
            FilterRule.TODAY -> Resources.string.editors_filter_rule_today
            FilterRule.YESTERDAY -> Resources.string.editors_filter_rule_yesterday
            FilterRule.TOMORROW -> Resources.string.editors_filter_rule_tomorrow
            FilterRule.THIS_WEEK -> Resources.string.editors_filter_rule_this_week
            FilterRule.LAST_WEEK -> Resources.string.editors_filter_rule_last_week
            FilterRule.THIS_MONTH -> Resources.string.editors_filter_rule_this_month
            FilterRule.LAST_MONTH -> Resources.string.editors_filter_rule_last_month
            FilterRule.THIS_QUARTER -> Resources.string.editors_filter_rule_this_quarter
            FilterRule.THIS_YEAR -> Resources.string.editors_filter_rule_this_year
            FilterRule.LAST_YEAR -> Resources.string.editors_filter_rule_last_year
        }
    )

    private inner class Items(val menu: Menu) {
        fun item(label: Int, action: () -> Unit) {
            menu.item(context.getString(label), action = action)
        }
    }

    private fun menu(anchor: View, fill: (Menu) -> Unit) = PopupMenu(context, anchor).apply { fill(menu) }.show()

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()

    private companion object {
        const val MAX_VALUES = 200
        const val SEARCH_FROM = 8
    }
}
