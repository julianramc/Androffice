package lib.editors.gbase.ui.activities

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorState
import lib.editors.gbase.R
import lib.editors.gbase.ribbon.RibbonFormat
import lib.editors.gbase.ribbon.RibbonKind
import lib.editors.gbase.ribbon.RibbonTool
import lib.editors.gbase.toolbar.QuickTools

/** The tools of each editor ([QuickTools]) among those of all in the toolbar at the bottom. */
internal class QuickToolsUi(
    activity: Activity, kind: RibbonKind, colorPicker: ColorPicker, host: Host, tools: QuickTools,
    edit: (EditorDocument.() -> EditorState) -> Unit
) : RibbonButtons(activity, kind, colorPicker, host, edit) {

    private val bar = activity.findViewById<ViewGroup>(R.id.editorToolButtons)

    val views: List<View> = add(tools.first, R.id.toolPainter) + add(tools.after, R.id.toolAlignLeft)

    private fun add(tools: List<RibbonTool>, before: Int): List<View> = tools.map { tool ->
        val holder = LinearLayout(context).apply { tool(tool) }
        holder.getChildAt(0).also {
            holder.removeView(it)
            // As small as the others: panels, with room for them, draw them larger
            if (it !is android.widget.TextView) it.setPadding(dp(12), dp(12), dp(12), dp(12))
            bar.addView(it, bar.indexOfChild(bar.findViewById(before)))
        }
    }

    fun update(newFormat: RibbonFormat) {
        format = newFormat
        updaters.forEach { it(newFormat) }
    }
}
