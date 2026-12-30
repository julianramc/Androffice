package lib.editors.gbase.ui.activities

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.TooltipCompat
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorEngine
import lib.editors.base.engine.EditorState
import lib.editors.base.engine.SelectionStats
import lib.editors.base.engine.SheetState
import lib.editors.gbase.R
import lib.editors.resources.R as Resources

/**
 * What the selected cells add up to, in a pill over the sheet: their sum, average, count, least
 * and most. Tapping one copies it or puts its formula next to the cells.
 */
internal class CellStatsUi(
    private val activity: Activity,
    private val scope: CoroutineScope,
    private val document: () -> EditorDocument?,
    /** Whether the sheet is edited: formulas can be added. */
    private val canEdit: () -> Boolean,
    /** What the AI on the device finds in the cells; null without it. */
    private val analyze: () -> (() -> Unit)?,
    private val edit: (EditorDocument.() -> EditorState) -> Unit
) {

    private val pill = activity.findViewById<View>(R.id.cellStats)
    private val row = activity.findViewById<LinearLayout>(R.id.cellStatsRow)
    private val density = activity.resources.displayMetrics.density
    private var reading: Job? = null

    /** The sheet as it is now; [busy]: something is typed or drawn, which the pill would cover. */
    fun update(sheet: SheetState, busy: Boolean) {
        reading?.cancel()
        if (sheet.isSingleCell || busy) {
            pill.isVisible = false
            return
        }
        reading = scope.launch {
            // Once a finger dragging the selection rests
            delay(SETTLE_MS)
            val stats = withContext(EditorEngine.dispatcher) { runCatching { document()?.selectionStats() }.getOrNull() }
            show(stats)
        }
    }

    private fun show(stats: SelectionStats?) {
        row.removeAllViews()
        pill.isVisible = stats != null && stats.count > 0
        if (stats == null || stats.count == 0) return
        analyze()?.let(::addAnalysis)
        if (stats.numbers > 0) {
            add(Resources.string.editors_sum_sum, stats.sum, "SUM")
            add(Resources.string.editors_sum_average, stats.average, "AVERAGE")
        }
        add(Resources.string.editors_stats_count, stats.count.toString(), "COUNTA")
        if (stats.numbers > 0) {
            add(Resources.string.editors_sum_max, stats.max, "MAX")
            add(Resources.string.editors_sum_min, stats.min, "MIN")
        }
    }

    private fun addAnalysis(run: () -> Unit) {
        val name = activity.getString(Resources.string.editors_ai_insights)
        row.addView(ImageView(activity).apply {
            setImageResource(Resources.drawable.ic_editor_assistant)
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(activity, Resources.color.editors_accent))
            contentDescription = name
            TooltipCompat.setTooltipText(this, name)
            setBackgroundResource(R.drawable.editor_tool_background)
            // After the background, which has a padding of its own
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnClickListener { run() }
        }, LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun add(label: Int, value: String, function: String) {
        val name = activity.getString(label)
        row.addView(LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(10), 0, dp(10), 0)
            setBackgroundResource(R.drawable.editor_tool_background)
            contentDescription = "$name: $value"
            addView(text(name, bold = false).apply { setPaddingRelative(0, 0, dp(5), 0) })
            addView(text(value, bold = true))
            setOnClickListener { showMenu(it, name, value, function) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun text(text: String, bold: Boolean) = TextView(activity).apply {
        this.text = text
        textSize = 13f
        // Digits as wide as each other: the pill doesn't jump while the selection grows
        fontFeatureSettings = "tnum"
        setTextColor(ContextCompat.getColor(context, if (bold) Resources.color.editors_accent else Resources.color.editors_icon))
        if (bold) setTypeface(typeface, Typeface.BOLD)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun showMenu(anchor: View, name: String, value: String, function: String) {
        PopupMenu(activity, anchor).apply {
            menu.add(activity.getString(Resources.string.editors_stats_copy, value)).setOnMenuItemClickListener {
                activity.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(name, value))
                Toast.makeText(activity, Resources.string.editors_stats_copied, Toast.LENGTH_SHORT).show()
                true
            }
            if (canEdit()) menu.add(Resources.string.editors_stats_insert).setOnMenuItemClickListener {
                edit { insertSum(function) }
                true
            }
        }.show()
    }

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        const val SETTLE_MS = 250L
    }
}
