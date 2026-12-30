package lib.editors.gbase.ui.activities

import android.app.Activity
import android.transition.AutoTransition
import android.transition.TransitionManager
import android.transition.TransitionSet
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import androidx.core.view.isVisible
import lib.editors.base.engine.DrawingOrder
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorState
import lib.editors.gbase.R
import lib.editors.gbase.toolbar.ToolContext

/**
 * The floating toolbar's tools that come with what is selected: of reading, of tables and of
 * pictures and shapes, for which the text's tools leave. The others are the editors' own, and
 * the assistant's is always there.
 */
internal class ToolbarUi(activity: Activity, private val host: Host, private val edit: (EditorDocument.() -> EditorState) -> Unit) {

    interface Host {
        /** What the reading tools do; null for the ones the document hasn't. */
        val find: (() -> Unit)?
        val readAloud: (() -> Unit)?
        val pageColors: (() -> Unit)?
        val assistant: (() -> Unit)?
    }

    private val toolbar = activity.findViewById<ViewGroup>(R.id.editorToolbar)
    private val scroll = activity.findViewById<HorizontalScrollView>(R.id.editorToolScroll)
    private val text = TEXT.map { activity.findViewById<View>(it) }.toMutableList()
    // The text's tools that left for a picture's: they come back as they were
    private val left = mutableListOf<View>()
    private var shown: ToolContext? = null

    private val groups: Map<ToolContext, List<Pair<View, () -> Boolean>>>
    private var canTurn = true

    init {
        fun tool(id: Int, isThere: () -> Boolean = { true }, action: () -> Unit) =
            activity.findViewById<View>(id).apply { setOnClickListener { action() } } to isThere
        groups = mapOf(
            ToolContext.READING to listOf(
                tool(R.id.toolFind, { host.find != null }) { host.find?.invoke() },
                tool(R.id.toolReadAloud, { host.readAloud != null }) { host.readAloud?.invoke() },
                tool(R.id.toolPageColors, { host.pageColors != null }) { host.pageColors?.invoke() }
            ),
            ToolContext.TABLE to listOf(
                tool(R.id.toolRowBelow) { edit { tableAction("rowBelow") } },
                tool(R.id.toolColumnRight) { edit { tableAction("columnRight") } },
                tool(R.id.toolDeleteRow) { edit { tableAction("deleteRow") } },
                tool(R.id.toolDeleteColumn) { edit { tableAction("deleteColumn") } }
            ),
            ToolContext.DRAWING to listOf(
                tool(R.id.toolTurn, { canTurn }) { edit { rotateDrawing(90) } },
                tool(R.id.toolToFront) { edit { arrange(DrawingOrder.TO_FRONT) } },
                tool(R.id.toolToBack) { edit { arrange(DrawingOrder.TO_BACK) } },
                tool(R.id.toolDelete) { edit { deleteSelection() } }
            )
        )
        activity.findViewById<View>(R.id.toolAssistant).setOnClickListener { host.assistant?.invoke() }
    }

    /** More tools that leave for a picture's. */
    fun addText(views: List<View>) {
        text += views
    }

    /** The tools for [context], and its assistant; null: only the editor's own, as they were. */
    fun show(context: ToolContext?, isChart: Boolean = false) {
        toolbar.findViewById<View>(R.id.toolAssistant).isVisible = host.assistant != null
        if (context == shown && canTurn == !isChart && context != ToolContext.READING) return
        val changes = context != shown
        canTurn = !isChart
        if (changes && context != null && shown != null && toolbar.isLaidOut && toolbar.isShown) {
            TransitionManager.beginDelayedTransition(toolbar, AutoTransition().setOrdering(TransitionSet.ORDERING_TOGETHER).setDuration(CHANGE_MS))
        }
        shown = context
        left.forEach { it.isVisible = true }
        left.clear()
        groups.forEach { (of, tools) -> tools.forEach { (view, isThere) -> view.isVisible = of == context && isThere() } }
        if (context == ToolContext.DRAWING) text.filter { it.isVisible }.forEach {
            left += it
            it.isVisible = false
        }
        // The tools that came are the first ones
        if (changes) scroll.scrollTo(0, 0)
    }

    private companion object {
        const val CHANGE_MS = 180L
        val TEXT = listOf(
            R.id.toolPainter, R.id.toolBold, R.id.toolItalic, R.id.toolUnderline,
            R.id.toolAlignLeft, R.id.toolAlignCenter, R.id.toolAlignRight, R.id.toolAlignJustify, R.id.toolSum, R.id.toolData
        )
    }
}
