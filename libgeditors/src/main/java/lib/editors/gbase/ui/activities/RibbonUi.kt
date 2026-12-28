package lib.editors.gbase.ui.activities

import android.app.Activity
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.PopupWindow
import android.widget.TextView
import androidx.appcompat.widget.TooltipCompat
import androidx.core.content.ContextCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import lib.editors.base.engine.Alignment
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorState
import lib.editors.gbase.R
import lib.editors.gbase.ribbon.Ribbon
import lib.editors.gbase.ribbon.RibbonFormat
import lib.editors.gbase.ribbon.RibbonKind
import lib.editors.gbase.ribbon.RibbonTab
import lib.editors.gbase.ribbon.RibbonTool
import lib.editors.gbase.tools.Steps
import lib.editors.resources.R as Resources

/**
 * The ribbon of wide windows ([Ribbon]): [tabs] go beside the document's name, [tools] under the
 * top bar. Tapping the open tab again hides its tools, for more room.
 */
internal class RibbonUi(
    private val activity: Activity,
    private val kind: RibbonKind,
    private val colorPicker: ColorPicker,
    private val host: Host,
    private val edit: (EditorDocument.() -> EditorState) -> Unit
) : PanelBuilder<RibbonFormat>(activity) {

    /** What the editor does for the ribbon. */
    interface Host {
        fun paste(textOnly: Boolean)
        fun chooseFont(current: String)
        fun chooseStyle(current: String)
        fun showFormat()
        fun showSpacing()
        /** The toolbar's button that does the same, with its state: the format brush, the pens. */
        fun button(tool: RibbonTool): View?
        /** The items of a tab other than the first one. */
        fun fillMenu(tab: RibbonTab, menu: Menu)
        fun showSumMenu(anchor: View)
        fun showDataMenu(anchor: View)
        /** Changes when the items of the tabs do. */
        fun menuState(): Any
    }

    private val preferences = activity.getSharedPreferences(PREFERENCES, Activity.MODE_PRIVATE)
    private var tab = RibbonTab.HOME
    private var open = preferences.getBoolean(OPEN, true)
    private var format = RibbonFormat()
    private var shownMenu: Any? = null
    private val mirrored = mutableListOf<() -> Unit>()

    val tabs: LinearLayout = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    private val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPaddingRelative(dp(8), 0, dp(8), 0)
    }
    val tools: View = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        setBackgroundColor(ContextCompat.getColor(context, Resources.color.editors_bar))
        elevation = 2 * density
        addView(row, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(HEIGHT_DP)))
        Accessibility.pane(this, context.getString(Resources.string.editors_ribbon))
    }

    /** Shown instead of the toolbar at the bottom. */
    var isShown = false
        set(value) {
            field = value
            tabs.isVisible = value
            tools.isVisible = value && open
            if (value) select(tab)
        }

    init {
        for (tab in Ribbon.tabs(kind)) {
            tabs.addView(TextView(context).apply {
                text = context.getString(name(tab).let { if (tab == RibbonTab.LAYOUT && kind == RibbonKind.SLIDES) Resources.string.editors_ribbon_design else it })
                tag = tab
                textSize = 14f
                gravity = Gravity.CENTER
                minHeight = dp(48)
                setPaddingRelative(dp(12), 0, dp(12), 0)
                setTextColor(ContextCompat.getColorStateList(context, Resources.color.editors_tool_icon))
                setBackgroundResource(R.drawable.editor_tool_background)
                Accessibility.toggle(this)
                setOnClickListener { onTab(tab) }
            })
        }
    }

    private fun onTab(chosen: RibbonTab) {
        open = chosen != tab || !open
        preferences.edit().putBoolean(OPEN, open).apply()
        tools.isVisible = open
        select(chosen)
    }

    private fun select(chosen: RibbonTab) {
        tab = chosen
        for (index in 0 until tabs.childCount) tabs.getChildAt(index).let { it.isSelected = it.tag == chosen && open }
        updaters.clear()
        mirrored.clear()
        row.removeAllViews()
        (tools as HorizontalScrollView).scrollTo(0, 0)
        if (chosen == RibbonTab.HOME) home() else menu(chosen)
        update(format)
    }

    fun update(newFormat: RibbonFormat) {
        format = newFormat
        if (!isShown) return
        updaters.forEach { it(newFormat) }
        mirrored.forEach { it() }
        if (tab != RibbonTab.HOME && host.menuState() != shownMenu) menu(tab)
    }

    /** The tab's items anew, after something they show changed without a command. */
    fun refresh() {
        if (isShown && tab != RibbonTab.HOME) menu(tab)
    }

    // ---------------------------------------------------------------------------------
    // The first tab

    private fun home() {
        for (tools in Ribbon.home(kind)) {
            val own = tools.filter { it in setOf(RibbonTool.FONT, RibbonTool.STYLE, RibbonTool.SIZE) }
            own.forEach { tool ->
                when (tool) {
                    RibbonTool.FONT -> field(FONT_DP, Resources.string.editors_format_font, { it.font }) { host.chooseFont(format.font) }
                    RibbonTool.STYLE -> field(FONT_DP, Resources.string.editors_format_style, { EditorTranslations.styleName(context, it.style) }) { host.chooseStyle(format.style) }
                    else -> size()
                }
            }
            if (tools.size > own.size) row.cluster { (tools - own.toSet()).forEach { tool(it) } }
        }
    }

    // Tools side by side, a line after them
    private fun LinearLayout.cluster(build: LinearLayout.() -> Unit) {
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            build()
            // As small as in the toolbar: panels, with room for them, draw them larger
            for (tool in children) (tool as? ImageView)?.setPadding(dp(12), dp(12), dp(12), dp(12))
        })
        addView(View(context).apply { setBackgroundColor(ContextCompat.getColor(context, Resources.color.editors_sheet_header_line)) },
            LinearLayout.LayoutParams(dp(1), dp(24)).apply { marginStart = dp(4); marginEnd = dp(4) })
    }

    private fun field(widthDp: Int, name: Int, value: (RibbonFormat) -> String, onClick: () -> Unit) {
        val view = row.selector(name, { value(it).ifEmpty { "—" } }, onClick)
        view.textSize = 14f
        view.minHeight = 0
        view.layoutParams = LinearLayout.LayoutParams(dp(widthDp), dp(40)).apply { marginEnd = dp(8) }
    }

    private fun size() {
        fun step(up: Boolean) = Ribbon.nextSize(format.size, up).let { if (it > 0) edit { setFontSize(it) } }
        row.cluster {
            button("−") { step(up = false) }.contentDescription = context.getString(Resources.string.editors_format_size_down)
            val value = button("—") {}
            value.setOnClickListener { sizes(value) }
            updaters += {
                value.text = if (it.size > 0) Steps.text(it.size) else "—"
                value.contentDescription = context.getString(Resources.string.editors_format_size) + " " + value.text
            }
            button("+") { step(up = true) }.contentDescription = context.getString(Resources.string.editors_format_size_up)
        }
    }

    private fun sizes(anchor: View) = popup(anchor) { menu ->
        for (size in Ribbon.SIZES) menu.item(size.toString()) { edit { setFontSize(size.toDouble()) } }
    }

    private fun LinearLayout.tool(tool: RibbonTool) {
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

    private fun popup(anchor: View, fill: (Menu) -> Unit) = PopupMenu(context, anchor).apply {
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

    // ---------------------------------------------------------------------------------
    // The other tabs: what the menus have, as buttons with their names

    private fun menu(tab: RibbonTab) {
        shownMenu = host.menuState()
        row.removeAllViews()
        val menu = PopupMenu(context, tabs).menu
        host.fillMenu(tab, menu)
        for (index in 0 until menu.size()) menu.getItem(index).takeIf { it.isVisible }?.let { labeled(menu, it) }
    }

    private fun labeled(menu: Menu, item: MenuItem) {
        row.addView(TextView(context).apply {
            text = item.title
            textSize = 14f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(40)
            setPaddingRelative(dp(10), 0, dp(if (item.hasSubMenu()) 2 else 12), 0)
            compoundDrawablePadding = dp(6)
            setTextColor(ContextCompat.getColorStateList(context, Resources.color.editors_tool_icon))
            setBackgroundResource(R.drawable.editor_tool_background)
            val arrow = if (item.hasSubMenu()) ContextCompat.getDrawable(context, Resources.drawable.ic_editor_dropdown) else null
            setCompoundDrawablesRelativeWithIntrinsicBounds(item.icon, null, arrow, null)
            isEnabled = item.isEnabled
            if (item.isCheckable) {
                Accessibility.toggle(this)
                isSelected = item.isChecked
            }
            TooltipCompat.setTooltipText(this, item.title)
            setOnClickListener { if (item.hasSubMenu()) submenu(this, menu, item) else menu.performIdentifierAction(item.itemId, 0) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(4) })
    }

    private fun submenu(anchor: View, menu: Menu, item: MenuItem) = popup(anchor) { popup ->
        val items = item.subMenu ?: return@popup
        for (index in 0 until items.size()) {
            val entry = items.getItem(index)
            popup.item(entry.title ?: "") { menu.performIdentifierAction(entry.itemId, 0) }.apply {
                icon = entry.icon
                if (entry.isCheckable) checked(entry.isChecked)
                isEnabled = entry.isEnabled
            }
        }
    }

    companion object {
        fun name(tab: RibbonTab): Int = when (tab) {
            RibbonTab.HOME -> Resources.string.editors_ribbon_home
            RibbonTab.INSERT -> Resources.string.editors_insert
            RibbonTab.LAYOUT -> Resources.string.editors_ribbon_layout
            RibbonTab.DATA -> Resources.string.editors_ribbon_data
            RibbonTab.REVIEW -> Resources.string.editors_ribbon_review
        }

        private const val PREFERENCES = "lib.editors.ribbon"
        private const val OPEN = "open"
        private const val HEIGHT_DP = 48
        private const val FONT_DP = 148
        private val LINES = listOf(1.0, 1.15, 1.5, 2.0, 2.5, 3.0)
        private val HIGHLIGHTS = FormatPanel.HIGHLIGHTS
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
