package lib.editors.gbase.ui.activities

import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import lib.editors.gbase.R
import lib.editors.gbase.menu.PillArea
import lib.editors.gbase.menu.dotsThatFit
import lib.editors.gbase.menu.pillPlace
import lib.editors.gbase.ui.views.DocumentView
import lib.editors.resources.R as Resources

/**
 * What one mostly wants with selected text, over it: dots of colours to highlight it, copying,
 * the AI, a comment, a link, and a button for everything else (the floating menu); under them what
 * the AI does at one touch.
 */
internal class SelectionPill(
    private val documentView: DocumentView,
    /** The colours to highlight with ("RRGGBB"); none where it can't be. */
    private val highlights: () -> List<String>,
    private val onHighlight: (String) -> Unit,
    private val actions: () -> List<Action>,
    /** What the AI does with the text at one touch, in a row of its own with names. */
    private val assists: () -> List<Action> = { emptyList() }
) : DocumentView.Pill {

    class Action(val icon: Int, val label: Int, val run: () -> Unit)

    private val context: Context = documentView.context
    private val density = context.resources.displayMetrics.density
    private val gap = dp(8)

    private val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
    private val assistRow = LinearLayout(context)

    private val pill = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setBackgroundResource(R.drawable.editor_floating_pill)
        elevation = 6 * density
        setPadding(dp(4), 0, dp(4), 0)
        isVisible = false
        // Taps between its buttons aren't the document's
        isClickable = true
        addView(row, LinearLayout.LayoutParams(WRAP, WRAP))
        // Large letters need more than the screen has
        addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(assistRow)
        }, LinearLayout.LayoutParams(WRAP, WRAP))
        Accessibility.pane(this, context.getString(Resources.string.editors_selection_actions))
    }

    init {
        (documentView.parent as ViewGroup).addView(pill, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.LEFT))
    }

    override val isShown: Boolean get() = pill.visibility != View.GONE

    override fun show(selected: Rect) {
        if (!isShown) {
            fill()
            pill.alpha = 0f
            pill.animate().alpha(1f).setDuration(APPEAR_MS)
        }
        // Scrolled away with its text
        pill.visibility = if (selected.bottom < 0 || selected.top > documentView.height) View.INVISIBLE else View.VISIBLE
        pill.measure(View.MeasureSpec.makeMeasureSpec((documentView.width - 2 * gap).coerceAtLeast(0), View.MeasureSpec.AT_MOST), View.MeasureSpec.UNSPECIFIED)
        val place = pillPlace(
            PillArea(selected.left, selected.top, selected.right, selected.bottom),
            pill.measuredWidth, pill.measuredHeight, documentView.width, documentView.height, gap
        )
        pill.translationX = place.x.toFloat()
        pill.translationY = place.y.toFloat()
    }

    override fun hide() {
        if (!isShown) return
        pill.animate().cancel()
        pill.isVisible = false
    }

    private fun fill() {
        row.removeAllViews()
        val shown = actions()
        val buttons = (shown.size + 1) * dp(BUTTON_DP) + pill.paddingLeft + pill.paddingRight
        val colors = highlights()
        colors.take(dotsThatFit(colors.size, dp(DOT_DP), buttons, documentView.width - 2 * gap)).forEach { color ->
            row.addView(View(context).apply {
                // A dot in a place large enough to touch
                background = InsetDrawable(GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#$color"))
                    setStroke(dp(1), ContextCompat.getColor(context, Resources.color.editors_bar_divider))
                }, dp((DOT_DP - DOT_SIZE_DP) / 2), dp((BUTTON_DP - DOT_SIZE_DP) / 2), dp((DOT_DP - DOT_SIZE_DP) / 2), dp((BUTTON_DP - DOT_SIZE_DP) / 2))
                contentDescription = context.getString(Resources.string.editors_highlight_color, Accessibility.colorName(context, color))
                setOnClickListener {
                    hide()
                    onHighlight(color)
                }
            }, LinearLayout.LayoutParams(dp(DOT_DP), dp(BUTTON_DP)))
        }
        shown.forEach { action -> button(action.icon, action.label) { action.run() } }
        button(Resources.drawable.ic_editor_more, Resources.string.editors_more) { documentView.showWholeMenu() }
        assistRow.removeAllViews()
        assists().forEach(::assist)
    }

    private fun assist(action: Action) = assistRow.addView(TextView(context).apply {
        setText(action.label)
        textSize = 13f
        maxLines = 1
        gravity = Gravity.CENTER_VERTICAL
        minHeight = dp(BUTTON_DP)
        compoundDrawablePadding = dp(4)
        val accent = ContextCompat.getColor(context, Resources.color.editors_accent)
        setTextColor(accent)
        setCompoundDrawablesRelative(ContextCompat.getDrawable(context, action.icon)?.mutate()?.apply {
            setTint(accent)
            setBounds(0, 0, dp(ASSIST_ICON_DP), dp(ASSIST_ICON_DP))
        }, null, null, null)
        setBackgroundResource(R.drawable.editor_tool_background)
        // After the background, which has a padding of its own
        setPadding(dp(8), 0, dp(10), 0)
        setOnClickListener {
            hide()
            action.run()
        }
    })

    private fun button(icon: Int, label: Int, action: () -> Unit) {
        row.addView(ImageButton(context, null, 0, R.style.EditorToolButton).apply {
            setImageResource(icon)
            contentDescription = context.getString(label)
            tooltipText = contentDescription
            setPadding(dp(11), dp(11), dp(11), dp(11))
            setOnClickListener {
                hide()
                action()
            }
        }, LinearLayout.LayoutParams(dp(BUTTON_DP), dp(BUTTON_DP)))
    }

    private fun dp(value: Int) = (value * density).toInt()

    companion object {
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        private const val APPEAR_MS = 100L
        private const val BUTTON_DP = 44
        private const val DOT_DP = 34
        private const val DOT_SIZE_DP = 22
        private const val ASSIST_ICON_DP = 18

        /** Word's highlighters, which documents and presentations have too. */
        val DOCUMENT_COLORS = listOf("FFFF00", "00FF00", "00FFFF", "FF00FF")

        /** Softer ones: they are laid over the page's text. */
        val PDF_COLORS = listOf("FFEB3B", "9BE37D", "7FD6FF", "FF9EC4")
    }
}
