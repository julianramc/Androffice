package lib.editors.gbase.ui.activities

import android.content.Context
import android.text.InputType
import android.view.Gravity
import android.view.WindowManager
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import lib.editors.base.engine.SlideFooter
import lib.editors.gbase.tools.SheetGoal
import lib.editors.gbase.ui.clipboard.EditorClipboard
import lib.editors.resources.R.string as Name

/** What the tools at the side ask before they do something ([EditorTools]). */
internal class ToolDialogs(private val context: Context, private val host: EditorTools.Host) {

    private val density = context.resources.displayMetrics.density

    fun toast(text: Int) = toast(context.getString(text))

    private fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    private fun text(name: Int, vararg values: Any) = context.getString(name, *values)

    // ---------------------------------------------------------------------------------
    // Forms: fields and boxes to tick under a title

    private inner class Form {
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(24), dp(8), dp(24), dp(8))
        }
        var first: EditText? = null

        fun field(name: Int?, content: String = "", hint: Int? = null, lines: Int = 1, type: Int = InputType.TYPE_CLASS_TEXT): EditText {
            if (name != null) column.addView(TextView(context).apply {
                setText(name)
                setPaddingRelative(0, dp(10), 0, 0)
            })
            return EditText(context).apply {
                inputType = if (lines > 1) type or InputType.TYPE_TEXT_FLAG_MULTI_LINE else type
                if (lines > 1) {
                    minLines = lines
                    gravity = Gravity.TOP
                } else {
                    isSingleLine = true
                }
                setText(content)
                setSelection(length())
                if (hint != null) setHint(hint)
                if (name != null) contentDescription = context.getString(name)
                column.addView(this, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                if (first == null) first = this
            }
        }

        fun box(name: Int, checked: Boolean): CheckBox = CheckBox(context).apply {
            setText(name)
            isChecked = checked
            minHeight = dp(48)
            column.addView(this)
        }
    }

    private fun form(title: Int, positive: Int = android.R.string.ok, second: Pair<Int, () -> Unit>? = null, keyboard: Boolean = true, fill: Form.() -> Unit, onDone: () -> Unit): AlertDialog {
        val form = Form().apply(fill)
        val dialog = EditorDialog(context)
            .setTitle(title)
            .setView(ScrollView(context).apply { addView(form.column) })
            .setPositiveButton(positive) { _, _ -> onDone() }
            .setNegativeButton(android.R.string.cancel, null)
            .apply { if (second != null) setNeutralButton(second.first) { _, _ -> second.second() } }
            .create()
        val field = form.first
        if (field != null && keyboard) {
            dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        dialog.show()
        if (keyboard) field?.requestFocus()
        return dialog
    }

    /** One line of text. */
    fun ask(title: Int, hint: Int, content: String = "", onText: (String) -> Unit) {
        lateinit var field: EditText
        form(title, fill = { field = field(null, content, hint).apply { selectAll() } }) { onText(field.text.toString()) }
    }

    private fun choose(title: Int, options: List<String>, onChoose: (Int) -> Unit) = host.panels.choose(text(title), options, -1, onChoose = onChoose)

    private fun confirm(question: String, onYes: () -> Unit) {
        EditorDialog(context).setMessage(question)
            .setPositiveButton(Name.editors_delete) { _, _ -> onYes() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // ---------------------------------------------------------------------------------
    // Text documents

    fun textToTable() {
        if (host.state?.selection.isNullOrEmpty()) return toast(Name.editors_tool_text_to_table_none)
        val separators = listOf(null, "tab", "comma", "semicolon")
        val names = listOf(Name.editors_tool_apart_auto, Name.editors_text_delimiter_tab, Name.editors_text_delimiter_comma, Name.editors_text_delimiter_semicolon)
        choose(Name.editors_tool_text_to_table, names.map { text(it) }) { index ->
            host.asking("textToTable", separators[index]) { done -> if (done != true) toast(Name.editors_tool_text_to_table_none) }
        }
    }

    fun crossReference() = host.read({ headings() }) { headings ->
        if (headings.isNullOrEmpty()) return@read toast(Name.editors_tool_cross_reference_none)
        choose(Name.editors_tool_cross_reference, headings) { heading ->
            val what = listOf(Name.editors_tool_cross_reference_text to "text", Name.editors_tool_cross_reference_page to "page")
            choose(Name.editors_tool_cross_reference, what.map { text(it.first) }) { index -> host.edit { runTool("crossReference", heading, what[index].second) } }
        }
    }

    fun dropDown() {
        lateinit var field: EditText
        form(Name.editors_tool_drop_down, fill = { field = field(Name.editors_tool_drop_down_choices, lines = 4) }) {
            val choices = field.text.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            if (choices.isNotEmpty()) host.edit { runTool("dropDown", choices) }
        }
    }

    fun splitCells() {
        lateinit var columns: EditText
        lateinit var rows: EditText
        form(Name.editors_doc_split_cell, fill = {
            columns = field(Name.editors_tool_split_columns, "2", type = InputType.TYPE_CLASS_NUMBER)
            rows = field(Name.editors_tool_split_rows, "1", type = InputType.TYPE_CLASS_NUMBER)
        }) {
            val across = columns.text.toString().toIntOrNull()?.coerceIn(1, MAX_SPLIT) ?: 1
            val down = rows.text.toString().toIntOrNull()?.coerceIn(1, MAX_SPLIT) ?: 1
            if (across > 1 || down > 1) host.edit { splitTableCells(across, down) }
        }
    }

    fun editProperties() = host.read({ properties() }) { properties ->
        if (properties == null) return@read
        val names = listOf(
            "title" to Name.editors_tool_property_title, "subject" to Name.editors_tool_property_subject, "creator" to Name.editors_tool_property_creator,
            "keywords" to Name.editors_tool_property_keywords, "category" to Name.editors_tool_property_category, "description" to Name.editors_tool_property_description
        )
        val fields = mutableMapOf<String, EditText>()
        form(Name.editors_tool_properties, keyboard = false, fill = { for ((key, name) in names) fields[key] = field(name, properties[key].orEmpty()) }) {
            host.edit { runTool("setProperties", fields.mapValues { it.value.text.toString().trim() }) }
        }
    }

    // ---------------------------------------------------------------------------------
    // Presentations

    fun slideFooter() = host.read({ slideFooter() }) { current ->
        if (current == null) return@read
        lateinit var read: () -> SlideFooter
        fun put(all: Boolean) = host.edit { runTool("slideFooter", read().toMap(), all) }
        form(
            Name.editors_tool_slide_foot, positive = Name.editors_tool_make_all_same, second = Name.editors_tool_slide_this to { put(all = false) }, keyboard = false,
            fill = {
                val number = box(Name.editors_tool_slide_number, current.number)
                val date = box(Name.editors_tool_slide_date, current.date)
                val words = field(Name.editors_tool_slide_text, current.text)
                val titles = box(Name.editors_tool_slide_foot_titles, current.onTitle)
                read = { SlideFooter(number.isChecked, date.isChecked, words.text.toString().trim(), titles.isChecked) }
            }
        ) { put(all = true) }
    }

    // ---------------------------------------------------------------------------------
    // PDFs

    fun deletePage(pdf: EditorTools.PdfHost) {
        host.read({ pageCount }) { count ->
            if ((count ?: 0) < 2) return@read toast(Name.editors_tool_page_delete_last)
            confirm(text(Name.editors_tool_page_delete_ask, pdf.page + 1)) { pdf.changePages { page -> deletePage(page) } }
        }
    }

    // ---------------------------------------------------------------------------------
    // Spreadsheets

    fun goToCell() = ask(Name.editors_tool_go_to_cell, Name.editors_tool_go_to_cell_hint) { typed ->
        if (typed.isNotBlank()) host.asking("goTo", typed.trim()) { found -> if (found != true) toast(Name.editors_tool_go_to_cell_none) }
    }

    private fun names(title: Int, onName: (String) -> Unit) = host.read({ cellNames() }) { names ->
        if (names.isNullOrEmpty()) return@read toast(Name.editors_tool_names_none)
        choose(title, names.map { (name, range) -> "$name   ${range.replace("$", "")}" }) { index -> onName(names[index].first) }
    }

    fun chooseName() = names(Name.editors_tool_names) { name -> host.edit { runTool("goTo", name) } }

    fun removeName() = names(Name.editors_tool_name_remove) { name -> host.edit { runTool("removeName", name) } }

    fun nameCells() = ask(Name.editors_tool_name_cells, Name.editors_tool_name_cells_hint) { typed ->
        // Spaces as Excel's users write them
        val name = typed.trim().replace(' ', '_')
        if (name.isNotEmpty()) host.asking("nameCells", name) { done -> if (done != true) toast(Name.editors_tool_name_taken) }
    }

    fun seekGoal(cell: String) {
        lateinit var formula: EditText
        lateinit var value: EditText
        lateinit var changing: EditText
        form(Name.editors_tool_goal_seek, fill = {
            formula = field(Name.editors_tool_goal_formula, cell)
            value = field(Name.editors_tool_goal_value, type = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED)
            changing = field(Name.editors_tool_goal_changing)
            first = value
        }) {
            val goal = SheetGoal.of(formula.text.toString(), value.text.toString(), changing.text.toString()) ?: return@form toast(Name.editors_tool_goal_not_found)
            host.asking("goalSeek", goal.formula, goal.value, goal.changing) { result ->
                val found = result as? org.json.JSONObject
                toast(
                    if (found?.optBoolean("found") == true) text(Name.editors_tool_goal_found, goal.changing, found.optString("value"))
                    else text(Name.editors_tool_goal_not_found)
                )
            }
        }
    }

    /** The first column to sort by, then others, each from low to high or the other way. */
    fun sortBySeveral() = host.read({ sortColumns() }) { columns ->
        if (columns.isNullOrEmpty()) return@read toast(Name.editors_tool_sort_nothing)
        SortForm(context, columns) { levels ->
            host.asking("sortBy", levels.map { mapOf("column" to it.first, "descending" to it.second) }) { done ->
                if (done != true) toast(Name.editors_tool_sort_nothing)
            }
        }.show()
    }

    fun foldGroups(fold: Boolean) = host.asking("foldGroups", fold) { done -> if (done != true) toast(Name.editors_tool_groups_none) }

    fun removeDuplicates() = host.asking("removeDuplicates") { count ->
        when (val removed = (count as? Number)?.toInt() ?: -1) {
            -1 -> toast(Name.editors_tool_duplicates_nothing)
            0 -> toast(Name.editors_tool_duplicates_none)
            else -> toast(context.resources.getQuantityString(lib.editors.resources.R.plurals.editors_tool_duplicates_removed, removed, removed))
        }
    }

    fun textToColumns() {
        val sheet = host.state?.sheet ?: return
        if (sheet.c1 != sheet.c2) return toast(Name.editors_tool_text_to_columns_one)
        val separators = listOf("comma", "semicolon", "space", "tab")
        val names = listOf(Name.editors_text_delimiter_comma, Name.editors_text_delimiter_semicolon, Name.editors_text_delimiter_space, Name.editors_text_delimiter_tab)
        choose(Name.editors_tool_text_to_columns, names.map { text(it) }) { index ->
            host.asking("textToColumns", separators[index]) { done -> if (done != true) toast(Name.editors_tool_text_to_columns_one) }
        }
    }

    fun formatAsTable() = host.colors.load { colors ->
        SheetTableStyles(context, host.panels, colors).show(host.states.table?.style) { style -> host.edit { runTool("formatAsTable", style) } }
    }

    /** Of what was copied here, only [what]. */
    fun pasteSpecial(what: String) {
        val internal = EditorClipboard.get(context)?.copy?.internal
        if (internal.isNullOrEmpty()) return toast(Name.editors_tool_paste_nothing)
        host.edit { runTool("pasteSpecial", internal, what) }
    }

    fun chooseNumberFormat(current: String) {
        val formats = listOf("0", "0.00", "#,##0", "#,##0.00", "0%", "0.00%", "\"$\"#,##0", "\"$\"#,##0.00", "[$€-2] #,##0.00", "0.00E+00", "# ?/?", "dd/mm/yyyy", "d mmm yyyy", "dddd, d mmmm yyyy", "hh:mm", "[h]:mm:ss", "@")
        host.panels.choose(text(Name.editors_cells_number_format), formats, formats.indexOf(current)) { index -> host.edit { runTool("numberFormat", formats[index]) } }
    }

    fun toggleGridlines() = host.read({ sheetSetup().gridlines }) { shown -> if (shown != null) host.edit { setGridlines(!shown) } }

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        const val MAX_SPLIT = 20
    }
}
