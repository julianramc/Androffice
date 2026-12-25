package lib.editors.gbase.ui.activities

import android.app.Activity
import android.content.ClipboardManager
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.PopupMenu
import androidx.core.view.MenuCompat
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorState
import lib.editors.gbase.keyboard.KEY_DELETE
import lib.editors.gbase.menu.MenuAction
import lib.editors.gbase.ui.clipboard.EditorClipboard
import lib.editors.resources.R as Resources

/**
 * The menu of a right click (a mouse, a touchpad) and of the keyboard's menu key, where the pointer
 * is: what it offers is decided in [lib.editors.gbase.menu]. Touch has the floating toolbar instead.
 */
internal class ContextMenuUi(
    private val activity: Activity,
    private val edit: (EditorDocument.() -> EditorState) -> Unit,
    private val actions: Actions
) {

    interface Actions {
        fun cut()
        fun copy()
        fun paste(textOnly: Boolean)
        fun comment()
        fun link()
        fun equation()
        fun copyFormat()
        fun pasteFormat()
        fun sort(descending: Boolean)
        fun filter()
        fun showFormat()
        fun readAloud()
    }

    val canPaste get() = activity.getSystemService(ClipboardManager::class.java)?.hasPrimaryClip() == true

    /** The clipboard has a format to paste, not only text. */
    val pastesFormat get() = canPaste && EditorClipboard.hasFormat(activity)

    /** Shows [groups] at a point of [view]; [spelling] are the suggestions for a wrong word. */
    fun show(view: View, x: Float, y: Float, groups: List<List<MenuAction>>, spelling: List<Pair<String, () -> Unit>> = emptyList()) {
        if (groups.isEmpty()) return
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        // A popup menu opens at a view
        val place = IntArray(2).also { view.getLocationInWindow(it) }
        val origin = IntArray(2).also { content.getLocationInWindow(it) }
        val anchor = View(activity)
        content.addView(anchor, FrameLayout.LayoutParams(1, 1))
        anchor.translationX = place[0] - origin[0] + x.coerceIn(0f, view.width.toFloat())
        anchor.translationY = place[1] - origin[1] + y.coerceIn(0f, view.height.toFloat())
        PopupMenu(activity, anchor).apply {
            MenuCompat.setGroupDividerEnabled(menu, true)
            groups.forEachIndexed { group, items -> items.forEach { add(menu, group, it, spelling) } }
            setOnDismissListener { content.removeView(anchor) }
        }.let { popup -> anchor.post { if (anchor.isAttachedToWindow) popup.show() } }
    }

    private fun add(menu: Menu, group: Int, action: MenuAction, spelling: List<Pair<String, () -> Unit>>) {
        fun item(title: CharSequence, menu: Menu, onClick: () -> Unit) {
            menu.add(group, Menu.NONE, Menu.NONE, title).setOnMenuItemClickListener { onClick(); true }
        }
        fun item(title: Int, onClick: () -> Unit) = item(activity.getString(title), menu, onClick)
        fun submenu(title: Int, vararg items: Pair<Int, EditorDocument.() -> EditorState>) {
            val submenu = menu.addSubMenu(group, Menu.NONE, Menu.NONE, title)
            items.forEach { (label, command) -> item(activity.getString(label), submenu) { edit(command) } }
        }
        fun sortMenu() = menu.addSubMenu(group, Menu.NONE, Menu.NONE, Resources.string.editors_data).let { submenu ->
            item(activity.getString(Resources.string.editors_data_ascending), submenu) { actions.sort(descending = false) }
            item(activity.getString(Resources.string.editors_data_descending), submenu) { actions.sort(descending = true) }
            item(activity.getString(Resources.string.editors_filter_column), submenu, actions::filter)
        }
        when (action) {
            MenuAction.SPELLING -> spelling.forEach { (label, onClick) -> item(label, menu, onClick) }
            MenuAction.CUT -> item(android.R.string.cut, actions::cut)
            MenuAction.COPY -> item(android.R.string.copy, actions::copy)
            MenuAction.PASTE -> item(android.R.string.paste) { actions.paste(textOnly = false) }
            MenuAction.PASTE_TEXT -> item(Resources.string.editors_paste_text) { actions.paste(textOnly = true) }
            MenuAction.SELECT_ALL -> item(android.R.string.selectAll) { edit { selectAll() } }
            MenuAction.DELETE -> item(Resources.string.editors_delete) { edit { keyDown(KEY_DELETE) } }
            MenuAction.COMMENT -> item(Resources.string.editors_comment, actions::comment)
            MenuAction.LINK -> item(Resources.string.editors_link_insert, actions::link)
            MenuAction.READ_ALOUD -> item(Resources.string.editors_read_aloud, actions::readAloud)
            MenuAction.EQUATION -> item(Resources.string.editors_equation_edit, actions::equation)
            MenuAction.COPY_FORMAT -> item(Resources.string.editors_painter, actions::copyFormat)
            MenuAction.PASTE_FORMAT -> item(Resources.string.editors_painter_paste, actions::pasteFormat)
            MenuAction.SORT_FILTER -> sortMenu()
            MenuAction.TABLE_INSERT -> submenu(
                Resources.string.editors_insert,
                Resources.string.editors_doc_row_above to { tableAction("rowAbove") },
                Resources.string.editors_doc_row_below to { tableAction("rowBelow") },
                Resources.string.editors_doc_column_left to { tableAction("columnLeft") },
                Resources.string.editors_doc_column_right to { tableAction("columnRight") }
            )
            MenuAction.TABLE_DELETE -> submenu(
                Resources.string.editors_delete,
                Resources.string.editors_doc_delete_row to { tableAction("deleteRow") },
                Resources.string.editors_doc_delete_column to { tableAction("deleteColumn") },
                Resources.string.editors_doc_delete_table to { tableAction("deleteTable") }
            )
            MenuAction.TABLE_MERGE -> item(Resources.string.editors_doc_merge_cells) { edit { tableAction("merge") } }
            MenuAction.TABLE_FORMAT -> item(Resources.string.editors_table_properties, actions::showFormat)
            MenuAction.DRAWING_FORMAT -> item(Resources.string.editors_properties, actions::showFormat)
            MenuAction.TEXT_FORMAT -> item(Resources.string.editors_text_format, actions::showFormat)
            MenuAction.CELLS_INSERT -> submenu(
                Resources.string.editors_insert,
                Resources.string.editors_cells_shift_right to { insertCells(1) },
                Resources.string.editors_cells_shift_down to { insertCells(2) },
                Resources.string.editors_doc_columns to { insertCells(3) },
                Resources.string.editors_doc_rows to { insertCells(4) }
            )
            MenuAction.CELLS_DELETE -> submenu(
                Resources.string.editors_delete,
                Resources.string.editors_cells_shift_left to { deleteCells(1) },
                Resources.string.editors_cells_shift_up to { deleteCells(2) },
                Resources.string.editors_doc_columns to { deleteCells(3) },
                Resources.string.editors_doc_rows to { deleteCells(4) }
            )
            MenuAction.FILL -> item(Resources.string.editors_cells_fill) { edit { fillSelection() } }
            MenuAction.CLEAR -> item(Resources.string.editors_cells_clear) { edit { clearCells() } }
            MenuAction.CELL_FORMAT -> item(Resources.string.editors_cell_format, actions::showFormat)
        }
    }
}
