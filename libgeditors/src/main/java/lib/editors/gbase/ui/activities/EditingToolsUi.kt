package lib.editors.gbase.ui.activities

import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorEngine
import lib.editors.base.engine.EditorState
import lib.editors.base.engine.LinkPlace
import lib.editors.base.engine.LinkTarget
import lib.editors.base.engine.TextCase
import lib.editors.gbase.R
import lib.editors.gbase.tools.LinkAddress
import lib.editors.gbase.tools.Symbols
import lib.editors.gbase.ui.views.CellGrid
import java.text.DateFormat
import java.util.Date
import lib.editors.resources.R as Resources

/**
 * What every editor writes with: links, equations, symbols, the date, captions, the format
 * brush, pasting without format and upper and lower case. In the "Insert" menu, the menu of the
 * selection and, for the brush, the toolbar.
 */
internal class EditingToolsUi(
    private val activity: AppCompatActivity,
    private val scope: CoroutineScope,
    private val document: () -> EditorDocument?,
    private val panels: PanelHost,
    private val kind: Kind,
    private val edit: (EditorDocument.() -> EditorState) -> Unit,
    /** Types text at the cursor, or into the active cell. */
    private val type: (String) -> Unit,
    /** The toolbar's brush. */
    private val brush: View
) {

    enum class Kind { DOCUMENT, PRESENTATION, SPREADSHEET }

    private val density = activity.resources.displayMetrics.density
    private val preferences by lazy { activity.getSharedPreferences(PREFERENCES, android.content.Context.MODE_PRIVATE) }
    private val equationUi by lazy { EquationUi(activity, panels, edit) }

    // What the brush does with what is selected next: gives it the copied format, once or until
    // it is tapped again
    private enum class Brush { OFF, ONCE, KEEPS }

    private var painting = Brush.OFF
        set(value) {
            field = value
            brush.isSelected = value != Brush.OFF
        }

    /** There is a format to give with [pasteFormat]. */
    var formatCopied = false
        private set

    init {
        Accessibility.toggle(brush)
        brush.setOnClickListener { if (painting == Brush.OFF) paint(Brush.ONCE) else painting = Brush.OFF }
        brush.setOnLongClickListener {
            paint(Brush.KEEPS)
            true
        }
    }

    private fun paint(mode: Brush) {
        copyFormat()
        painting = mode
        toast(if (mode == Brush.ONCE) Resources.string.editors_painter_copied else Resources.string.editors_painter_keeps)
    }

    /** Text, cells or a drawing were selected by hand: the brush paints them. */
    fun onSelected() {
        if (painting == Brush.OFF) return
        pasteFormat()
        if (painting == Brush.ONCE) painting = Brush.OFF
    }

    // ---------------------------------------------------------------------------------
    // Menus

    /** Links, equations, symbols and so on: in the "Insert" menu. */
    fun addInsertItems(menu: Menu) {
        item(menu, Resources.string.editors_link_insert, Resources.drawable.ic_editor_link) { showLink() }
        if (kind != Kind.SPREADSHEET) item(menu, Resources.string.editors_equation, Resources.drawable.ic_editor_equation) { showEquation() }
        item(menu, Resources.string.editors_symbol, Resources.drawable.ic_editor_symbol) { showSymbols() }
        item(menu, Resources.string.editors_insert_date, Resources.drawable.ic_editor_date) { insertDate() }
        if (kind == Kind.DOCUMENT) item(menu, Resources.string.editors_caption, Resources.drawable.ic_editor_footnote) { showCaption() }
    }

    /** Today's date as text. */
    fun insertDate() = type(DateFormat.getDateInstance(DateFormat.LONG).format(Date()))

    /** The brush paints what is selected next. */
    val isPainting get() = painting != Brush.OFF

    /** In the menu of selected text or cells. */
    fun selectionActions(): List<Pair<String, () -> Unit>> = listOf(
        activity.getString(Resources.string.editors_link_insert) to ::showLink,
        activity.getString(Resources.string.editors_painter) to ::copyFormat,
        activity.getString(Resources.string.editors_painter_paste) to ::pasteFormat,
        activity.getString(Resources.string.editors_case) to ::showCase
    )

    private fun item(menu: Menu, label: Int, icon: Int, action: () -> Unit) {
        menu.item(activity.getString(label), icon, INSERT_ORDER, action)
    }

    // ---------------------------------------------------------------------------------
    // Links

    /** The link at the cursor, or a new one on what is selected. */
    fun showLink() = read({ linkTarget() }) { target ->
        if (target == null) toast(Resources.string.editors_link_not_here) else showLink(target)
    }

    private fun showLink(target: LinkTarget) {
        val address = field(LinkAddress.display(target.url), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        val text = target.text?.let { field(it, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES) }
        lateinit var dialog: AlertDialog
        val content = column {
            label(Resources.string.editors_link_address)
            addView(address)
            if (kind == Kind.DOCUMENT) addView(TextView(activity).apply {
                setText(Resources.string.editors_link_place)
                textSize = 15f
                gravity = Gravity.CENTER_VERTICAL
                minHeight = dp(48)
                setTextColor(ContextCompat.getColor(activity, Resources.color.editors_accent))
                setBackgroundResource(R.drawable.editor_tool_background)
                setOnClickListener {
                    dialog.dismiss()
                    choosePlace(target, text?.text?.toString()?.trim())
                }
            })
            if (text != null) {
                label(Resources.string.editors_link_text)
                addView(text)
            }
        }
        dialog = EditorDialog(activity)
            .setTitle(Resources.string.editors_link_insert)
            .setView(content)
            .setPositiveButton(android.R.string.ok, null)
            .setNegativeButton(android.R.string.cancel, null)
            .apply { if (target.exists) setNeutralButton(Resources.string.editors_link_remove) { _, _ -> edit { removeLink() } } }
            .create()
        showWithKeyboard(dialog, address)
        // Stays open for a wrong address
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val url = LinkAddress.complete(address.text.toString())
            if (url == null) {
                address.error = activity.getString(Resources.string.editors_link_invalid)
                return@setOnClickListener
            }
            val shown = text?.text?.toString()?.trim()
            // Without a text, the address itself
            val newText = if (shown == null || (shown == target.text && shown.isNotEmpty())) null else shown.ifEmpty { address.text.toString().trim() }
            edit { setLink(url, newText ?: target.text) }
            dialog.dismiss()
        }
    }

    // The beginning of the document, its headings and bookmarks, for a link; [typed]: the link's text
    private fun choosePlace(target: LinkTarget, typed: String?) = read({ outline() to bookmarks() }) { (headings, bookmarks) ->
        val places = listOf(activity.getString(Resources.string.editors_link_place_start) to LinkPlace()) +
            headings.map { "\u2003".repeat(it.level) + it.text to LinkPlace(heading = it.index) } + bookmarks.map { it to LinkPlace(bookmark = it) }
        val sections = listOf(
            PanelHost.Section(activity.getString(Resources.string.editors_bookmarks), bookmarks.indices.map { 1 + headings.size + it })
        )
        val current = places.indexOfFirst { it.second.bookmark == target.anchor || target.anchor == TOP && it.second == LinkPlace() }
        panels.choose(
            activity.getString(Resources.string.editors_link_place), places.map { it.first }, if (target.exists) current else -1,
            sections = sections.filter { it.options.isNotEmpty() }, allTitle = activity.getString(Resources.string.editors_link_place_headings).takeIf { bookmarks.isNotEmpty() }
        ) { index ->
            val (label, place) = places[index]
            // Without a text, the name of the place; a picture has none
            val text = if (target.text == null) null else typed?.ifEmpty { null } ?: label.trim()
            edit { setPlaceLink(place, text) }
        }
    }

    // ---------------------------------------------------------------------------------
    // Equations and symbols

    /** The equation at the cursor, or a new one. */
    fun showEquation() = read({ equation(linear = true) }) { equationUi.show(it) }

    // Stays open for several; the ones used last first
    fun showSymbols() {
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(8), 0, dp(8), dp(16))
        }
        val cell = dp(48)
        fun fill(grid: CellGrid, symbols: List<String>, onUse: (String) -> Unit) {
            grid.removeAllViews()
            for (symbol in symbols) {
                grid.addView(TextView(activity).apply {
                    text = symbol
                    gravity = Gravity.CENTER
                    textSize = if (symbol.length > 2) 14f else 20f
                    setTextColor(ContextCompat.getColor(activity, Resources.color.editors_icon))
                    setBackgroundResource(R.drawable.editor_tool_background)
                    setOnClickListener { onUse(symbol) }
                    layoutParams = ViewGroup.MarginLayoutParams(cell, cell)
                })
            }
        }
        fun group(label: Int): CellGrid {
            content.addView(TextView(activity).apply {
                setText(label)
                setTextColor(ContextCompat.getColor(activity, Resources.color.editors_accent))
                setTypeface(typeface, Typeface.BOLD)
                setPaddingRelative(dp(8), dp(12), dp(8), dp(4))
            })
            return CellGrid(activity).also {
                content.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
        }

        fun use(symbol: String) {
            type(symbol)
            // Shown the next time: the grids stay in place while choosing
            preferences.edit().putString(RECENT_SYMBOLS, Symbols.store(Symbols.use(recentSymbols(), symbol))).apply()
        }
        recentSymbols().takeIf { it.isNotEmpty() }?.let { fill(group(Resources.string.editors_symbol_recent), it, ::use) }
        for ((label, symbols) in listOf(
            Resources.string.editors_symbol_electrical to Symbols.ELECTRICAL,
            Resources.string.editors_symbol_math to Symbols.MATH,
            Resources.string.editors_symbol_greek to Symbols.GREEK,
            Resources.string.editors_symbol_arrows to Symbols.ARROWS,
            Resources.string.editors_symbol_marks to Symbols.MARKS
        )) fill(group(label), symbols, ::use)
        panels.show(activity.getString(Resources.string.editors_symbol), content, modal = false) {}
    }

    private fun recentSymbols() = Symbols.restore(preferences.getString(RECENT_SYMBOLS, "").orEmpty())

    // ---------------------------------------------------------------------------------
    // Captions of pictures and tables

    fun showCaption() {
        val labels = listOf(Resources.string.editors_caption_figure, Resources.string.editors_caption_table, Resources.string.editors_caption_equation)
        var chosen = 0
        val text = field("", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
        val above = SwitchCompat(activity).apply {
            setText(Resources.string.editors_caption_above)
            minHeight = dp(48)
        }
        val content = column {
            addView(android.widget.RadioGroup(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                labels.forEachIndexed { index, label ->
                    addView(android.widget.RadioButton(activity).apply {
                        id = View.generateViewId()
                        setText(label)
                        minHeight = dp(48)
                        setOnClickListener {
                            chosen = index
                            // Tables have theirs above, figures below
                            above.isChecked = index == 1
                        }
                        if (index == 0) isChecked = true
                    })
                }
            })
            addView(text)
            addView(above)
            label(Resources.string.editors_caption_help)
        }
        text.setHint(Resources.string.editors_link_text)
        val dialog = EditorDialog(activity)
            .setTitle(Resources.string.editors_caption)
            .setView(content)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                edit { addCaption(activity.getString(labels[chosen]), text.text.toString().trim(), above.isChecked) }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        showWithKeyboard(dialog, text)
    }

    // ---------------------------------------------------------------------------------
    // Formats, case and pasting

    fun copyFormat() {
        edit { copyFormat() }
        formatCopied = true
    }

    fun pasteFormat() {
        if (formatCopied) edit { pasteFormat() }
    }

    /** The next case of the selected text: lower, upper, each word. */
    fun toggleCase() = edit { changeCase(TextCase.TOGGLE) }

    fun showCase() {
        val cases = listOf(
            Resources.string.editors_case_sentence to TextCase.SENTENCE, Resources.string.editors_case_lower to TextCase.LOWER,
            Resources.string.editors_case_upper to TextCase.UPPER, Resources.string.editors_case_words to TextCase.EACH_WORD
        )
        EditorDialog(activity)
            .setTitle(Resources.string.editors_case)
            .setItems(cases.map { activity.getString(it.first) }.toTypedArray()) { _, position -> edit { changeCase(cases[position].second) } }
            .show()
    }

    // ---------------------------------------------------------------------------------
    // Dialogs

    private fun field(content: String, type: Int) = EditText(activity).apply {
        inputType = type
        isSingleLine = true
        setText(content)
        setSelection(length())
    }

    private fun column(build: LinearLayout.() -> Unit) = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPaddingRelative(dp(24), dp(8), dp(24), 0)
        build()
    }

    private fun LinearLayout.label(text: Int) = addView(TextView(activity).apply {
        setText(text)
        setPaddingRelative(0, dp(12), 0, dp(4))
    })

    private fun showWithKeyboard(dialog: AlertDialog, field: EditText) {
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.show()
        field.requestFocus()
    }

    // Reads something of the document (on the engine's thread), after the commands before
    private fun <T> read(query: EditorDocument.() -> T, onRead: (T) -> Unit) {
        scope.launch {
            val result = withContext(EditorEngine.dispatcher) { runCatching { document()?.let { Result.success(it.query()) } }.getOrNull() }
            result?.onSuccess(onRead)
        }
    }

    private fun toast(text: Int) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        // sdkjs' name for the beginning of a document
        const val TOP = "_top"
        const val PREFERENCES = "editor_tools"
        const val RECENT_SYMBOLS = "symbols"
        // Not one of DrawingUi's items; between the drawings and the document's parts
        const val INSERT_ITEM = 100
        const val INSERT_ORDER = 10
    }
}
