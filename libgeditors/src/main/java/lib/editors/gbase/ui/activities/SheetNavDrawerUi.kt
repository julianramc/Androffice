package lib.editors.gbase.ui.activities

import android.app.Activity
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.widget.SwitchCompat
import kotlinx.coroutines.CoroutineScope
import lib.editors.base.engine.SelectionStats
import lib.editors.gbase.nav.SheetRow
import lib.editors.resources.R as Resources

/** Spreadsheets: the sheets, the cells with a name and the tables, and what checks the formulas. */
internal class SheetNavDrawerUi(activity: Activity, scope: CoroutineScope, private val host: Host) : NavDrawer<SheetNavDrawerUi.Contents>(
    activity, scope, Resources.string.editors_doc_navigation,
    listOf(Resources.string.editors_nav_sheets, Resources.string.editors_nav_names, Resources.string.editors_side_formulas)
) {

    /** [names] with their cells; [stats] of the [selected] cells, null for one alone. */
    data class Contents(
        val sheets: List<SheetRow>, val names: List<Pair<String, String>>, val showsFormulas: Boolean, val selected: String, val stats: SelectionStats?, val isEditing: Boolean
    )

    interface Host {
        suspend fun contents(): Contents?
        fun goToSheet(index: Int)
        /** A hidden one. */
        fun showSheet(index: Int)
        /** Renaming, moving, its colour, hiding and deleting. */
        fun showSheetMenu(anchor: View, index: Int)
        fun addSheet()
        fun goToName(name: String)
        fun removeName(name: String)
        fun nameCells()
        fun formatAsTable()
        fun setShowsFormulas(on: Boolean)
        fun recalculate()
        fun seekGoal()
        fun showFunctions()
        /** Null without an AI on the device. */
        val createFormula: (() -> Unit)?
        val analyze: (() -> Unit)?
    }

    override suspend fun load() = host.contents()

    override fun build(data: Contents) = when (tab) {
        0 -> sheets(data)
        1 -> names(data)
        else -> formulas(data)
    }

    private fun sheets(data: Contents) {
        for (sheet in data.sheets) card(sheet.isActive, {
            if (!sheet.isHidden) {
                close()
                host.goToSheet(sheet.index)
            } else if (data.isEditing) host.showSheet(sheet.index)
        }) {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56)
            val color = sheet.color.toIntOrNull(16)?.let { it or (0xFF shl 24) }
            addView(View(activity).apply { background = rounded(3, color ?: tint(0x30)) }, LinearLayout.LayoutParams(dp(6), dp(28)).apply { marginEnd = dp(12) })
            addView(LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                addView(text(sheet.name, 15f, bold = sheet.isActive))
                if (sheet.isHidden) addView(text(activity.getString(if (data.isEditing) Resources.string.editors_nav_sheet_hidden else Resources.string.editors_nav_sheet_hidden_only), 12f).apply { setTypeface(typeface, Typeface.ITALIC) })
                if (sheet.isHidden) alpha = 0.7f
            }, rest())
            if (data.isEditing && !sheet.isHidden) addView(iconButton(Resources.drawable.ic_editor_more, activity.getString(Resources.string.editors_nav_sheet_menu, sheet.name)) { host.showSheetMenu(it, sheet.index) })
        }
        if (data.isEditing) action(Resources.drawable.ic_editor_insert, Resources.string.editors_cells_add_sheet) { host.addSheet() }
    }

    private fun names(data: Contents) {
        if (data.isEditing) {
            list.addView(text(activity.getString(Resources.string.editors_nav_range, data.selected), 12f).apply { setPadding(dp(8), 0, dp(8), dp(4)) })
            action(Resources.drawable.ic_editor_name, Resources.string.editors_tool_name_cells) { host.nameCells() }
            action(Resources.drawable.ic_editor_table, Resources.string.editors_tool_format_as_table) {
                close()
                host.formatAsTable()
            }
        }
        if (data.names.isEmpty()) return message(Resources.string.editors_nav_names_none)
        for ((name, range) in data.names) row({
            close()
            host.goToName(name)
        }) {
            setPaddingRelative(dp(12), dp(4), 0, dp(4))
            addView(LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                addView(text(name, bold = true, lines = 1))
                addView(text(range.replace("$", ""), 12f, lines = 1))
            }, rest())
            if (data.isEditing) addView(iconButton(Resources.drawable.ic_editor_delete, activity.getString(Resources.string.editors_rules_delete, name)) { host.removeName(name) })
        }
    }

    private fun formulas(data: Contents) {
        list.addView(text(activity.getString(Resources.string.editors_nav_range, data.selected), bold = true).apply { setPadding(dp(8), dp(4), dp(8), dp(4)) })
        val stats = data.stats
        if (stats == null || stats.count == 0) {
            list.addView(text(activity.getString(Resources.string.editors_nav_range_none), 13f, lines = 4).apply { setPadding(dp(8), 0, dp(8), dp(8)) })
        } else {
            value(Resources.string.editors_stats_count, stats.count.toString())
            if (stats.numbers > 0) {
                value(Resources.string.editors_nav_numbers, stats.numbers.toString())
                value(Resources.string.editors_sum_sum, stats.sum)
                value(Resources.string.editors_sum_average, stats.average)
                value(Resources.string.editors_sum_min, stats.min)
                value(Resources.string.editors_sum_max, stats.max)
            }
            host.analyze?.let { analyze ->
                action(Resources.drawable.ic_editor_assistant, Resources.string.editors_ai_insights) {
                    close()
                    analyze()
                }
            }
        }
        if (!data.isEditing) return
        list.addView(SwitchCompat(activity).apply {
            setText(Resources.string.editors_tool_show_formulas)
            textSize = 14f
            setTextColor(textColor)
            minHeight = dp(48)
            setPaddingRelative(dp(8), 0, dp(8), 0)
            isChecked = data.showsFormulas
            setOnClickListener { host.setShowsFormulas(isChecked) }
        }, LinearLayout.LayoutParams(MATCH, WRAP))
        action(Resources.drawable.ic_editor_calculate, Resources.string.editors_tool_recalculate) { host.recalculate() }
        action(Resources.drawable.ic_editor_goal, Resources.string.editors_tool_goal_seek) {
            close()
            host.seekGoal()
        }
        action(Resources.drawable.ic_editor_function, Resources.string.editors_functions) {
            close()
            host.showFunctions()
        }
        host.createFormula?.let { create ->
            action(Resources.drawable.ic_editor_assistant, Resources.string.editors_ai_formula) {
                close()
                create()
            }
        }
    }

    private fun value(name: Int, value: String) = list.addView(LinearLayout(activity).apply {
        setPadding(dp(8), dp(4), dp(8), dp(4))
        addView(text(activity.getString(name), 13f, lines = 1), rest())
        addView(text(value, 14f, bold = true, color = accent, lines = 1).apply { fontFeatureSettings = "tnum" })
    }, LinearLayout.LayoutParams(MATCH, WRAP))
}
