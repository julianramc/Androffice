package lib.editors.gbase.ui.views

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import lib.editors.gbase.panel.CellRows

/**
 * The cells of a panel, as many in a row as fit: a panel made wider or narrower has them in more
 * or fewer rows. Each has the size of its layout params.
 */
class CellGrid(context: Context) : ViewGroup(context) {

    private var rows = emptyList<IntRange>()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val unbounded = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED
        for (cell in cells()) measureChildWithMargins(cell, widthMeasureSpec, 0, heightMeasureSpec, 0)
        val padding = paddingLeft + paddingRight
        rows = CellRows.of(cells().map { it.wide }, if (unbounded) Int.MAX_VALUE else MeasureSpec.getSize(widthMeasureSpec) - padding)
        val width = rows.maxOfOrNull { row -> row.sumOf { getChildAt(it).wide } } ?: 0
        val height = rows.sumOf { heightOf(it) }
        setMeasuredDimension(
            resolveSize(width + padding, widthMeasureSpec),
            resolveSize(height + paddingTop + paddingBottom, heightMeasureSpec)
        )
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val mirrored = layoutDirection == View.LAYOUT_DIRECTION_RTL
        var y = paddingTop
        for (row in rows) {
            var x = if (mirrored) right - left - paddingRight else paddingLeft
            for (index in row) {
                val cell = getChildAt(index)
                val margins = cell.layoutParams as MarginLayoutParams
                val start = if (mirrored) x - cell.wide + margins.leftMargin else x + margins.leftMargin
                cell.layout(start, y + margins.topMargin, start + cell.measuredWidth, y + margins.topMargin + cell.measuredHeight)
                x += if (mirrored) -cell.wide else cell.wide
            }
            y += heightOf(row)
        }
    }

    private fun cells() = List(childCount) { getChildAt(it) }

    private fun heightOf(row: IntRange) = row.maxOf { index ->
        val cell = getChildAt(index)
        val margins = cell.layoutParams as MarginLayoutParams
        cell.measuredHeight + margins.topMargin + margins.bottomMargin
    }

    private val View.wide: Int
        get() {
            val margins = layoutParams as MarginLayoutParams
            return measuredWidth + margins.leftMargin + margins.rightMargin
        }

    override fun checkLayoutParams(params: LayoutParams?) = params is MarginLayoutParams

    override fun generateLayoutParams(params: LayoutParams?): LayoutParams = MarginLayoutParams(params)

    override fun generateLayoutParams(attributes: AttributeSet?): LayoutParams = MarginLayoutParams(context, attributes)

    override fun generateDefaultLayoutParams(): LayoutParams = MarginLayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)

    override fun shouldDelayChildPressedState() = false
}
