package lib.editors.gbase.ui.activities

import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.editors.base.engine.ColumnFilter
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorEngine
import lib.editors.base.engine.EditorState
import lib.editors.base.engine.FilterState
import lib.editors.gbase.R
import lib.editors.gbase.tools.FilterChoice
import lib.editors.resources.R as Resources

/** Spreadsheets: sums of the numbers next to a cell, sorting and filters (the toolbar's Σ and funnel, the headings' arrows). */
internal class DataUi(
    private val context: Context,
    private val scope: CoroutineScope,
    private val document: () -> EditorDocument?,
    private val panels: PanelHost,
    /** Enters what is being typed first. */
    private val edit: (EditorDocument.() -> EditorState) -> Unit
) {

    var filters = FilterState()

    fun showSumMenu(anchor: View) = menu(anchor, ::fillSumMenu)

    fun showDataMenu(anchor: View) = menu(anchor, ::fillDataMenu)

    fun fillSumMenu(menu: Menu) = with(Items(menu)) {
        item(Resources.string.editors_sum_sum) { edit { insertSum("SUM") } }
        item(Resources.string.editors_sum_average) { edit { insertSum("AVERAGE") } }
        item(Resources.string.editors_sum_count) { edit { insertSum("COUNT") } }
        item(Resources.string.editors_sum_max) { edit { insertSum("MAX") } }
        item(Resources.string.editors_sum_min) { edit { insertSum("MIN") } }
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
    }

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
            // Above the values: always in reach
            addView(apply, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(list)
        }
        update()
        panel = panels.show(context.getString(Resources.string.editors_filter_of, filter.name), content) {}
    }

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
