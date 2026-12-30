package lib.editors.gbase.ui.activities

import android.content.Context
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import lib.editors.resources.R.string as Name

/** Asks which of the [columns] to sort by, one after the other, and gives them on: each column with whether it goes from high to low. */
internal class SortForm(private val context: Context, private val columns: List<String>, private val onSort: (List<Pair<Int, Boolean>>) -> Unit) {

    private val density = context.resources.displayMetrics.density

    private class Level(val column: Spinner, val descending: CheckBox)

    fun show() {
        val levels = mutableListOf<Level>()
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(24), dp(8), dp(24), dp(8))
        }
        repeat(minOf(LEVELS, columns.size)) { index -> levels += content.level(index) }
        EditorDialog(context)
            .setTitle(Name.editors_tool_sort_by)
            .setView(ScrollView(context).apply { addView(content) })
            .setPositiveButton(android.R.string.ok) { _, _ ->
                // The first one has a column always; none in the others
                val chosen = levels.mapIndexedNotNull { index, level ->
                    val column = level.column.selectedItemPosition - if (index == 0) 0 else 1
                    if (column < 0) null else column to level.descending.isChecked
                }
                onSort(chosen.distinctBy { it.first })
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun LinearLayout.level(index: Int): Level {
        addView(TextView(context).apply {
            setText(if (index == 0) Name.editors_tool_sort_first else Name.editors_tool_sort_then)
            setPaddingRelative(0, dp(10), 0, 0)
        })
        val names = if (index == 0) columns else listOf(context.getString(Name.editors_tool_sort_none)) + columns
        val spinner = Spinner(context).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_item, names).apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
            minimumHeight = dp(48)
        }
        addView(spinner, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val descending = CheckBox(context).apply {
            setText(Name.editors_tool_sort_descending)
            minHeight = dp(48)
        }
        addView(descending)
        if (index > 0) {
            descending.isEnabled = false
            spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    descending.isEnabled = position > 0
                }

                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
        }
        return Level(spinner, descending)
    }

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        const val LEVELS = 3
    }
}
