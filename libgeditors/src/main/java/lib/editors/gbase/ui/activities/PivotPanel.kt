package lib.editors.gbase.ui.activities

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorState
import lib.editors.base.engine.PivotData
import lib.editors.base.engine.PivotFunction
import lib.editors.gbase.sheet.PivotDraft
import lib.editors.gbase.sheet.PivotPlace
import lib.editors.resources.R as Resources

/**
 * A pivot table's fields, each with the place it has: a new one is made with a button, one that
 * exists changes at once.
 */
internal class PivotPanel(
    context: Context,
    private val panels: PanelHost,
    private val edit: (EditorDocument.() -> EditorState) -> Unit
) : PanelBuilder<PivotDraft>(context) {

    private var data = PivotData("", emptyList())
    private var draft = PivotDraft.begin(listOf(PivotData.Field("")))
    // The name of the sheet for a new one; null for one that exists
    private var newSheet: String? = null

    /** A new pivot table of [source] on the sheet [sheetName]. */
    fun create(source: PivotData, sheetName: String) {
        data = source
        draft = PivotDraft.begin(source.fields)
        newSheet = sheetName
        open()
    }

    /** The pivot table the active cell is in. */
    fun change(existing: PivotData) {
        data = existing
        draft = PivotDraft.of(existing.layout ?: return)
        newSheet = null
        open()
    }

    private fun open() {
        updaters.clear()
        lateinit var panel: PanelHost.Panel
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(16), 0, dp(16), dp(24))
            addView(TextView(context).apply { setText(Resources.string.editors_pivot_help) })
            newSheet?.let { name ->
                val create = mainButton(Resources.string.editors_pivot_create) {
                    panel.dismiss()
                    val layout = draft.layout(data.fields, ::valueName)
                    edit { insertPivot(data.range, name, layout) }
                }
                updaters += { create.isEnabled = it.isComplete }
            }
            data.fields.forEachIndexed { index, field ->
                row {
                    addView(TextView(context).apply {
                        text = field.name
                        textSize = 15f
                        maxLines = 2
                        gravity = Gravity.CENTER_VERTICAL
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
                    selector(Resources.string.editors_pivot, { placeName(it.place(index)) }) { choosePlace(index) }.let { selector ->
                        updaters += { selector.contentDescription = field.name + ", " + selector.text }
                    }
                }
            }
            if (newSheet == null) button(context.getString(Resources.string.editors_pivot_refresh)) { edit { refreshPivots() } }
        }
        panel = panels.show(context.getString(Resources.string.editors_pivot_of, data.range.substringAfterLast('!').replace("$", "")), content, modal = false) {}
        updaters.forEach { it(draft) }
    }

    private fun choosePlace(field: Int) {
        panels.choose(
            data.fields[field].name, PLACES.map(::placeName), PLACES.indexOf(draft.place(field)), onBack = ::open
        ) { chosen ->
            val changed = draft.put(field, PLACES[chosen])
            if (newSheet == null) {
                if (!changed.isComplete) return@choose toast(Resources.string.editors_pivot_no_values)
                val layout = changed.layout(data.fields, ::valueName)
                draft = PivotDraft.of(layout)
                edit { setPivot(layout) }
            } else {
                draft = changed
            }
        }
    }

    private fun toast(text: Int) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    private fun placeName(place: PivotPlace): String = context.getString(
        when (place) {
            PivotPlace.None -> Resources.string.editors_pivot_none
            PivotPlace.Rows -> Resources.string.editors_pivot_rows
            PivotPlace.Columns -> Resources.string.editors_pivot_columns
            PivotPlace.Filters -> Resources.string.editors_pivot_filters
            is PivotPlace.Values -> functionName(place.function)
        }
    )

    private fun valueName(function: PivotFunction, field: String) =
        context.getString(Resources.string.editors_pivot_value_of, context.getString(functionName(function)), field)

    private companion object {
        val PLACES = listOf(PivotPlace.None, PivotPlace.Rows, PivotPlace.Columns, PivotPlace.Filters) + PivotFunction.entries.map { PivotPlace.Values(it) }

        fun functionName(function: PivotFunction): Int = when (function) {
            PivotFunction.SUM -> Resources.string.editors_pivot_sum
            PivotFunction.COUNT -> Resources.string.editors_pivot_count
            PivotFunction.AVERAGE -> Resources.string.editors_pivot_average
            PivotFunction.MAX -> Resources.string.editors_pivot_max
            PivotFunction.MIN -> Resources.string.editors_pivot_min
            PivotFunction.PRODUCT -> Resources.string.editors_pivot_product
            PivotFunction.COUNT_NUMBERS -> Resources.string.editors_pivot_count_numbers
            PivotFunction.DEVIATION -> Resources.string.editors_pivot_deviation
            PivotFunction.VARIANCE -> Resources.string.editors_pivot_variance
        }
    }
}
