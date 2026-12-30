package lib.editors.gbase.ui.activities

import android.app.Activity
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
import android.widget.TextView
import androidx.appcompat.widget.TooltipCompat
import androidx.core.content.ContextCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorState
import lib.editors.gbase.R
import lib.editors.gbase.ribbon.Ribbon
import lib.editors.gbase.ribbon.RibbonFormat
import lib.editors.gbase.ribbon.RibbonKind
import lib.editors.gbase.ribbon.RibbonPlace
import lib.editors.gbase.ribbon.RibbonTab
import lib.editors.gbase.ribbon.RibbonTool
import lib.editors.gbase.tools.Steps
import lib.editors.resources.R as Resources

/**
 * The ribbon ([Ribbon]). On wide windows its [tabs] go beside the document's name and its [tools]
 * under the top bar; on phones both are in a bar at the bottom ([RibbonPlace]). Tapping the open tab
 * again hides its tools, for more room.
 */
internal class RibbonUi(
    private val activity: Activity,
    kind: RibbonKind,
    colorPicker: ColorPicker,
    private val host: Host,
    edit: (EditorDocument.() -> EditorState) -> Unit,
    /** On phones: back to the toolbar at the bottom. */
    private val onFold: () -> Unit
) : RibbonButtons(activity, kind, colorPicker, host, edit) {

    /** What the editor does for the ribbon. */
    interface Host : RibbonButtons.Host {
        fun chooseFont(current: String)
        fun chooseStyle(current: String)
        /** The items of a tab other than the first one. */
        fun fillMenu(tab: RibbonTab, menu: Menu)
        /** Changes when the items of the tabs do. */
        fun menuState(): Any
    }

    private val preferences = activity.getSharedPreferences(PREFERENCES, Activity.MODE_PRIVATE)
    private var tab = RibbonTab.HOME
    private var open = preferences.getBoolean(OPEN, true)
    private var shownMenu: Any? = null

    private val tabs: LinearLayout = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    private val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPaddingRelative(dp(8), 0, dp(8), 0)
    }
    private val tools: View = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        setBackgroundColor(ContextCompat.getColor(context, Resources.color.editors_bar))
        elevation = 2 * density
        addView(row, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(HEIGHT_DP)))
        Accessibility.pane(this, context.getString(Resources.string.editors_ribbon))
    }

    // Phones: in the place of the toolbar at the bottom
    private val bar = LinearLayout(context).apply {
        setBackgroundColor(ContextCompat.getColor(context, Resources.color.editors_bar))
        elevation = 4 * density
        // Taps between its buttons aren't the document's
        isClickable = true
    }

    /** Where it is; anywhere, it is shown instead of the toolbar at the bottom. */
    var place = RibbonPlace.NONE
        set(value) {
            if (field == value) return
            field = value
            for (view in listOf(tabs, tools, bar)) (view.parent as? ViewGroup)?.removeView(view)
            bar.removeAllViews()
            val root = activity.findViewById<ViewGroup>(R.id.editorRoot)
            val topBar = activity.findViewById<ViewGroup>(R.id.editorTopBar)
            when (value) {
                RibbonPlace.NONE -> return
                RibbonPlace.TOP -> {
                    topBar.addView(tabs, topBar.indexOfChild(activity.findViewById(R.id.editorTopButtons)))
                    root.addView(tools, root.indexOfChild(topBar) + 1, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                }
                else -> {
                    fill(isStacked = value == RibbonPlace.STACKED)
                    // After the toolbar, so that the bars above that one are above this one too
                    root.addView(bar, root.indexOfChild(activity.findViewById(R.id.editorToolbar)) + 1,
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                }
            }
            tools.isVisible = isOpen
            select(tab)
        }

    private val isOnPhone get() = place == RibbonPlace.STACKED || place == RibbonPlace.IN_LINE

    // On phones it is folded as a whole
    private val isOpen get() = open || isOnPhone

    private fun fill(isStacked: Boolean) {
        val fold = LinearLayout(context).apply { icon(Resources.drawable.ic_editor_down, Resources.string.editors_ribbon_fold) { onFold() }.setPadding(dp(12), dp(12), dp(12), dp(12)) }
        fun rest() = LinearLayout.LayoutParams(0, dp(HEIGHT_DP), 1f)
        val wrap = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(HEIGHT_DP))
        bar.orientation = if (isStacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        if (isStacked) {
            bar.addView(LinearLayout(context).apply {
                addView(HorizontalScrollView(context).apply {
                    isHorizontalScrollBarEnabled = false
                    addView(tabs, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
                }, rest())
                addView(fold, wrap)
            })
            bar.addView(tools, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(HEIGHT_DP)))
        } else {
            bar.addView(tabs, wrap)
            bar.addView(tools, rest())
            bar.addView(fold, LinearLayout.LayoutParams(wrap))
        }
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
        if (isOnPhone) {
            if (chosen == tab) onFold() else select(chosen)
            return
        }
        open = chosen != tab || !open
        preferences.edit().putBoolean(OPEN, open).apply()
        tools.isVisible = open
        select(chosen)
    }

    private fun select(chosen: RibbonTab) {
        tab = chosen
        for (index in 0 until tabs.childCount) tabs.getChildAt(index).let { it.isSelected = it.tag == chosen && isOpen }
        updaters.clear()
        mirrored.clear()
        row.removeAllViews()
        (tools as HorizontalScrollView).scrollTo(0, 0)
        if (chosen == RibbonTab.HOME) home() else menu(chosen)
        update(format)
    }

    fun update(newFormat: RibbonFormat) {
        format = newFormat
        if (place == RibbonPlace.NONE) return
        updaters.forEach { it(newFormat) }
        mirrored.forEach { it() }
        if (tab != RibbonTab.HOME && host.menuState() != shownMenu) menu(tab)
    }

    /** The tab's items anew, after something they show changed without a command. */
    fun refresh() {
        if (place != RibbonPlace.NONE && tab != RibbonTab.HOME) menu(tab)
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
    }
}
