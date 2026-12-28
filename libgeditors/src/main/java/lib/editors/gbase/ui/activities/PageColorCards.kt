package lib.editors.gbase.ui.activities

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import lib.editors.gbase.reader.PageColors
import lib.editors.resources.R as Resources

/**
 * The colours pages can be shown in, each as a small page in them: touching one shows the
 * document so at once ([onPick]).
 */
internal class PageColorCards(context: Context, private var selected: PageColors, private val onPick: (PageColors) -> Unit) : LinearLayout(context) {

    private val density = resources.displayMetrics.density

    init {
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(8), dp(4), dp(8), dp(16))
        PageColors.entries.forEach { colors ->
            addView(card(colors), LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        mark()
    }

    private fun card(colors: PageColors) = LinearLayout(context).apply {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(4), dp(4), dp(4), dp(4))
        val name = context.getString(
            when (colors) {
                PageColors.ORIGINAL -> Resources.string.editors_page_colors_original
                PageColors.NIGHT -> Resources.string.editors_page_colors_night
                PageColors.AMOLED -> Resources.string.editors_page_colors_amoled
                PageColors.SEPIA -> Resources.string.editors_page_colors_sepia
            }
        )
        addView(Page(context, colors), LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(104)))
        addView(TextView(context).apply {
            text = name
            textSize = 13f
            gravity = Gravity.CENTER
            minLines = 2
            setPadding(0, dp(6), 0, 0)
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        contentDescription = name
        isClickable = true
        isFocusable = true
        Accessibility.toggle(this)
        setOnClickListener {
            selected = colors
            mark()
            onPick(colors)
        }
    }

    private fun mark() {
        PageColors.entries.forEachIndexed { index, colors ->
            val card = getChildAt(index) as ViewGroup
            card.isSelected = colors == selected
            card.getChildAt(0).isSelected = colors == selected
        }
    }

    // A heading, a picture and some lines on paper
    private class Page(context: Context, private val colors: PageColors) : View(context) {

        private val density = resources.displayMetrics.density
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val accent = ContextCompat.getColor(context, Resources.color.editors_accent)
        private val divider = ContextCompat.getColor(context, Resources.color.editors_bar_divider)
        private val box = RectF()

        override fun drawableStateChanged() {
            super.drawableStateChanged()
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val inset = 3 * density
            val radius = 10 * density
            box.set(inset, inset, width - inset, height - inset)
            canvas.drawRoundRect(box, radius, radius, fill.paint(Color.WHITE))
            outline.color = if (isSelected) accent else divider
            outline.strokeWidth = (if (isSelected) 3 else 1) * density
            canvas.drawRoundRect(box, radius, radius, outline)
            val left = 12 * density
            val right = width - left
            fun bar(top: Float, end: Float, height: Float, color: Int) {
                box.set(left, top * density, left + (right - left) * end, (top + height) * density)
                canvas.drawRoundRect(box, 2 * density, 2 * density, fill.paint(color))
            }
            bar(16f, 0.75f, 7f, Color.BLACK)
            bar(30f, 1f, 22f, PICTURE)
            listOf(1f, 0.92f, 1f, 0.6f).forEachIndexed { index, end -> bar(60f + index * 9, end, 3f, Color.DKGRAY) }
        }

        private fun Paint.paint(color: Int) = apply { this.color = colors.apply(color) }
    }

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        const val PICTURE = 0xFF4A90D9.toInt()
    }
}
