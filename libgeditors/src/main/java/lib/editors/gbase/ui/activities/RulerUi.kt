package lib.editors.gbase.ui.activities

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.PopupMenu
import androidx.core.view.isVisible
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorState
import lib.editors.base.engine.PageRuler
import lib.editors.base.engine.TabStop
import lib.editors.gbase.page.RulerModel
import lib.editors.gbase.page.RulerModel.Change
import lib.editors.gbase.ui.views.DocumentView
import lib.editors.gbase.ui.views.RulerView
import lib.editors.resources.R as Resources

/** Text documents: the rulers above the pages and, with [withVertical], beside them; [load] reads the page at the cursor. */
internal class RulerUi(
    private val context: Context,
    private val documentView: DocumentView,
    private val load: (onLoaded: (PageRuler?) -> Unit) -> Unit,
    private val edit: (EditorDocument.() -> EditorState) -> Unit
) {

    private val density = context.resources.displayMetrics.density
    private val horizontal = RulerView(context, vertical = false)
    private val vertical = RulerView(context, vertical = true)
    private val both = listOf(horizontal, vertical)
    private var page = 0

    init {
        val pane = documentView.parent as FrameLayout
        pane.addView(horizontal, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(HEIGHT_DP), Gravity.TOP))
        pane.addView(vertical, FrameLayout.LayoutParams(dp(WIDTH_DP), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START).apply { topMargin = dp(HEIGHT_DP) })
        both.forEach { ruler ->
            ruler.isVisible = false
            ruler.pixelsPerMm = { documentView.pixelsPerMm(page) }
            ruler.onChange = ::change
        }
        horizontal.toView = { documentView.viewX(page, it) + documentView.x - horizontal.x }
        vertical.toView = { documentView.viewY(page, it) + documentView.y - vertical.y }
        horizontal.onGuide = { mm, text -> documentView.guide = mm?.let { DocumentView.Guide(page, it, vertical = true, text) } }
        vertical.onGuide = { mm, text -> documentView.guide = mm?.let { DocumentView.Guide(page, it, vertical = false, text) } }
        horizontal.onTab = ::chooseTab
        documentView.onMoved = { both.forEach { if (it.isVisible) it.invalidate() } }
    }

    val isShown get() = horizontal.isVisible

    fun show(shown: Boolean, withVertical: Boolean) {
        val beside = shown && withVertical
        if (horizontal.isVisible == shown && vertical.isVisible == beside) return
        horizontal.isVisible = shown
        vertical.isVisible = beside
        documentView.layoutParams = (documentView.layoutParams as FrameLayout.LayoutParams).apply {
            topMargin = if (shown) dp(HEIGHT_DP) else 0
            marginStart = if (beside) dp(WIDTH_DP) else 0
        }
        if (shown) update()
    }

    /** After each command: the paragraph at the cursor, its page. */
    fun update() {
        if (!isShown) return
        load { ruler ->
            if (ruler != null) page = ruler.page
            both.forEach { it.model = ruler?.let(::RulerModel) }
        }
    }

    private fun change(change: Change) = when (change) {
        is Change.Indents -> edit { setIndents(change.left, change.right, change.first) }
        is Change.Tabs -> edit { setTabs(change.tabs) }
        is Change.Margins -> edit { setPageSetup(margins = doubleArrayOf(change.left, change.top, change.right, change.bottom)) }
    }

    // What the tab lines up, under it
    private fun chooseTab(index: Int, x: Float) {
        val model = horizontal.model ?: return
        val pane = documentView.parent as FrameLayout
        val anchor = View(context).apply { this.x = x }
        pane.addView(anchor, FrameLayout.LayoutParams(1, dp(HEIGHT_DP)))
        PopupMenu(context, anchor).apply {
            val current = model.ruler.tabs.getOrNull(index)?.type
            for ((type, label) in TAB_TYPES) menu.item(context.getString(label)) { change(model.withTabType(index, type)) }.checked(type == current)
            menu.item(context.getString(Resources.string.editors_ruler_tab_remove)) { change(model.withoutTab(index)) }
            setOnDismissListener { pane.removeView(anchor) }
        }.show()
    }

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        const val HEIGHT_DP = 34
        const val WIDTH_DP = 24
        val TAB_TYPES = listOf(
            TabStop.LEFT to Resources.string.editors_ruler_tab_left, TabStop.CENTER to Resources.string.editors_ruler_tab_center,
            TabStop.RIGHT to Resources.string.editors_ruler_tab_right, TabStop.DECIMAL to Resources.string.editors_ruler_tab_decimal
        )
    }
}
