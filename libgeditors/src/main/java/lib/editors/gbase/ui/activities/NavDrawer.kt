package lib.editors.gbase.ui.activities

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.widget.TooltipCompat
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import lib.editors.gbase.R
import lib.editors.resources.R as Resources
import kotlin.math.abs

/**
 * A drawer at the start side of the documents', spreadsheets' and presentations' editors, as the
 * PDFs' one ([PdfNavDrawerUi]): a title, [tabs] and the list of the open one, made of [T], what the
 * document has. It is read again after changes, and the list is only made anew if it differs.
 */
internal abstract class NavDrawer<T : Any>(
    protected val activity: Activity,
    private val scope: CoroutineScope,
    title: Int,
    private val tabs: List<Int>
) {

    /** What the document has now; null if it can't tell. */
    protected abstract suspend fun load(): T?

    /** The open [tab]'s content, into [list]. */
    protected abstract fun build(data: T)

    /** Whether the list stays as it is although [new] differs: something is typed into it. */
    protected open fun keepsList(new: T): Boolean = false

    /** The tab, or the drawer, is left. */
    protected open fun onLeave() = Unit

    protected open fun onScroll() = Unit

    private val density = activity.resources.displayMetrics.density
    private val content: View = activity.findViewById(R.id.editorContent)
    protected val textColor = ContextCompat.getColor(activity, Resources.color.editors_icon)
    protected val accent = ContextCompat.getColor(activity, Resources.color.editors_accent)
    private val line = ContextCompat.getColor(activity, Resources.color.editors_bar_divider)

    var isOpen = false
        private set

    protected var tab = 0
        private set
    private var data: T? = null
    private var reading: Job? = null

    private val layer = FrameLayout(activity)
    private val shade = View(activity).apply {
        setBackgroundColor(ContextCompat.getColor(activity, Resources.color.editors_shade))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        setOnClickListener { close() }
        isVisible = false
    }

    protected val list = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(10), dp(8), dp(10), dp(24))
    }
    protected val scroll = ScrollView(activity).apply {
        addView(list)
        setOnScrollChangeListener { _, _, _, _, _ -> onScroll() }
    }

    /** Between the title and the tabs, for what always shows. */
    protected val top = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(10), 0, dp(10), 0)
    }

    private val header = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPaddingRelative(dp(16), dp(6), dp(4), dp(2))
        addView(text(activity.getString(title), 16f, bold = true, lines = 1), rest())
        addView(iconButton(Resources.drawable.ic_editor_close, Resources.string.editors_close) { close() })
    }

    private val chips = tabs.mapIndexed { index, name ->
        TextView(activity).apply {
            setText(name)
            textSize = 13f
            gravity = Gravity.CENTER
            minHeight = dp(40)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(6), 0, dp(6), 0)
            Accessibility.toggle(this)
            setOnClickListener { select(index) }
        }
    }

    private val pane = Pane(activity).apply {
        orientation = LinearLayout.VERTICAL
        isClickable = true
        Accessibility.pane(this, activity.getString(title))
        addView(header)
        addView(this@NavDrawer.top)
        addView(LinearLayout(activity).apply {
            setPadding(dp(10), dp(4), dp(10), dp(8))
            chips.forEachIndexed { index, chip -> addView(chip, rest().apply { if (index > 0) marginStart = dp(6) }) }
        })
        addView(View(activity).apply { setBackgroundColor(line) }, LinearLayout.LayoutParams(MATCH, maxOf(1, dp(1))))
        addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        isVisible = false
    }

    init {
        layer.addView(shade, FrameLayout.LayoutParams(MATCH, MATCH))
        layer.addView(pane, FrameLayout.LayoutParams(drawerWidth(), MATCH, Gravity.START))
        activity.addContentView(layer, ViewGroup.LayoutParams(MATCH, MATCH))
        // Over the document alone, also with the keyboard there
        content.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> if (isOpen) layer.post(::place) }
    }

    // ---------------------------------------------------------------------------------
    // Opening and closing

    fun open(tab: Int = this.tab) {
        val wasOpen = isOpen
        if (wasOpen && tab != this.tab) onLeave()
        this.tab = tab
        isOpen = true
        shade.isVisible = true
        pane.isVisible = true
        place()
        rebuild()
        refresh(0)
        if (!wasOpen) slideIn()
    }

    fun toggle() = if (isOpen) close() else open()

    fun close() {
        if (!isOpen) return
        onLeave()
        isOpen = false
        reading?.cancel()
        pane.findFocus()?.let {
            activity.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(it.windowToken, 0)
            it.clearFocus()
        }
        animator?.cancel()
        shade.isVisible = false
        pane.isVisible = false
        pane.translationX = 0f
    }

    fun back(): Boolean = isOpen.also { if (it) close() }

    /** What is typed into it goes to the document; whether there was something. */
    open fun keepTyped(): Boolean = false

    /** After a command: what it shows may have changed. */
    fun refresh(afterMs: Long = SETTLE_MS) {
        if (!isOpen) return
        reading?.cancel()
        reading = scope.launch {
            delay(afterMs)
            val new = load() ?: return@launch
            if (!isOpen || new == data) return@launch
            val stays = data != null && keepsList(new)
            data = new
            if (!stays) rebuild()
        }
    }

    fun covers(x: Float, y: Float): Boolean {
        if (!isOpen) return false
        val at = IntArray(2)
        shade.getLocationInWindow(at)
        return x >= at[0] && y >= at[1] && x < at[0] + shade.width && y < at[1] + shade.height
    }

    private fun select(index: Int) {
        if (index == tab) return
        onLeave()
        tab = index
        scroll.scrollTo(0, 0)
        rebuild()
    }

    protected fun rebuild() {
        chips.forEachIndexed { index, chip ->
            val isOn = index == tab
            chip.isSelected = isOn
            chip.setTypeface(null, if (isOn) Typeface.BOLD else Typeface.NORMAL)
            chip.setTextColor(if (isOn) ContextCompat.getColor(activity, Resources.color.editors_on_accent) else textColor)
            chip.background = rounded(20, if (isOn) accent else tint(0x18))
        }
        list.removeAllViews()
        data?.let(::build)
    }

    protected fun headerButton(icon: Int, name: Int, onClick: () -> Unit) = header.addView(iconButton(icon, name, onClick), header.childCount - 1)

    protected fun drawerWidth(): Int = dp(minOf(WIDTH_DP, (activity.resources.configuration.screenWidthDp - 48).coerceAtLeast(248)))

    private fun place() {
        if (!content.isLaidOut || !layer.isLaidOut) return
        val layerAt = IntArray(2)
        val contentAt = IntArray(2)
        layer.getLocationInWindow(layerAt)
        content.getLocationInWindow(contentAt)
        val top = contentAt[1] - layerAt[1]
        val bottom = (layer.height - top - content.height).coerceAtLeast(0)
        for (view in listOf(shade, pane)) view.layoutParams = (view.layoutParams as FrameLayout.LayoutParams).apply {
            topMargin = top
            bottomMargin = bottom
            if (view === pane) width = drawerWidth()
        }
    }

    private var animator: ValueAnimator? = null

    private fun slideIn() {
        animator?.cancel()
        val from = -drawerWidth() * 0.35f * pane.sideways
        pane.translationX = from
        pane.alpha = 0f
        animator = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = SLIDE_MS
            addUpdateListener {
                val left = it.animatedValue as Float
                pane.translationX = from * left
                pane.alpha = 1f - left
            }
            doOnEnd { pane.alpha = 1f }
            start()
        }
    }

    // ---------------------------------------------------------------------------------
    // What the lists are made of

    protected fun text(text: String, size: Float = 14f, bold: Boolean = false, color: Int = textColor, lines: Int = 2) = TextView(activity).apply {
        this.text = text
        textSize = size
        maxLines = lines
        ellipsize = TextUtils.TruncateAt.END
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setTextColor(color)
    }

    protected fun message(text: Int) = list.addView(text(activity.getString(text), lines = 8).apply {
        gravity = Gravity.CENTER
        setPadding(dp(16), dp(28), dp(16), dp(24))
    })

    protected fun row(onClick: (() -> Unit)?, fill: LinearLayout.() -> Unit) = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(48)
        if (onClick != null) {
            setBackgroundResource(R.drawable.editor_tool_background)
            setOnClickListener { onClick() }
        }
        fill()
    }.also { list.addView(it, LinearLayout.LayoutParams(MATCH, WRAP)) }

    /** Something with a frame, in the accent's color while it [isCurrent]. */
    protected fun card(isCurrent: Boolean, onClick: () -> Unit, fill: LinearLayout.() -> Unit) = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(8), dp(8), dp(8), dp(8))
        background = rounded(12, if (isCurrent) tint(0x16) else Color.TRANSPARENT).apply { setStroke(maxOf(1, dp(if (isCurrent) 2 else 1)), if (isCurrent) accent else line) }
        setOnClickListener { onClick() }
        fill()
    }.also { list.addView(it, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) }) }

    /** A picture and its name, for what the drawer does. */
    protected fun action(icon: Int, name: Int, onClick: () -> Unit) = row(onClick) {
        addView(ImageView(activity).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(accent)
        }, LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginStart = dp(8); marginEnd = dp(12) })
        addView(text(activity.getString(name)), rest())
    }

    protected fun mainButton(name: Int, onClick: () -> Unit) = list.addView(Button(activity, null, 0, R.style.EditorMainButton).apply {
        setText(name)
        gravity = Gravity.CENTER
        minHeight = dp(48)
        setOnClickListener { onClick() }
    }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8); bottomMargin = dp(4) })

    protected fun field(hint: Int, lines: Int) = EditText(activity).apply {
        setHint(hint)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        minLines = lines
        textSize = 15f
        gravity = Gravity.TOP or Gravity.START
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = rounded(12, Color.TRANSPARENT).apply { setStroke(maxOf(1, dp(1)), line) }
    }

    protected fun iconButton(icon: Int, name: Int, onClick: () -> Unit) = iconButton(icon, activity.getString(name)) { onClick() }

    protected fun iconButton(icon: Int, name: String, onClick: (View) -> Unit) = ImageView(activity).apply {
        setImageResource(icon)
        imageTintList = ContextCompat.getColorStateList(activity, Resources.color.editors_tool_icon)
        contentDescription = name
        TooltipCompat.setTooltipText(this, name)
        setBackgroundResource(R.drawable.editor_tool_background)
        // After the background, which has a padding of its own
        setPadding(dp(11), dp(11), dp(11), dp(11))
        setOnClickListener(onClick)
        layoutParams = LinearLayout.LayoutParams(dp(BUTTON_DP), dp(BUTTON_DP))
    }

    protected fun rounded(radiusDp: Int, color: Int) = GradientDrawable().apply {
        cornerRadius = radiusDp * density
        setColor(color)
    }

    protected fun tint(alpha: Int) = (accent and 0x00FFFFFF) or (alpha shl 24)

    protected fun rest() = LinearLayout.LayoutParams(0, WRAP, 1f)

    protected fun dp(value: Int) = (value * density).toInt()

    // Pushed back to its side, it closes
    private inner class Pane(context: Context) : LinearLayout(context) {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var velocity: VelocityTracker? = null
        val sideways get() = if (layoutDirection == View.LAYOUT_DIRECTION_RTL) -1 else 1

        init {
            val radius = dp(20).toFloat()
            val isRtl = activity.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
            background = GradientDrawable().apply {
                setColor(ContextCompat.getColor(context, Resources.color.editors_bar))
                setStroke(maxOf(1, dp(1)), line)
                cornerRadii = if (isRtl) floatArrayOf(radius, radius, 0f, 0f, 0f, 0f, radius, radius)
                else floatArrayOf(0f, 0f, radius, radius, radius, radius, 0f, 0f)
            }
            elevation = 8 * density
        }

        override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    velocity?.recycle()
                    velocity = VelocityTracker.obtain()
                }
                MotionEvent.ACTION_MOVE -> {
                    val pushed = (downX - event.rawX) * sideways
                    return pushed > slop && pushed > 2 * abs(event.rawY - downY)
                }
            }
            return false
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val moved = MotionEvent.obtain(event).apply { setLocation(event.rawX, event.rawY) }
            velocity?.addMovement(moved)
            moved.recycle()
            val pushed = ((downX - event.rawX) * sideways).coerceAtLeast(0f)
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> translationX = -pushed * sideways
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val isFast = velocity?.run {
                        computeCurrentVelocity(1000)
                        -xVelocity * sideways > FAST_DP * density
                    } == true
                    velocity?.recycle()
                    velocity = null
                    if (event.actionMasked == MotionEvent.ACTION_UP && (pushed > width / 3f || isFast && pushed > slop)) close()
                    else animate().translationX(0f).setDuration(SLIDE_MS)
                }
            }
            return true
        }
    }

    protected companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        private const val WIDTH_DP = 336
        const val BUTTON_DP = 44
        private const val SLIDE_MS = 160L
        private const val SETTLE_MS = 250L
        private const val FAST_DP = 500
    }
}
