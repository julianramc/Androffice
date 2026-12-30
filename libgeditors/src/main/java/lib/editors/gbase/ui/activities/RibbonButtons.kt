package lib.editors.gbase.ui.activities

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.PopupWindow
import androidx.appcompat.widget.TooltipCompat
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import lib.editors.base.engine.Alignment
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorState
import lib.editors.gbase.R
import lib.editors.gbase.ribbon.RibbonFormat
import lib.editors.gbase.ribbon.RibbonKind
import lib.editors.gbase.ribbon.RibbonTool
import lib.editors.gbase.tools.Steps
import lib.editors.resources.R as Resources

/** The buttons of the [RibbonTool]s, with what is on at the cursor: for the ribbon and the toolbar at the bottom. */
internal abstract class RibbonButtons(
    activity: Activity,
    protected val kind: RibbonKind,
    private val colorPicker: ColorPicker,
    private val host: Host,
    protected val edit: (EditorDocument.() -> EditorState) -> Unit
) : PanelBuilder<RibbonFormat>(activity) {

    /** What the editor does for them. */
    interface Host {
        fun paste(textOnly: Boolean)
        fun showFormat()
        fun showSpacing()
        /** The toolbar's button that does the same, with its state: the format brush, the pens. */
        fun button(tool: RibbonTool): View?
        fun showSumMenu(anchor: View)
        fun showDataMenu(anchor: View)
        /** The others, which aren't one command: slides, functions, the AI, ... */
        fun run(tool: RibbonTool, anchor: View)
    }

    protected var format = RibbonFormat()
    protected val mirrored = mutableListOf<() -> Unit>()

    protected fun LinearLayout.tool(tool: RibbonTool) {
        fun action(icon: Int, name: Int, run: EditorDocument.() -> EditorState) = icon(icon, name, { it.isOn(tool) }) { edit(run) }
        when (tool) {
            RibbonTool.PASTE -> icon(Resources.drawable.ic_editor_paste, android.R.string.paste) { host.paste(textOnly = false) }
            RibbonTool.PASTE_TEXT -> icon(Resources.drawable.ic_editor_paste_text, Resources.string.editors_paste_text) { host.paste(textOnly = true) }
            RibbonTool.PAINTER -> mirror(tool, Resources.drawable.ic_editor_painter, Resources.string.editors_painter)
            RibbonTool.PEN -> mirror(tool, Resources.drawable.ic_editor_pen, Resources.string.editors_pdf_pen)
            RibbonTool.BOLD -> action(Resources.drawable.ic_editor_bold, Resources.string.editors_bold) { setBold(!format.isOn(tool)) }
            RibbonTool.ITALIC -> action(Resources.drawable.ic_editor_italic, Resources.string.editors_italic) { setItalic(!format.isOn(tool)) }
            RibbonTool.UNDERLINE -> action(Resources.drawable.ic_editor_underline, Resources.string.editors_underline) { setUnderline(!format.isOn(tool)) }
            RibbonTool.STRIKEOUT -> action(Resources.drawable.ic_editor_strikeout, Resources.string.editors_format_strikeout) { setStrikeout(!format.isOn(tool)) }
            RibbonTool.SUBSCRIPT -> action(Resources.drawable.ic_editor_subscript, Resources.string.editors_format_subscript) { setBaseline(if (format.isOn(tool)) 0 else 1) }
            RibbonTool.SUPERSCRIPT -> action(Resources.drawable.ic_editor_superscript, Resources.string.editors_format_superscript) { setBaseline(if (format.isOn(tool)) 0 else 2) }
            RibbonTool.CLEAR -> action(Resources.drawable.ic_editor_clear_format, Resources.string.editors_format_clear) { clearFormatting() }
            RibbonTool.TEXT_COLOR -> color(Resources.drawable.ic_editor_text_color, Resources.string.editors_format_color,
                if (kind == RibbonKind.SHEET) null else Resources.string.editors_color_automatic, { it.color }) { color -> edit { setTextColor(color) } }
            RibbonTool.HIGHLIGHT -> color(Resources.drawable.ic_editor_marker, Resources.string.editors_format_highlight, Resources.string.editors_color_none, { it.background }, HIGHLIGHTS) { color ->
                edit { setHighlight(color) }
            }
            RibbonTool.FILL -> color(Resources.drawable.ic_editor_fill, Resources.string.editors_cells_fill_color, Resources.string.editors_color_none, { it.background }) { color ->
                edit { setCellFill(color) }
            }
            RibbonTool.ALIGN_LEFT -> action(Resources.drawable.ic_editor_align_left, Resources.string.editors_align_left) { setAlignment(Alignment.LEFT) }
            RibbonTool.ALIGN_CENTER -> action(Resources.drawable.ic_editor_align_center, Resources.string.editors_align_center) { setAlignment(Alignment.CENTER) }
            RibbonTool.ALIGN_RIGHT -> action(Resources.drawable.ic_editor_align_right, Resources.string.editors_align_right) { setAlignment(Alignment.RIGHT) }
            RibbonTool.ALIGN_JUSTIFY -> action(Resources.drawable.ic_editor_align_justify, Resources.string.editors_align_justify) { setAlignment(Alignment.JUSTIFY) }
            RibbonTool.BULLETS -> action(Resources.drawable.ic_editor_bullets, Resources.string.editors_format_bullets) { setList(0, if (format.isOn(tool)) -1 else 1) }
            RibbonTool.NUMBERS -> action(Resources.drawable.ic_editor_numbering, Resources.string.editors_format_numbers) { setList(1, if (format.isOn(tool)) -1 else 1) }
            RibbonTool.INDENT_LESS -> action(Resources.drawable.ic_editor_indent_less, Resources.string.editors_format_indent_less) { indent(false) }
            RibbonTool.INDENT_MORE -> action(Resources.drawable.ic_editor_indent_more, Resources.string.editors_format_indent_more) { indent(true) }
            RibbonTool.LINE_SPACING -> choices(Resources.drawable.ic_editor_line_spacing, Resources.string.editors_format_line_spacing) { menu ->
                for (lines in LINES) menu.item(Steps.text(lines)) { edit { setLineSpacing(Steps.LINE_MULTIPLE, lines) } }.checked(Math.abs(format.line - lines) < 0.01)
                menu.item(context.getString(Resources.string.editors_format_spacing)) { host.showSpacing() }
            }
            RibbonTool.BORDERS -> choices(Resources.drawable.ic_editor_border_all, Resources.string.editors_cells_borders) { menu ->
                for ((icon, name, borders) in CellFormatPanel.BORDERS) menu.item(context.getString(name), icon) { edit { setBorders(borders) } }
            }
            RibbonTool.WRAP -> action(Resources.drawable.ic_editor_wrap_text, Resources.string.editors_cells_wrap) { setWrap(!format.isOn(tool)) }
            RibbonTool.MERGE -> action(Resources.drawable.ic_editor_merge_cells, Resources.string.editors_cells_merge) { setMerge(!format.isOn(tool)) }
            RibbonTool.NUMBER_FORMAT -> choices(Resources.drawable.ic_editor_format_number, Resources.string.editors_cells_number_format) { menu ->
                for ((name, type, icon) in CellFormatPanel.NUMBER_FORMATS) {
                    menu.item(context.getString(name), icon) { edit { setNumberFormatType(type) } }.checked(format.numberFormat == type)
                }
            }
            RibbonTool.DECIMALS_LESS -> action(Resources.drawable.ic_editor_decimals_less, Resources.string.editors_cells_fewer_decimals) { changeDecimals(false) }
            RibbonTool.DECIMALS_MORE -> action(Resources.drawable.ic_editor_decimals_more, Resources.string.editors_cells_more_decimals) { changeDecimals(true) }
            RibbonTool.SUM -> anchored(Resources.drawable.ic_editor_sum, Resources.string.editors_sum) { host.showSumMenu(it) }
            RibbonTool.DATA -> anchored(Resources.drawable.ic_editor_filter, Resources.string.editors_data) { host.showDataMenu(it) }
            RibbonTool.ALL -> icon(Resources.drawable.ic_editor_format, Resources.string.editors_format) { host.showFormat() }
            RibbonTool.FONT, RibbonTool.SIZE, RibbonTool.STYLE -> Unit
            RibbonTool.HEADING_1 -> style(tool, context.getString(Resources.string.editors_quick_heading, 1), context.getString(Resources.string.editors_style_heading, 1))
            RibbonTool.HEADING_2 -> style(tool, context.getString(Resources.string.editors_quick_heading, 2), context.getString(Resources.string.editors_style_heading, 2))
            RibbonTool.NORMAL -> context.getString(Resources.string.editors_style_normal).let { style(tool, it, it) }
            RibbonTool.CURRENCY -> action(Resources.drawable.ic_editor_format_currency, Resources.string.editors_cells_format_currency) { setNumberFormatType(format.numberFormatAfter(tool)) }
            RibbonTool.PERCENT -> action(Resources.drawable.ic_editor_format_percent, Resources.string.editors_cells_format_percent) { setNumberFormatType(format.numberFormatAfter(tool)) }
            RibbonTool.FREEZE_ROW -> action(Resources.drawable.ic_editor_freeze, Resources.string.editors_quick_freeze_row) {
                if (format.isOn(tool)) freezePanes(0, 0) else runTool("freeze", "row")
            }
            RibbonTool.DUPLICATE_SLIDE -> icon(Resources.drawable.ic_editor_copy, Resources.string.editors_quick_duplicate_slide) { edit { duplicateSlide() } }
            RibbonTool.FUNCTIONS -> anchored(Resources.drawable.ic_editor_function, Resources.string.editors_functions) { host.run(tool, it) }
            RibbonTool.NEW_SLIDE -> anchored(Resources.drawable.ic_editor_slide_add, Resources.string.editors_slides_new) { host.run(tool, it) }
            RibbonTool.SLIDE_LAYOUT -> anchored(Resources.drawable.ic_editor_template, Resources.string.editors_slides_layout) { host.run(tool, it) }
            RibbonTool.TEXT_BOX -> anchored(Resources.drawable.ic_editor_text_box, Resources.string.editors_text_box) { host.run(tool, it) }
            RibbonTool.SHAPE -> anchored(Resources.drawable.ic_editor_shapes, Resources.string.editors_insert_shape) { host.run(tool, it) }
            RibbonTool.NOTES -> anchored(Resources.drawable.ic_editor_footnote, Resources.string.editors_slides_notes) { host.run(tool, it) }
            RibbonTool.TRANSITION -> anchored(Resources.drawable.ic_editor_transition_fade, Resources.string.editors_slides_transition) { host.run(tool, it) }
            RibbonTool.SHOW -> anchored(Resources.drawable.ic_editor_play, Resources.string.editors_slides_slideshow) { host.run(tool, it) }
            RibbonTool.DICTATE -> anchored(Resources.drawable.ic_editor_mic, Resources.string.editors_dictate) { host.run(tool, it) }
            RibbonTool.ASSIST -> {
                anchored(Resources.drawable.ic_editor_bolt, Resources.string.editors_quick_ai) { host.run(tool, it) }
                (getChildAt(childCount - 1) as ImageView).imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, Resources.color.editors_accent))
            }
        }
    }

    // A paragraph style by its short name, as there is no picture of it
    private fun LinearLayout.style(tool: RibbonTool, short: String, name: String) {
        toggle(short, { it.isOn(tool) }) { edit { setStyle(format.styleAfter(tool)) } }.apply {
            contentDescription = name
            maxLines = 1
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColorStateList(context, Resources.color.editors_tool_icon))
            TooltipCompat.setTooltipText(this, name)
        }
    }

    // Does what the toolbar's button does, and shows its state
    private fun LinearLayout.mirror(tool: RibbonTool, icon: Int, name: Int) {
        val source = host.button(tool)
        val view = icon(icon, name) {
            source?.performClick()
            mirrored.forEach { it() }
        }
        view.setOnLongClickListener {
            source?.performLongClick()
            mirrored.forEach { it() }
            true
        }
        mirrored += {
            view.isVisible = source?.visibility == View.VISIBLE
            view.isSelected = source?.isSelected == true
        }
    }

    private fun LinearLayout.anchored(icon: Int, name: Int, show: (View) -> Unit) {
        lateinit var view: View
        view = icon(icon, name) { show(view) }
    }

    private fun LinearLayout.choices(icon: Int, name: Int, fill: (Menu) -> Unit) = anchored(icon, name) { popup(it, fill) }

    protected fun popup(anchor: View, fill: (Menu) -> Unit) = PopupMenu(context, anchor).apply {
        fill(menu)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) setForceShowIcon(true)
    }.show()

    // Colors under their button, the current one in a line below its picture
    private fun LinearLayout.color(icon: Int, name: Int, none: Int?, current: (RibbonFormat) -> String, only: List<String>? = null, onColor: (String?) -> Unit) {
        lateinit var view: ImageView
        view = icon(icon, name) { showColors(view, name, none, current(format), only, onColor) }
        val line = ColorLine(density)
        view.foreground = line
        updaters += { line.color = current(it) }
    }

    private fun showColors(anchor: View, name: Int, none: Int?, current: String, only: List<String>?, onColor: (String?) -> Unit) {
        lateinit var window: PopupWindow
        val pick = { color: String? ->
            onColor(color)
            window.dismiss()
        }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(12), dp(4), dp(12), dp(8))
            setBackgroundResource(R.drawable.editor_popup_background)
            caption(name)
            if (only != null) {
                for (part in only.chunked((only.size + 1) / 2)) addView(LinearLayout(context).apply {
                    for (color in part) addView(View(context).apply {
                        background = InsetDrawable(swatchDrawable(context, color, color.equals(current, ignoreCase = true)), dp(6))
                        contentDescription = Accessibility.colorName(context, color)
                        setOnClickListener { pick(color.ifEmpty { null }) }
                    }, LinearLayout.LayoutParams(dp(48), dp(48)))
                })
            } else {
                val row = colorPicker.Row(name, none, {}, onMore = { window.dismiss() }) { pick(it) }
                row.mark(current)
                addView(row.view)
                colorPicker.load { colors ->
                    row.setColors(colors)
                    row.mark(current)
                }
            }
        }
        window = PopupWindow(content, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true)
        window.elevation = 8 * density
        window.showAsDropDown(anchor)
    }

    private companion object {
        val LINES = listOf(1.0, 1.15, 1.5, 2.0, 2.5, 3.0)
        val HIGHLIGHTS = FormatPanel.HIGHLIGHTS
    }
}

/** A line under a button's picture in the color it gives; none for an automatic one. */
private class ColorLine(private val density: Float) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var color = ""
        set(value) {
            field = value
            invalidateSelf()
        }

    override fun draw(canvas: Canvas) {
        val value = color.takeIf { it.length == 6 }?.toIntOrNull(16) ?: return
        paint.color = 0xFF000000.toInt() or value
        val bottom = bounds.bottom - 7 * density
        canvas.drawRoundRect(bounds.left + 13 * density, bottom - 3 * density, bounds.right - 13 * density, bottom, density, density, paint)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
