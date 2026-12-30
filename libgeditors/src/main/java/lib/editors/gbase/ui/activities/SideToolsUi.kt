package lib.editors.gbase.ui.activities

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.widget.TooltipCompat
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import lib.editors.gbase.R
import lib.editors.gbase.sidebar.RAIL_DP
import lib.editors.gbase.sidebar.SideDrawer
import lib.editors.gbase.sidebar.SideGroup
import lib.editors.gbase.sidebar.SideTab
import lib.editors.gbase.sidebar.SideTool
import lib.editors.gbase.sidebar.sameTools
import lib.editors.gbase.sidebar.shown
import lib.editors.gbase.sidebar.sideColumns
import lib.editors.gbase.sidebar.sideDocked
import lib.editors.gbase.sidebar.sideDrawerWidth
import lib.editors.resources.R as Resources
import kotlin.math.abs

/**
 * The tools at the side, all of them by their names: at the end edge a bar of themes (insert,
 * review, ...), each opening a drawer with its tools in groups. The bar has its own place beside
 * the document while one edits; the drawer goes over the document, or beside it in low and wide
 * windows, where the toolbars would leave little of it. While one reads there is only a mark at
 * the edge that opens them, and so there is when the bar is hidden.
 */
internal class SideToolsUi(private val activity: Activity, private val host: Host) {

    interface Host {
        fun tabs(): List<SideTab>

        /** The theme's tools as they are now. */
        fun groups(tab: SideTab): List<SideGroup>

        /** What goes above the tools of the theme (font, size, ...); the same view while it stays open. */
        fun header(tab: SideTab): View?

        /** Whether there are tools now: not while one writes with the pens, or before a document is there. */
        val isUsable: Boolean

        /** The bar has its place beside the document; reading, there is only the mark. */
        val isEditing: Boolean

        /** Looks a tool up by its name. */
        fun search()

        /** The drawer opened or closed. */
        fun onOpened(open: Boolean)
    }

    private val density = activity.resources.displayMetrics.density
    private val preferences = activity.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val drawer = SideDrawer().apply { isHidden = preferences.getBoolean(HIDDEN, false) }

    private val content: View = activity.findViewById(R.id.editorContent)
    // The place of the bar (and of the drawer beside the document), which are over it
    private val space: View = activity.findViewById(R.id.editorToolSpace)
    private val layer = FrameLayout(activity)

    val isOpen get() = drawer.open != null

    // ---------------------------------------------------------------------------------
    // Views

    private val shade = View(activity).apply {
        setBackgroundColor(ContextCompat.getColor(activity, Resources.color.editors_shade))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        setOnClickListener { close() }
        isVisible = false
    }

    private val themes = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

    private val rail = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply { setColor(ContextCompat.getColor(activity, Resources.color.editors_bar)) }
        isClickable = true
        addView(ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
            addView(themes)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(theme(Resources.drawable.ic_editor_chevron_right, activity.getString(Resources.string.editors_side_hide)) { hide() })
        isVisible = false
    }

    // Between the bar and the document
    private val edge = View(activity).apply {
        setBackgroundColor(ContextCompat.getColor(activity, Resources.color.editors_bar_divider))
        isVisible = false
    }

    private val title = TextView(activity).apply {
        textSize = 18f
        setTypeface(typeface, Typeface.BOLD)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }
    private val above = FrameLayout(activity)
    private val list = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(8), 0, dp(8), dp(24))
    }
    private val scroll = ScrollView(activity).apply {
        addView(LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(above)
            addView(list)
        })
    }

    private val pane = Pane(activity).apply {
        orientation = LinearLayout.VERTICAL
        isClickable = true
        addView(LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(16), dp(4), dp(4), 0)
            addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(headerButton(Resources.drawable.ic_editor_bolt, Resources.string.editors_command) { host.search() })
            addView(headerButton(Resources.drawable.ic_editor_close, Resources.string.editors_side_close) { close() })
        })
        addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        isVisible = false
    }

    private val mark = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(44)
        setPaddingRelative(dp(12), 0, dp(10), 0)
        val color = ContextCompat.getColor(activity, Resources.color.editors_on_accent)
        addView(ImageView(activity).apply {
            setImageResource(Resources.drawable.ic_editor_tools)
            imageTintList = ColorStateList.valueOf(color)
        }, LinearLayout.LayoutParams(dp(22), dp(22)))
        addView(TextView(activity).apply {
            setText(Resources.string.editors_side_tools)
            textSize = 14f
            setTextColor(color)
            setTypeface(typeface, Typeface.BOLD)
            setPaddingRelative(dp(8), 0, 0, 0)
        })
        background = rounded(dp(22).toFloat(), ContextCompat.getColor(activity, Resources.color.editors_accent), outlined = false)
        elevation = 6 * density
        contentDescription = activity.getString(Resources.string.editors_side_tools)
        setOnClickListener { open() }
        isVisible = false
    }

    init {
        layer.addView(shade, FrameLayout.LayoutParams(MATCH, MATCH))
        layer.addView(pane, FrameLayout.LayoutParams(dp(1), MATCH, Gravity.END))
        layer.addView(rail, FrameLayout.LayoutParams(dp(RAIL_DP), MATCH, Gravity.END))
        layer.addView(edge, FrameLayout.LayoutParams(maxOf(1, dp(1)), MATCH, Gravity.END))
        layer.addView(mark, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.BOTTOM))
        activity.addContentView(layer, ViewGroup.LayoutParams(MATCH, MATCH))
        content.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> layer.post(::place) }
    }

    // ---------------------------------------------------------------------------------
    // What shows

    /** After another state of the document, or when editing or the pens start or end. */
    fun update() {
        if (activity.isDestroyed) return
        drawer.setTabs(host.tabs())
        if (!host.isUsable && drawer.open != null) return close()
        show()
    }

    fun open(tab: SideTab? = null) = changing {
        if (tab == null) drawer.show() else if (drawer.open != tab) drawer.tap(tab)
        // The tools take the keyboard's room
        activity.currentFocus?.let { activity.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(it.windowToken, 0) }
    }

    fun close() = changing { drawer.close() }

    /** Back closes the tools first; whether there were any. */
    fun back(): Boolean = isOpen.also { if (it) close() }

    /** The bar goes out of the way until the mark is touched. */
    private fun hide() {
        preferences.edit().putBoolean(HIDDEN, true).apply()
        changing { drawer.isHidden = true }
    }

    /** The first time with a kind of document its tools show by themselves. */
    fun showOnce(kind: String) {
        if (preferences.getBoolean(SEEN + kind, false)) return
        preferences.edit().putBoolean(SEEN + kind, true).apply()
        if (!drawer.isHidden) open()
    }

    private fun changing(change: () -> Unit) {
        val before = drawer.open
        change()
        show()
        if ((before != null) != isOpen) {
            host.onOpened(isOpen)
            slide(isOpen)
        }
    }

    private var isDocked = false

    private fun show() {
        val configuration = activity.resources.configuration
        val usable = host.isUsable
        isDocked = sideDocked(configuration.screenWidthDp, configuration.screenHeightDp)
        drawer.docked = isDocked && host.isEditing
        val open = drawer.open
        val hasRail = usable && (open != null || host.isEditing && !drawer.isHidden)
        rail.isVisible = hasRail
        edge.isVisible = hasRail
        pane.isVisible = usable && open != null
        shade.isVisible = usable && open != null && !drawer.docked
        mark.isVisible = usable && !hasRail
        if (hasRail) showThemes()
        if (open != null) showTools(open)
        // Beside the document while one edits; reading, it stays as it is
        val width = if (!hasRail || !host.isEditing) 0 else dp(RAIL_DP) + if (drawer.docked && open != null) paneWidth() else 0
        if (space.isVisible != width > 0 || space.layoutParams.width != width) {
            space.isVisible = width > 0
            space.updateLayoutParams { this.width = width }
        }
        place()
    }

    private fun paneWidth() = dp(sideDrawerWidth(activity.resources.configuration.screenWidthDp))

    // Over the document's place in the window, whatever is above and under it
    private fun place() {
        if (!content.isLaidOut || !layer.isLaidOut) return
        val at = IntArray(2)
        layer.getLocationInWindow(at)
        val top = -at[1]
        val start = -at[0]
        content.getLocationInWindow(at)
        val above = top + at[1]
        val below = layer.height - above - content.height
        val after = if (layer.layoutDirection == View.LAYOUT_DIRECTION_RTL) start + at[0] else layer.width - (start + at[0]) - content.width
        val railWidth = dp(RAIL_DP)
        shade.setMargins(above, below, 0)
        rail.setMargins(above, below, after)
        edge.setMargins(above, below, after + railWidth - edge.layoutParams.width)
        pane.setMargins(above, below, after + railWidth, paneWidth())
        mark.setMargins(0, below + (content.height * MARK_AT).toInt(), after)
    }

    private fun View.setMargins(top: Int, bottom: Int, end: Int, width: Int? = null) {
        val params = layoutParams as FrameLayout.LayoutParams
        if (params.topMargin == top && params.bottomMargin == bottom && params.marginEnd == end && (width == null || params.width == width)) return
        params.topMargin = top
        params.bottomMargin = bottom
        params.marginEnd = end
        if (width != null) params.width = width
        layoutParams = params
    }

    /** Whether a touch there is for the tools, over the document. */
    fun covers(x: Float, y: Float): Boolean {
        val at = IntArray(2)
        return listOf(shade, pane, rail, mark).any { view ->
            view.isVisible && run {
                view.getLocationInWindow(at)
                x >= at[0] && y >= at[1] && x < at[0] + view.width && y < at[1] + view.height
            }
        }
    }

    /** The mark goes with the bars that leave while one reads: 1 all there, 0 gone. */
    fun onBars(part: Float) {
        mark.translationX = (1 - part) * mark.width * if (layer.layoutDirection == View.LAYOUT_DIRECTION_RTL) -1 else 1
    }

    // ---------------------------------------------------------------------------------
    // Themes

    private var shownTabs: List<SideTab> = emptyList()

    private fun showThemes() {
        if (shownTabs != drawer.tabs) {
            shownTabs = drawer.tabs
            themes.removeAllViews()
            for (tab in shownTabs) themes.addView(theme(icon(tab), activity.getString(name(tab))) { changing { drawer.tap(tab) } })
        }
        shownTabs.forEachIndexed { index, tab -> themes.getChildAt(index).isSelected = tab == drawer.open }
    }

    private fun theme(icon: Int, label: String, onClick: () -> Unit) = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        minimumHeight = dp(54)
        setPadding(dp(1), dp(5), dp(1), dp(5))
        setBackgroundResource(R.drawable.editor_tool_background)
        addView(ImageView(context).apply {
            setImageResource(icon)
            imageTintList = ContextCompat.getColorStateList(context, Resources.color.editors_tool_icon)
        }, LinearLayout.LayoutParams(dp(22), dp(22)))
        addView(TextView(context).apply {
            text = label
            textSize = 10f
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(ContextCompat.getColorStateList(context, Resources.color.editors_tool_icon))
            setPadding(0, dp(2), 0, 0)
        }, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT))
        // Its own words: the toolbar's buttons have some of these names
        contentDescription = activity.getString(Resources.string.editors_side_theme, label)
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    // ---------------------------------------------------------------------------------
    // Tools

    private var shownTab: SideTab? = null
    private var shownGroups: List<SideGroup> = emptyList()
    private var shownColumns = 0
    private val tiles = mutableListOf<Tile>()

    private fun showTools(tab: SideTab) {
        val groups = host.groups(tab).shown()
        val columns = sideColumns(paneWidth() / density, activity.resources.configuration.fontScale)
        val another = tab != shownTab
        if (another) {
            shownTab = tab
            title.setText(name(tab))
            Accessibility.pane(pane, title.text.toString())
            above.removeAllViews()
            host.header(tab)?.let { header ->
                (header.parent as? ViewGroup)?.removeView(header)
                above.addView(header)
            }
        }
        if (another || columns != shownColumns || !sameTools(groups, shownGroups)) build(groups, columns)
        else groups.flatMap { it.tools }.forEachIndexed { index, tool -> tiles[index].show(tool) }
        shownGroups = groups
        shownColumns = columns
        if (another) scroll.scrollTo(0, 0)
    }

    private fun build(groups: List<SideGroup>, columns: Int) {
        list.removeAllViews()
        tiles.clear()
        for (group in groups) {
            list.addView(TextView(activity).apply {
                text = group.title
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(activity, Resources.color.editors_accent))
                setPaddingRelative(dp(8), dp(14), dp(8), dp(4))
            })
            for (row in group.tools.chunked(columns)) list.addView(LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                row.forEach { tool ->
                    val tile = Tile(group.nameOf(tool)).also { it.show(tool) }
                    tiles += tile
                    addView(tile.view, LinearLayout.LayoutParams(0, MATCH, 1f))
                }
                repeat(columns - row.size) { addView(View(activity), LinearLayout.LayoutParams(0, 1, 1f)) }
            })
        }
    }

    private inner class Tile(private val name: String) {
        private lateinit var tool: SideTool
        private val icon = ImageView(activity).apply { imageTintList = ContextCompat.getColorStateList(activity, Resources.color.editors_tool_icon) }
        private val label = TextView(activity).apply {
            textSize = 12f
            gravity = Gravity.CENTER_HORIZONTAL
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(ContextCompat.getColorStateList(activity, Resources.color.editors_tool_icon))
            setPadding(0, dp(4), 0, 0)
        }
        val view: View = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            minimumHeight = dp(72)
            setPadding(dp(4), dp(10), dp(4), dp(8))
            setBackgroundResource(R.drawable.editor_tool_background)
            addView(icon, LinearLayout.LayoutParams(dp(26), dp(26)))
            addView(label, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT))
            setOnClickListener {
                val used = tool
                changing { drawer.used(used.stays) }
                used.run()
            }
        }

        fun show(new: SideTool) {
            if (!::tool.isInitialized) {
                icon.setImageResource(new.icon)
                label.text = new.label
                view.contentDescription = name
                TooltipCompat.setTooltipText(view, name)
                if (new.isOn != null) Accessibility.toggle(view)
            }
            tool = new
            view.isSelected = new.isOn == true
            view.isEnabled = new.isEnabled
            icon.isEnabled = new.isEnabled
            label.isEnabled = new.isEnabled
        }
    }

    // ---------------------------------------------------------------------------------

    private fun headerButton(icon: Int, label: Int, onClick: () -> Unit) = ImageView(activity).apply {
        setImageResource(icon)
        imageTintList = ContextCompat.getColorStateList(activity, Resources.color.editors_tool_icon)
        contentDescription = activity.getString(label)
        setPadding(dp(12), dp(12), dp(12), dp(12))
        setBackgroundResource(R.drawable.editor_tool_background)
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
    }

    private fun rounded(radius: Float, color: Int, outlined: Boolean) = GradientDrawable().apply {
        setColor(color)
        if (outlined) setStroke(maxOf(1, dp(1)), ContextCompat.getColor(activity, Resources.color.editors_bar_divider))
        val rtl = activity.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        cornerRadii = if (rtl) floatArrayOf(0f, 0f, radius, radius, radius, radius, 0f, 0f) else floatArrayOf(radius, radius, 0f, 0f, 0f, 0f, radius, radius)
    }

    // It comes from the edge and goes back there
    private var moving: ValueAnimator? = null

    private fun slide(open: Boolean) {
        moving?.cancel()
        if (!open) {
            pane.translationX = 0f
            return
        }
        val from = paneWidth() * SLIDE_PART * pane.sideways
        pane.translationX = from
        pane.alpha = 0f
        moving = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = SLIDE_MS
            addUpdateListener {
                val left = it.animatedValue as Float
                pane.translationX = from * left
                pane.alpha = 1 - left
            }
            doOnEnd { pane.alpha = 1f }
            start()
        }
    }

    /** The drawer, which a finger can push back to the edge. */
    private inner class Pane(context: Context) : LinearLayout(context) {

        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var speed: VelocityTracker? = null

        val sideways get() = if (layoutDirection == View.LAYOUT_DIRECTION_RTL) -1 else 1

        init {
            background = rounded(dp(20).toFloat(), ContextCompat.getColor(context, Resources.color.editors_bar), outlined = true)
            elevation = 8 * density
        }

        override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    speed = VelocityTracker.obtain()
                }
                MotionEvent.ACTION_MOVE -> {
                    val along = (event.rawX - downX) * sideways
                    if (along > slop && along > 2 * abs(event.rawY - downY)) return true
                }
            }
            return false
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            speed?.addMovement(MotionEvent.obtain(event).apply { setLocation(event.rawX, event.rawY) })
            val along = ((event.rawX - downX) * sideways).coerceAtLeast(0f)
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> translationX = along * sideways
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val fast = speed?.run {
                        computeCurrentVelocity(1000)
                        xVelocity * sideways > FAST_DP * density
                    } == true
                    speed?.recycle()
                    speed = null
                    if (event.actionMasked == MotionEvent.ACTION_UP && (along > width / 3f || fast && along > slop)) close()
                    else animate().translationX(0f).setDuration(SLIDE_MS)
                }
            }
            return true
        }
    }

    private fun dp(value: Int) = (value * density).toInt()

    companion object {
        private const val PREFERENCES = "lib.editors.side"
        private const val HIDDEN = "hidden"
        private const val SEEN = "seen_"
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val SLIDE_MS = 160L
        private const val SLIDE_PART = 0.35f
        private const val FAST_DP = 500
        // The mark's place from the document's end: over the toolbar, under a thumb
        private const val MARK_AT = 0.24f

        fun name(tab: SideTab): Int = when (tab) {
            SideTab.TABLE -> Resources.string.editors_side_table
            SideTab.DRAWING -> Resources.string.editors_side_drawing
            SideTab.HOME -> Resources.string.editors_ribbon_home
            SideTab.INSERT -> Resources.string.editors_insert
            SideTab.PAGE -> Resources.string.editors_side_page
            SideTab.REFERENCES -> Resources.string.editors_side_references
            SideTab.FORMULAS -> Resources.string.editors_side_formulas
            SideTab.DATA -> Resources.string.editors_data
            SideTab.DESIGN -> Resources.string.editors_side_design
            SideTab.EFFECTS -> Resources.string.editors_side_effects
            SideTab.SHOW -> Resources.string.editors_side_show
            SideTab.REVIEW -> Resources.string.editors_side_review
            SideTab.MARK -> Resources.string.editors_side_mark
            SideTab.EDIT -> Resources.string.editors_side_edit
            SideTab.FORMS -> Resources.string.editors_side_forms
            SideTab.SIGN -> Resources.string.editors_side_sign
            SideTab.PAGES -> Resources.string.editors_side_pages
            SideTab.PROTECT -> Resources.string.editors_side_protect
            SideTab.CONVERT -> Resources.string.editors_side_convert
            SideTab.VIEW -> Resources.string.editors_side_view
            SideTab.ASSISTANT -> Resources.string.editors_side_assistant
            SideTab.FILE -> Resources.string.editors_side_file
        }

        fun icon(tab: SideTab): Int = when (tab) {
            SideTab.TABLE -> Resources.drawable.ic_editor_table
            SideTab.DRAWING -> Resources.drawable.ic_editor_shape
            SideTab.HOME -> Resources.drawable.ic_editor_format_text
            SideTab.INSERT -> Resources.drawable.ic_editor_insert
            SideTab.PAGE -> Resources.drawable.ic_editor_page_setup
            SideTab.REFERENCES -> Resources.drawable.ic_editor_table_contents
            SideTab.FORMULAS -> Resources.drawable.ic_editor_sum
            SideTab.DATA -> Resources.drawable.ic_editor_filter
            SideTab.DESIGN -> Resources.drawable.ic_editor_palette
            SideTab.EFFECTS -> Resources.drawable.ic_editor_animation
            SideTab.SHOW -> Resources.drawable.ic_editor_slideshow
            SideTab.REVIEW -> Resources.drawable.ic_editor_review
            SideTab.MARK -> Resources.drawable.ic_editor_marker
            SideTab.EDIT -> Resources.drawable.ic_editor_edit_text
            SideTab.FORMS -> Resources.drawable.ic_editor_field
            SideTab.SIGN -> Resources.drawable.ic_editor_sign
            SideTab.PAGES -> Resources.drawable.ic_editor_pages
            SideTab.PROTECT -> Resources.drawable.ic_editor_lock
            SideTab.CONVERT -> Resources.drawable.ic_editor_convert
            SideTab.VIEW -> Resources.drawable.ic_editor_view
            SideTab.ASSISTANT -> Resources.drawable.ic_editor_assistant
            SideTab.FILE -> Resources.drawable.ic_editor_file
        }
    }
}
