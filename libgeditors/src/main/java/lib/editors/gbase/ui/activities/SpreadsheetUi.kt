package lib.editors.gbase.ui.activities

import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.LayerDrawable
import android.text.Editable
import android.text.InputType
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListPopupWindow
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import lib.editors.base.engine.CellNote
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorState
import lib.editors.base.engine.SheetRegion
import lib.editors.base.engine.SheetState
import lib.editors.base.engine.ToolbarState
import lib.editors.base.engine.TouchAction
import lib.editors.gbase.R
import lib.editors.gbase.formula.FunctionCatalog
import lib.editors.gbase.formula.ReferenceColors
import lib.editors.gbase.formula.cycleFixed
import lib.editors.gbase.formula.formulaReferences
import lib.editors.gbase.keyboard.CellKey
import lib.editors.gbase.keyboard.SheetAction
import lib.editors.gbase.keyboard.cellKeyOf
import lib.editors.gbase.keyboard.press
import lib.editors.gbase.tools.CellBar
import lib.editors.gbase.tools.ListKeys
import lib.editors.gbase.ui.views.CellText
import lib.editors.gbase.ui.views.SheetView
import lib.editors.gbase.ui.views.cellReference
import lib.editors.gbase.ui.views.columnName
import lib.editors.resources.R as Resources

/**
 * The spreadsheet editor's parts around the sheet: the formula bar, in which cells are edited
 * (with references by tapping cells and function suggestions), the menus of headings and sheet
 * tabs, and keyboard navigation. Commands go to the engine through [send], in order.
 */
internal class SpreadsheetUi(
    private val activity: AppCompatActivity,
    private val sheetView: SheetView,
    private val send: (onDone: ((EditorState?) -> Unit)?, command: EditorDocument.() -> EditorState) -> Unit,
    private val clipboard: Clipboard,
    private val showFormat: () -> Unit,
    /** The arrow of a filter's heading, which is the active cell then: its values. */
    private val showFilter: () -> Unit,
    private val data: Data,
    private val panels: PanelHost,
    /** What the selected cells add up to; it waits while something is typed. */
    private val stats: CellStatsUi
) {

    interface Clipboard {
        fun cut()
        fun copy()
        fun paste()
    }

    /** What the engine is asked on its thread, and panels about the data. */
    interface Data {
        /** The functions, for suggestions and help, and how formulas are written. */
        fun loadFunctions(onLoaded: (FunctionCatalog, SheetRegion) -> Unit)
        /** The list of the active cell. */
        fun showChoices()
        /** Whether functions have their English names; null where they have no others. */
        val englishFunctions: Boolean?
        fun setEnglishFunctions(english: Boolean)
        fun chooseTabColor(index: Int, current: String?)
    }

    private val formulaBar = activity.findViewById<View>(R.id.formulaBar)
    private val cellName = activity.findViewById<TextView>(R.id.cellName)
    private val cellField = activity.findViewById<CellText>(R.id.cellText)
    private val cellText: EditText = cellField
    private val tabs = activity.findViewById<LinearLayout>(R.id.sheetTabs)

    private var sheet: SheetState? = null
    private var toolbar = ToolbarState()
    private var shownTabs: List<String> = emptyList()
    private var shownActive = -1
    private var region = SheetRegion()
    private val formulaUi = FormulaUi(activity, cellText, ::typeSign, ::chooseFunction)
    private val functionsPanel by lazy { FunctionsPanel(activity, panels) }

    // What was entered last, with its cell: it can be corrected if the cell refuses it
    private var entered: Triple<Int, Int, String>? = null
    private var suggestions: ListPopupWindow? = null
    private val listKeys = ListKeys()

    // A reference inserted into a formula by tapping cells; the next tap replaces it
    private var referenceStart = -1
    private var expanded = false
    private var referenceEnd = -1

    // Whether the bar's text is typed, and for which cell
    private val bar = CellBar()
    private var showing = false

    // What is being typed replaces the cell (it began on the sheet), so arrows go on to the next one
    private var typedOver = false

    /** Read-only again: co-editing ended. */
    fun disableEditing() {
        formulaBar.isVisible = false
        suggestions?.dismiss()
        cellText.clearFocus()
        formulaUi.update()
        sheetView.formulaReferences = emptyList()
        sheetView.listener = null
    }

    /** Shows the formula bar and takes input. Without it, the sheet is read-only. */
    fun enableEditing() {
        formulaBar.isVisible = true
        loadFunctions()
        sheetView.listener = object : SheetView.SheetListener {
            override fun onSelectCells(c1: Int, r1: Int, c2: Int, r2: Int) = select(c1, r1, c2, r2)
            override fun onEditCell() = editCell(null)
            override fun onCut() = clipboard.cut()
            override fun onCopy() = clipboard.copy()
            override fun onPaste() = clipboard.paste()
            override fun onTouchDrawing(action: TouchAction, xMm: Double, yMm: Double, addToSelection: Boolean) {
                // Typed text goes into its cell before the touch selects a drawing
                enterPending()
                sheetView.requestFocus()
                edit { touchDrawing(action, xMm, yMm, 1, addToSelection) }
            }
            override fun onSelectColumns(c1: Int, c2: Int) {
                if (isEditingFormula()) return insertReference("${columnName(c1)}:${columnName(c2)}")
                val pending = takePending()
                sheetView.requestFocus()
                leave { selectColumns(c1, c2, enterText = pending) }
            }
            override fun onSelectRows(r1: Int, r2: Int) {
                if (isEditingFormula()) return insertReference("${r1 + 1}:${r2 + 1}")
                val pending = takePending()
                sheetView.requestFocus()
                leave { selectRows(r1, r2, enterText = pending) }
            }
            override fun onHeadingMenu(isColumn: Boolean, index: Int) = headingMenu(isColumn, index)
            override fun onFilter(col: Int, row: Int) {
                select(col, row, col, row)
                showFilter()
            }
            override fun onChoices() {
                enterPending()
                data.showChoices()
            }
            override fun onResizeColumn(col: Int, widthMm: Double) {
                edit { selectColumns(col, col) }
                edit { setColumnWidth(widthMm) }
            }
            override fun onResizeRow(row: Int, heightMm: Double) {
                edit { selectRows(row, row) }
                edit { setRowHeight(heightMm) }
            }
            override fun onMoveSelection(dCol: Int, dRow: Int, extend: Boolean) = move(dCol, dRow, extend)
            override fun onJumpSelection(dCol: Int, dRow: Int, extend: Boolean) {
                val pending = takePending()
                val jump: EditorDocument.() -> EditorState = { jumpSelection(dCol, dRow, extend, enterText = pending) }
                if (extend) edit(jump) else leave(command = jump)
            }
            override fun onSheetAction(action: SheetAction) = keyAction(action)
            override fun onClearCells() = edit { clearCells() }
            override fun onTypeText(text: String) = editCell(text)
            override fun onFillSelection() = edit { fillSelection() }
            override fun onSelectAll() = select(0, 0, MAX_COLUMN, MAX_ROW)
            override fun onUndo(redo: Boolean) = edit { if (redo) redo() else undo() }
            override fun onToggleStyle(style: SheetView.Style) {
                val current = toolbar
                when (style) {
                    SheetView.Style.BOLD -> edit { setBold(!current.bold) }
                    SheetView.Style.ITALIC -> edit { setItalic(!current.italic) }
                    SheetView.Style.UNDERLINE -> edit { setUnderline(!current.underline) }
                }
            }
            // The text of a shape
            override fun onTextKey(keyCode: Int, shift: Boolean, ctrl: Boolean, alt: Boolean) = edit { keyDown(keyCode, shift, ctrl, alt) }
            override fun onCommitText(text: String) = edit { commitText(text) }
            override fun onComposingText(text: String) = edit { setComposingText(text) }
            override fun onFinishComposingText() = edit { finishComposingText() }
        }
        // Physical keyboards; the screen's has its own action
        cellText.setOnKeyListener { _, keyCode, event ->
            if (event.flags and KeyEvent.FLAG_SOFT_KEYBOARD != 0) return@setOnKeyListener false
            val down = event.action == KeyEvent.ACTION_DOWN
            val list = suggestions?.takeIf { it.isShowing }
            val isEnter = keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
            if (list != null && (!isEnter || listKeys.isPicking) && (if (down) list.onKeyDown(keyCode, event) else list.onKeyUp(keyCode, event))) {
                if (!isEnter) listKeys.moved()
                return@setOnKeyListener true
            }
            val key = cellKeyOf(event.press(), typedOver && !isEditingFormula()) ?: return@setOnKeyListener false
            if (down) cellKey(key)
            true
        }
        cellText.setOnEditorActionListener { _, actionId, event ->
            // Hardware Enter comes as a key down and up (and may follow as an action): only the down counts
            val isAction = event == null && actionId == EditorInfo.IME_ACTION_DONE
            val isEnter = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
            if (isAction || isEnter) confirm()
            isAction || event?.keyCode == KeyEvent.KEYCODE_ENTER
        }
        cellText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                listKeys.typed()
                if (showing || !cellText.hasFocus()) return
                bar.typed()
                drawTyped()
                colorFormula()
                // After the keyboard has moved the cursor too
                cellText.post {
                    suggest()
                    formulaUi.update()
                }
            }
        })
        cellField.onCursor = { if (cellText.hasFocus()) formulaUi.update() }
        cellText.setOnClickListener { typedOver = false }
        cellText.setOnFocusChangeListener { _, hasFocus ->
            typedOver = false
            colorFormula()
            sheet?.let { stats.update(it, busy = hasFocus) }
            formulaUi.update()
            // Again once the keyboard is there
            if (hasFocus) cellText.postDelayed(formulaUi::update, KEYBOARD_MS)
            if (!hasFocus) {
                sheetView.editingText = null
                suggestions?.dismiss()
            }
        }
        activity.findViewById<View>(R.id.cellExpand).setOnClickListener { expand(!expanded) }
        activity.findViewById<View>(R.id.cellConfirm).setOnClickListener { confirm() }
    }

    fun setState(state: EditorState) {
        val newSheet = state.sheet ?: return
        val previous = sheet
        sheet = newSheet
        toolbar = state.toolbar
        sheetView.setState(newSheet, state.dirtyPages.isNotEmpty(), state.drawings, state.cursor, state.selection)
        sheetView.foreignSelections = state.coEditing?.selections.orEmpty()

        cellName.text = newSheet.name
        // The bar shows the active cell, unless it is being edited
        val cellChanged = previous == null || previous.col != newSheet.col || previous.row != newSheet.row ||
            previous.active != newSheet.active
        if (cellChanged) {
            // Screen readers: the cell and its content
            val cell = activity.getString(
                Resources.string.editors_cells_cell_value, newSheet.name,
                newSheet.text.ifEmpty { activity.getString(Resources.string.editors_cells_empty) }
            )
            sheetView.contentDescription = cell
            if (previous != null) sheetView.announceForAccessibility(cell)
        }
        // Another cell than the user went to (undo, a search): what was typed isn't for it
        if ((cellChanged || !cellText.hasFocus()) && !bar.isMoving) bar.drop()
        if (bar.showsCell) showText(newSheet.text)
        stats.update(newSheet, busy = cellText.hasFocus() || state.drawings.isNotEmpty())
        updateTabs(newSheet)
        formulaUi.setPrompt(newSheet.prompt?.let { note -> listOf(note.title, note.text).filter { it.isNotBlank() }.joinToString(": ") })
        newSheet.warning?.let { toast(warningText(it)) }
        newSheet.refusal?.let(::showRefusal)
    }

    private fun warningText(warning: Int) = when (warning) {
        SheetState.NO_NUMBERS -> activity.getString(Resources.string.editors_sum_no_numbers)
        SheetState.LIST_TOO_LONG -> activity.getString(Resources.string.editors_limits_too_long)
        SheetState.COMMA_IN_LIST -> activity.getString(Resources.string.editors_limits_comma)
        SheetState.NO_PLACE -> activity.getString(Resources.string.editors_sparklines_no_place)
        SheetState.NO_HEADINGS -> activity.getString(Resources.string.editors_pivot_no_headings)
        SheetState.OVER_CELLS -> activity.getString(Resources.string.editors_pivot_over_cells)
        SheetState.PROTECTED -> activity.getString(Resources.string.editors_tool_protected_cell)
        else -> activity.getString(Resources.string.editors_cells_refused, warning)
    }

    // The cell's limits didn't take what was typed: it can be corrected
    private fun showRefusal(reason: CellNote) {
        val (col, row, text) = entered ?: return toast(activity.getString(Resources.string.editors_limits_refused))
        EditorDialog(activity)
            .setTitle(reason.title.ifBlank { activity.getString(Resources.string.editors_limits_refused) })
            .setMessage(reason.text.ifBlank { text })
            .setPositiveButton(Resources.string.editors_limits_correct) { _, _ ->
                goTo(col, row, col, row, takePending())
                editCell(text)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** Again after another region or other names of functions. */
    fun loadFunctions() = data.loadFunctions { catalog, region ->
        this.region = region
        formulaUi.catalog = catalog
        formulaUi.setRegion(region)
    }

    private fun typeSign(sign: String) {
        typedOver = false
        insertText(sign)
    }

    // A function from the panel, with its brackets, where the cursor was
    private fun chooseFunction(group: String? = null) {
        val before = if (cellText.hasFocus()) cellText.text.toString() to cellText.selectionStart else null
        fun goOn() {
            editCell(null)
            if (before != null && cellText.text.toString() != before.first) cellText.setText(before.first)
            cellText.setSelection(before?.second?.coerceIn(0, cellText.length()) ?: cellText.length())
        }
        var chosen = false
        if (group != null) functionsPanel.showGroup(group)
        functionsPanel.show(formulaUi.catalog, region.separator, data.englishFunctions, data::setEnglishFunctions, onDismiss = { cellText.post { if (!chosen && before != null) goOn() } }) { name ->
            chosen = true
            // Once the panel has given the focus back
            cellText.post {
                goOn()
                if (!cellText.text.startsWith("=")) {
                    // Instead of a value; what was typed is its first argument no more
                    cellText.setText("=")
                    cellText.setSelection(1)
                }
                insertText("$name()")
                cellText.setSelection(cellText.selectionStart - 1)
            }
        }
    }

    /** The functions, or those of one [group] by sdkjs' name of it, to put one into the active cell. */
    fun showFunctions(group: String? = null) = chooseFunction(group)

    // Text typed into the bar for the active cell and not entered yet
    private fun pendingText(): String? {
        val current = sheet ?: return null
        return if (cellText.hasFocus()) bar.pending(cellText.text.toString(), current.text) else null
    }

    // To be entered with the next command, once
    private fun takePending(): String? = bar.take(cellText.text.toString(), sheet?.text.orEmpty()).takeIf { cellText.hasFocus() && sheet != null }?.also { text ->
        sheet?.let { current ->
            val (col, row) = bar.cell(current.col, current.row)
            entered = Triple(col, row, text)
        }
    }

    private fun showText(text: String) {
        if (cellText.text.toString() != text) {
            showing = true
            cellText.setText(text)
            showing = false
            colorFormula()
            cellText.setSelection(cellText.length())
            referenceStart = -1
            suggestions?.dismiss()
        }
        sheetView.editingText = null
    }

    // The formula's references in colours, as the frames of their cells on the sheet while it is typed
    private fun colorFormula() {
        val editable = cellText.text
        editable.getSpans(0, editable.length, ReferenceSpan::class.java).forEach { editable.removeSpan(it) }
        val references = formulaReferences(editable.toString())
        val night = activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        references.forEach {
            editable.setSpan(ReferenceSpan(ReferenceColors.of(it.color, night)), it.start, it.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val name = sheet?.let { it.sheets.getOrNull(it.active)?.name }
        sheetView.formulaReferences =
            if (cellText.hasFocus()) references.filter { it.sheet == null || it.sheet.equals(name, ignoreCase = true) } else emptyList()
    }

    private class ReferenceSpan(color: Int) : ForegroundColorSpan(color)

    // A long formula in several lines, its letters as wide as each other; Enter still enters it
    private fun expand(expand: Boolean) {
        expanded = expand
        val start = cellText.selectionStart
        val end = cellText.selectionEnd
        cellText.isSingleLine = !expand
        if (expand) {
            cellText.setHorizontallyScrolling(false)
            cellText.minLines = 3
            cellText.maxLines = 8
        }
        // After the lines, which change it: with more of them the keyboard would have an Enter of its own
        cellText.setRawInputType(InputType.TYPE_CLASS_TEXT)
        cellText.imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        cellText.typeface = if (expand) Typeface.MONOSPACE else Typeface.DEFAULT
        if (start >= 0) cellText.setSelection(minOf(start, cellText.length()), minOf(end, cellText.length()))
        activity.findViewById<View>(R.id.cellExpand).apply {
            rotation = if (expand) 180f else 0f
            contentDescription = activity.getString(if (expand) Resources.string.editors_cell_collapse else Resources.string.editors_cell_expand)
        }
        if (cellText.hasFocus()) activity.getSystemService(InputMethodManager::class.java)?.restartInput(cellText)
    }

    // On the sheet too, once it has the cell
    private fun drawTyped() {
        sheetView.editingText = if (bar.isMoving) null else pendingText()
    }

    private fun edit(command: EditorDocument.() -> EditorState) = send(null, command)

    // Goes to another cell (at [col] and [row], if they are known), whose text can be typed at once
    private fun leave(col: Int? = null, row: Int? = null, command: EditorDocument.() -> EditorState) {
        val move = bar.leave(col, row)
        showText("")
        send({
            bar.arrived(move)
            if (bar.showsCell) showText(sheet?.text.orEmpty()) else if (!bar.isMoving) drawTyped()
        }, command)
    }

    // Selects cells from an active one; [pending] is entered into the last one
    private fun goTo(c1: Int, r1: Int, c2: Int, r2: Int, pending: String?) {
        val current = sheet ?: return
        val command: EditorDocument.() -> EditorState = { selectCells(c1, r1, c2, r2, enterText = pending) }
        if (bar.cell(current.col, current.row) == c1 to r1) edit(command) else leave(c1, r1, command)
    }

    /** The text being typed, for another activity to go on with: it is not entered here any more. */
    fun handOver(): String? = takePending()

    /**
     * Enters the text being typed into its cell; false if there is none. [onDone] gets whether the
     * cell took it: a formula with a mistake is refused.
     */
    fun enterPending(onDone: ((Boolean) -> Unit)? = null): Boolean {
        val pending = takePending() ?: return false
        send({ state -> onDone?.invoke(state?.sheet?.warning == null) }) { setCellText(pending) }
        return true
    }

    /** As [enterPending], but a formula stays in the bar: it may not be finished. */
    fun enterPendingText(): Boolean = !isEditingFormula() && enterPending()

    /** Types [text] at the cursor of the formula bar, or after what the active cell has. */
    fun insertText(text: String) {
        if (!cellText.hasFocus()) editCell(null)
        val editable = cellText.text
        val start = minOf(cellText.selectionStart, cellText.selectionEnd).coerceIn(0, editable.length)
        val end = maxOf(cellText.selectionStart, cellText.selectionEnd).coerceIn(0, editable.length)
        editable.replace(start, end, text)
        cellText.setSelection(start + text.length)
        activity.getSystemService(InputMethodManager::class.java)?.restartInput(cellText)
    }

    /** What is typed in the active cell before the cursor. */
    val textBeforeCursor get() = if (cellText.hasFocus()) cellText.text.take(cellText.selectionStart.coerceAtLeast(0)).toString() else ""

    /** [insertText], where each new line is the cell below. */
    fun insertLines(text: String) = text.split('\n').forEachIndexed { index, line ->
        if (index > 0) confirm()
        if (line.isNotEmpty()) insertText(line)
    }

    private fun isEditingFormula() = cellText.hasFocus() && cellText.text.startsWith("=")

    // Selecting another cell enters what was typed first, as in desktop spreadsheets. While a
    // formula is edited, the cells go into it as a reference instead.
    private fun select(c1: Int, r1: Int, c2: Int, r2: Int) {
        if (isEditingFormula()) {
            insertReference(cellReference(c1, r1, c2, r2))
            return
        }
        val pending = takePending()
        sheetView.requestFocus()
        goTo(c1, r1, c2, r2, pending)
    }

    private fun insertReference(reference: String) {
        val editable = cellText.text
        val cursor = cellText.selectionStart.coerceIn(0, editable.length)
        // Replaces the reference the previous tap inserted, if the cursor is still after it
        val start = if (referenceStart >= 0 && referenceEnd == cursor) referenceStart else cursor
        editable.replace(start, cursor, reference)
        referenceStart = start
        referenceEnd = start + reference.length
        cellText.setSelection(referenceEnd)
        activity.getSystemService(InputMethodManager::class.java)?.restartInput(cellText)
    }

    // Enters the text and moves to the cell below, keeping the keyboard for the next value
    private fun confirm() {
        val current = sheet ?: return
        val pending = takePending()
        suggestions?.dismiss()
        val (col, row) = bar.cell(current.col, current.row)
        goTo(col, row + 1, col, row + 1, pending)
    }

    // The sheet has the keys again after them: for the next cell's text, moving and the shortcuts
    private fun cellKey(key: CellKey) {
        when (key) {
            CellKey.UP -> move(0, -1, extend = false)
            CellKey.DOWN -> move(0, 1, extend = false)
            CellKey.LEFT -> move(-1, 0, extend = false)
            CellKey.RIGHT -> move(1, 0, extend = false)
            CellKey.CANCEL -> {
                bar.drop()
                showText(if (bar.isMoving) "" else sheet?.text.orEmpty())
            }
            CellKey.FIX -> {
                cycleFixed(cellText.text.toString(), cellText.selectionStart)?.let { (formula, cursor) ->
                    cellText.text.replace(0, cellText.length(), formula)
                    cellText.setSelection(cursor)
                }
                return
            }
            CellKey.NEW_LINE -> {
                cellText.text.replace(minOf(cellText.selectionStart, cellText.selectionEnd), maxOf(cellText.selectionStart, cellText.selectionEnd), "\n")
                return
            }
        }
        suggestions?.dismiss()
        sheetView.requestFocus()
    }

    // Keyboard: arrows, Tab and Enter; Shift extends the selection from the active cell
    private fun keyAction(action: SheetAction) {
        val current = sheet ?: return
        val pending = takePending()
        fun showSheet(index: Int) {
            if (index in current.sheets.indices) leave { setActiveSheet(index, enterText = pending) }
            else if (pending != null) edit { setCellText(pending) }
        }
        when (action) {
            SheetAction.LAST_CELL -> leave { selectLastCell(extend = false, enterText = pending) }
            SheetAction.EXTEND_TO_LAST_CELL -> edit { selectLastCell(extend = true, enterText = pending) }
            SheetAction.SELECT_COLUMNS -> edit { selectColumns(current.c1, current.c2, enterText = pending) }
            SheetAction.SELECT_ROWS -> edit { selectRows(current.r1, current.r2, enterText = pending) }
            SheetAction.NEXT_SHEET -> showSheet(current.active + 1)
            SheetAction.PREVIOUS_SHEET -> showSheet(current.active - 1)
            SheetAction.FILL_DOWN -> edit { fillCells(down = true) }
            SheetAction.FILL_RIGHT -> edit { fillCells(down = false) }
            SheetAction.SUM -> edit { insertSum("SUM") }
            SheetAction.FILTER -> edit { toggleFilter() }
            SheetAction.TODAY -> edit { insertDate(time = false) }
            SheetAction.NOW -> edit { insertDate(time = true) }
            SheetAction.STRIKEOUT -> edit { setStrikeout(!current.cellFormat.strikeout) }
            SheetAction.FORMAT -> showFormat()
            SheetAction.GENERAL -> edit { setNumberFormatType(FORMAT_GENERAL) }
            SheetAction.NUMBER -> edit { setNumberFormatType(FORMAT_NUMBER) }
            SheetAction.CURRENCY -> edit { setNumberFormatType(FORMAT_CURRENCY) }
            SheetAction.DATE -> edit { setNumberFormatType(FORMAT_DATE) }
            SheetAction.TIME -> edit { setNumberFormatType(FORMAT_TIME) }
            SheetAction.PERCENT -> edit { setNumberFormatType(FORMAT_PERCENT) }
        }
    }

    private fun move(dCol: Int, dRow: Int, extend: Boolean) {
        val current = sheet ?: return
        if (extend) {
            val otherCol = if (current.col == current.c1) current.c2 else current.c1
            val otherRow = if (current.row == current.r1) current.r2 else current.r1
            edit { selectCells(current.col, current.row, maxOf(0, otherCol + dCol), maxOf(0, otherRow + dRow)) }
        } else {
            val pending = takePending()
            val (fromCol, fromRow) = bar.cell(current.col, current.row)
            val col = maxOf(0, fromCol + dCol)
            val row = maxOf(0, fromRow + dRow)
            goTo(col, row, col, row, pending)
        }
    }

    /** Edits the active cell in the formula bar; [typed] replaces its content (typing on the sheet). */
    private fun editCell(typed: String?) {
        cellText.requestFocus()
        typedOver = typed != null
        if (typed != null) {
            cellField.startTyping()
            cellText.setText(typed)
            bar.typed()
        }
        cellText.setSelection(cellText.length())
        drawTyped()
        activity.getSystemService(InputMethodManager::class.java)?.showSoftInput(cellText, 0)
    }

    // Functions starting with the name being typed after "=", an operator or "("
    private fun suggest() {
        val text = cellText.text.toString()
        val cursor = cellText.selectionStart
        if (!cellText.hasFocus() || !text.startsWith("=") || cursor <= 0 || formulaUi.catalog.groups.isEmpty()) {
            suggestions?.dismiss()
            return
        }
        var start = cursor
        while (start > 0 && (text[start - 1].isLetterOrDigit() || text[start - 1] == '.')) start--
        val prefix = text.substring(start, cursor).uppercase()
        val matches = if (prefix.isEmpty() || prefix[0].isDigit()) emptyList() else formulaUi.catalog.starting(prefix).map { it.name }.take(8)
        if (matches.isEmpty() || (matches.size == 1 && matches[0] == prefix)) {
            suggestions?.dismiss()
            return
        }
        val popup = suggestions ?: ListPopupWindow(activity).also {
            it.anchorView = formulaBar
            it.isModal = false
            suggestions = it
        }
        popup.setAdapter(object : ArrayAdapter<String>(activity, android.R.layout.simple_list_item_2, android.R.id.text1, matches) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View = super.getView(position, convertView, parent).apply {
                findViewById<TextView>(android.R.id.text2).apply {
                    val help = formulaUi.catalog.of(matches[position])?.help?.text
                    setText(help)
                    isVisible = help != null
                }
            }
        })
        popup.setOnItemClickListener { parent, _, position, _ ->
            // The name being typed at the time of the click
            val editable = cellText.text
            val end = cellText.selectionStart.coerceIn(0, editable.length)
            var from = end
            while (from > 0 && (editable[from - 1].isLetterOrDigit() || editable[from - 1] == '.')) from--
            val name = parent.getItemAtPosition(position).toString() + "("
            editable.replace(from, end, name)
            cellText.setSelection(from + name.length)
            // The keyboard must not commit what it was composing again
            activity.getSystemService(InputMethodManager::class.java)?.restartInput(cellText)
            popup.dismiss()
        }
        popup.show()
    }

    // ---------------------------------------------------------------------------------
    // Menus

    private fun headingMenu(isColumn: Boolean, index: Int) {
        enterPending()
        if (isColumn) edit { selectColumns(index, index) } else edit { selectRows(index, index) }
        val items: List<Pair<Int, () -> Unit>> = if (isColumn) {
            listOf(
                Resources.string.editors_cells_insert_left to { edit { insertCells(INSERT_COLUMNS) } },
                Resources.string.editors_cells_insert_right to {
                    edit { selectColumns(index + 1, index + 1) }
                    edit { insertCells(INSERT_COLUMNS) }
                },
                Resources.string.editors_cells_delete_column to { edit { deleteCells(DELETE_COLUMNS) } },
                Resources.string.editors_cells_hide to { edit { hideColumns(true) } },
                Resources.string.editors_cells_show to {
                    edit { selectColumns(maxOf(0, index - 1), index + 1) }
                    edit { hideColumns(false) }
                },
                Resources.string.editors_cells_autofit to { edit { autoFitColumns() } },
                Resources.string.editors_cells_freeze to { edit { freezePanes(index + 1, sheet?.frozenRow ?: 0) } }
            )
        } else {
            listOf(
                Resources.string.editors_cells_insert_above to { edit { insertCells(INSERT_ROWS) } },
                Resources.string.editors_cells_insert_below to {
                    edit { selectRows(index + 1, index + 1) }
                    edit { insertCells(INSERT_ROWS) }
                },
                Resources.string.editors_cells_delete_row to { edit { deleteCells(DELETE_ROWS) } },
                Resources.string.editors_cells_hide to { edit { hideRows(true) } },
                Resources.string.editors_cells_show to {
                    edit { selectRows(maxOf(0, index - 1), index + 1) }
                    edit { hideRows(false) }
                },
                Resources.string.editors_cells_freeze to { edit { freezePanes(sheet?.frozenCol ?: 0, index + 1) } }
            )
        } + listOf(Resources.string.editors_cells_unfreeze to { edit { freezePanes(0, 0) } })
        EditorDialog(activity)
            .setTitle(if (isColumn) columnName(index) else (index + 1).toString())
            .setItems(items.map { activity.getString(it.first) }.toTypedArray()) { _, position -> items[position].second() }
            .show()
    }

    private fun updateTabs(current: SheetState) {
        val names = current.sheets.map { it.name + it.hidden + it.color }
        if (names == shownTabs && current.active == shownActive) return
        shownTabs = names
        shownActive = current.active
        tabs.removeAllViews()
        val density = activity.resources.displayMetrics.density
        fun tab(text: String, selected: Boolean, color: String? = null, onClick: () -> Unit) = TextView(activity).apply {
            this.text = text
            gravity = Gravity.CENTER
            setPaddingRelative((16 * density).toInt(), 0, (16 * density).toInt(), 0)
            val line = color?.toIntOrNull(16)?.let { ColorDrawable(it or (0xFF shl 24)) }
            background = ContextCompat.getDrawable(activity, R.drawable.editor_tool_background).let { back ->
                if (line == null) back else LayerDrawable(arrayOf(back, line)).apply {
                    setLayerGravity(1, Gravity.BOTTOM or Gravity.FILL_HORIZONTAL)
                    setLayerHeight(1, (4 * density).toInt())
                    setLayerInset(1, (8 * density).toInt(), 0, (8 * density).toInt(), 0)
                }
            }
            isSelected = selected
            setOnClickListener { onClick() }
        }.also { tabs.addView(it, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT)) }

        current.sheets.forEachIndexed { index, sheetInfo ->
            if (sheetInfo.hidden) return@forEachIndexed
            tab(sheetInfo.name, index == current.active, sheetInfo.color) {
                if (index != sheet?.active) {
                    val pending = takePending()
                    leave { setActiveSheet(index, enterText = pending) }
                }
            }.setOnLongClickListener { view ->
                if (index != sheet?.active) edit { setActiveSheet(index) }
                sheetMenu(view, index)
                true
            }
        }
        // A new sheet
        tab("+", false) {
            addSheet()
        }.contentDescription = activity.getString(Resources.string.editors_cells_add_sheet)
    }

    fun addSheet() {
        val count = sheet?.sheets?.size ?: 0
        enterPending()
        leave { addSheet(activity.getString(Resources.string.editors_cells_sheet_name, count + 1)) }
    }

    fun renameActiveSheet() = sheet?.let { renameSheet(it.sheets[it.active].name) }

    fun colorActiveSheet() = sheet?.let { data.chooseTabColor(it.active, it.sheets[it.active].color) }

    fun showHiddenSheets() = sheet?.let { showHiddenSheets(it) }

    private fun sheetMenu(anchor: View, index: Int) {
        val current = sheet ?: return
        val visible = current.sheets.withIndex().filter { !it.value.hidden }.map { it.index }
        val position = visible.indexOf(index)
        PopupMenu(activity, anchor).apply {
            menu.add(0, 0, 0, Resources.string.editors_cells_rename_sheet)
            if (position > 0) menu.add(0, 1, 1, Resources.string.editors_cells_move_left)
            if (position >= 0 && position < visible.size - 1) menu.add(0, 2, 2, Resources.string.editors_cells_move_right)
            if (visible.size > 1) {
                menu.add(0, 3, 3, Resources.string.editors_cells_hide_sheet)
                menu.add(0, 4, 4, Resources.string.editors_cells_delete_sheet)
            }
            menu.add(0, 6, 5, Resources.string.editors_tab_color)
            if (current.sheets.any { it.hidden }) menu.add(0, 5, 6, Resources.string.editors_cells_show_sheets)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    0 -> renameSheet(current.sheets[index].name)
                    1 -> edit { moveSheet(visible[position - 1]) }
                    // Before the sheet after the next one, or at the end
                    2 -> edit { moveSheet(visible.getOrNull(position + 2) ?: current.sheets.size) }
                    3 -> edit { hideSheet() }
                    4 -> EditorDialog(activity)
                        .setMessage(activity.getString(Resources.string.editors_cells_delete_sheet_confirm, current.sheets[index].name))
                        .setPositiveButton(Resources.string.editors_delete) { _, _ -> edit { deleteSheet() } }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                    5 -> showHiddenSheets(current)
                    6 -> data.chooseTabColor(index, current.sheets[index].color)
                }
                true
            }
        }.show()
    }

    private fun renameSheet(name: String) {
        val input = EditText(activity).apply {
            setText(name)
            inputType = InputType.TYPE_CLASS_TEXT
            isSingleLine = true
            selectAll()
        }
        val padding = (20 * activity.resources.displayMetrics.density).toInt()
        EditorDialog(activity)
            .setTitle(Resources.string.editors_cells_rename_sheet)
            .setView(FrameLayout(activity).apply {
                setPaddingRelative(padding, 0, padding, 0)
                addView(input)
            })
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val newName = input.text.toString().trim()
                if (newName.isNotEmpty() && newName != name) edit { renameSheet(newName) }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showHiddenSheets(current: SheetState) {
        val hidden = current.sheets.withIndex().filter { it.value.hidden }
        EditorDialog(activity)
            .setTitle(Resources.string.editors_cells_show_sheets)
            .setItems(hidden.map { it.value.name }.toTypedArray()) { _, which -> edit { showSheet(hidden[which].index) } }
            .show()
    }

    private fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_SHORT).show()

    private companion object {
        const val KEYBOARD_MS = 600L
        // Asc.c_oAscInsertOptions / c_oAscDeleteOptions
        const val INSERT_COLUMNS = 3
        const val INSERT_ROWS = 4
        const val DELETE_COLUMNS = 3
        const val DELETE_ROWS = 4
        // The last column and row of a sheet
        const val MAX_COLUMN = 16383
        const val MAX_ROW = 1048575
        // Asc.c_oAscNumFormatType
        const val FORMAT_GENERAL = 0
        const val FORMAT_NUMBER = 1
        const val FORMAT_CURRENCY = 4
        const val FORMAT_DATE = 5
        const val FORMAT_TIME = 7
        const val FORMAT_PERCENT = 8
    }
}
