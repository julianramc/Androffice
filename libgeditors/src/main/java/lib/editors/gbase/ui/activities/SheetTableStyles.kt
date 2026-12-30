package lib.editors.gbase.ui.activities

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.appcompat.widget.TooltipCompat
import lib.editors.base.engine.ThemeColors
import lib.editors.gbase.R
import lib.editors.gbase.tools.TableLook
import lib.editors.gbase.ui.views.CellGrid
import lib.editors.resources.R.string as Name

/** The styles of a spreadsheet's tables by small pictures of them, in the document's colours. */
internal class SheetTableStyles(private val context: Context, private val panels: PanelHost, private val colors: ThemeColors) {

    private val density = context.resources.displayMetrics.density

    fun show(selected: String?, onStyle: (String) -> Unit) {
        lateinit var panel: PanelHost.Panel
        val grid = CellGrid(context)
        TableLook.ALL.forEachIndexed { index, look ->
            grid.addView(Picture(look).apply {
                setPadding(dp(8), dp(8), dp(8), dp(8))
                setBackgroundResource(R.drawable.editor_tool_background)
                isSelected = look.style == selected
                contentDescription = context.getString(Name.editors_list_style, context.getString(Name.editors_table_insert), index + 1)
                TooltipCompat.setTooltipText(this, contentDescription)
                setOnClickListener {
                    panel.dismiss()
                    onStyle(look.style)
                }
                layoutParams = ViewGroup.MarginLayoutParams(dp(WIDTH_DP), dp(HEIGHT_DP))
            })
        }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(8), 0, dp(8), dp(16))
            addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        panel = panels.show(context.getString(Name.editors_tool_format_as_table), content) {}
    }

    // Headings and four rows, on white as the sheet is
    private inner class Picture(private val look: TableLook) : View(context) {

        private val paint = Paint()
        private val accent = look.accent?.let { colors.hexOf(ThemeColors.themeColor(ACCENTS_FROM + it)) }?.let { Color.parseColor("#$it") } ?: Color.BLACK

        override fun onDraw(canvas: Canvas) {
            val left = paddingLeft.toFloat()
            val top = paddingTop.toFloat()
            val right = (width - paddingRight).toFloat()
            val high = (height - paddingTop - paddingBottom) / ROWS.toFloat()
            fun fill(row: Int, color: Int) {
                paint.color = color
                canvas.drawRect(left, top + row * high, right, top + (row + 1) * high, paint)
            }
            fun blend(part: Float) = Color.rgb(
                (Color.red(accent) * part + 255 * (1 - part)).toInt(), (Color.green(accent) * part + 255 * (1 - part)).toInt(), (Color.blue(accent) * part + 255 * (1 - part)).toInt()
            )
            for (row in 0 until ROWS) {
                val banded = row % 2 == 1
                fill(row, when {
                    row == 0 && look.solidHeader -> accent
                    look.kind == TableLook.Kind.DARK -> if (banded) blend(0.75f) else blend(0.9f)
                    look.kind == TableLook.Kind.BANDS -> if (banded) blend(0.45f) else blend(0.2f)
                    row > 0 && banded -> blend(0.2f)
                    else -> Color.WHITE
                })
            }
            paint.color = if (look.kind == TableLook.Kind.BANDS) Color.WHITE else accent
            val line = maxOf(1f, density)
            for (row in listOf(0, 1, ROWS)) canvas.drawRect(left, top + row * high - line / 2, right, top + row * high + line / 2, paint)
            // Something written in the cells
            val part = (right - left) / COLUMNS
            for (row in 0 until ROWS) {
                paint.color = if (row == 0 && look.solidHeader || look.kind == TableLook.Kind.DARK) Color.WHITE else Color.DKGRAY
                for (column in 0 until COLUMNS) {
                    val x = left + column * part + part * 0.2f
                    val y = top + (row + 0.5f) * high
                    canvas.drawRect(x, y - density, x + part * 0.55f, y + density, paint)
                }
            }
        }
    }

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        const val WIDTH_DP = 88
        const val HEIGHT_DP = 72
        const val ROWS = 5
        const val COLUMNS = 3
        // Of the theme's colours
        const val ACCENTS_FROM = 4
    }
}
