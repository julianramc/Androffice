package lib.editors.gbase.ui.activities

import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.Typeface
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import lib.editors.gbase.R
import lib.editors.gbase.reader.Chapter
import lib.editors.gbase.reader.ReadingBars
import lib.editors.gbase.reader.chapterAt
import lib.editors.gbase.ui.views.DocumentView
import kotlin.math.roundToInt
import lib.editors.resources.R as Resources

/**
 * Reading with the whole screen: the bars above and below the document go while reading on and
 * come back when scrolling back or with a tap ([ReadingBars]). Scrolling shows a pill at the end
 * side with the page and how many there are; dragged, it goes to any page and tells its chapter.
 */
internal class ReadingUi(
    private val activity: Activity,
    private val scope: CoroutineScope,
    private val documentView: DocumentView,
    /** Whether the document is only read now: nothing is edited, searched or shown over it. */
    private val isReading: () -> Boolean,
    private val chapters: suspend () -> List<Chapter>,
    /** How much of the bars is seen now, from 0 to 1: what goes with them. */
    private val onBars: (Float) -> Unit = {}
) {

    private val density = activity.resources.displayMetrics.density
    private val topBar = activity.findViewById<View>(R.id.editorTopBar)
    private val toolbar = activity.findViewById<View>(R.id.editorToolbar)
    private val bars = ReadingBars(HIDE_AFTER_DP * density)

    // How much of the bars is seen, from 0 to 1
    private var seen = 1f
    private var moving: ValueAnimator? = null

    private var known: List<Chapter> = emptyList()
    private var loading: Job? = null
    private var leaving: Job? = null
    private var isDragged = false
    private var shownPage = -1

    private val chapter = label().apply {
        maxWidth = (CHAPTER_WIDTH_DP * density).toInt()
        setSingleLine()
        ellipsize = android.text.TextUtils.TruncateAt.END
        isVisible = false
    }
    private val page = label().apply { setTypeface(typeface, Typeface.BOLD) }

    // Pages have their own actions for screen readers, and going to a page is in the top bar
    private val pill = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        isVisible = false
        clipToPadding = false
        val margin = dp(8)
        setPadding(margin, margin, margin, margin)
        addView(chapter, wrapped().apply { marginEnd = margin })
        addView(page, wrapped())
        setOnTouchListener { _, event -> drag(event) }
    }

    init {
        (documentView.parent as ViewGroup).addView(pill, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END))
        documentView.onScrolledByHand = { dy, position, end ->
            update()
            if (bars.onScroll(dy, position, end)) move()
            showPill()
        }
        documentView.onTapped = { if (bars.show()) move() }
        activity.findViewById<View>(R.id.editorContent).addOnLayoutChangeListener { _, _, top, _, _, _, oldTop, _, _ ->
            if (moving != null && top != oldTop) documentView.keepPlace((top - oldTop).toFloat())
        }
    }

    /** Editing, searching or something else began or ended. */
    fun update() {
        val reading = isReading()
        if (bars.enabled == reading) return
        bars.enabled = reading
        if ((seen < 1f) != bars.hidden) move()
    }

    private fun move() {
        moving?.cancel()
        moving = ValueAnimator.ofFloat(seen, if (bars.hidden) 0f else 1f).apply {
            duration = MOVE_MS
            addUpdateListener { place(it.animatedValue as Float) }
            doOnEnd { moving = null }
            start()
        }
    }

    private fun place(part: Float) {
        seen = part
        topBar.updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin = -(topBar.height * (1 - part)).roundToInt() }
        // Over the document it only moves away; elsewhere it leaves its room too
        val hidden = (toolbar.height * (1 - part)).roundToInt()
        val floats = documentView.covered > 0
        toolbar.translationY = if (floats) hidden.toFloat() else 0f
        toolbar.updateLayoutParams<ViewGroup.MarginLayoutParams> { bottomMargin = if (floats) 0 else -hidden }
        onBars(part)
    }

    // ---------------------------------------------------------------------------------
    // The pill with the page

    /** Tells the page the document opens at, when it isn't the first one. */
    fun showPlace() = showPill()

    private fun showPill() {
        if (documentView.pageCount < 2) return
        placePill()
        if (!pill.isVisible) {
            pill.alpha = 0f
            pill.isVisible = true
        }
        pill.animate().alpha(1f).setDuration(APPEAR_MS).withEndAction(null)
        hideSoon()
    }

    private fun hideSoon() {
        leaving?.cancel()
        leaving = scope.launch {
            delay(STAY_MS)
            if (!isDragged) pill.animate().alpha(0f).setDuration(APPEAR_MS).withEndAction { pill.isVisible = false }
        }
    }

    private fun placePill() {
        val current = documentView.visiblePage()
        // In mobile view a page isn't one of the document's
        val text = if (documentView.continuous) "${(documentView.scrollFraction * 100).roundToInt()} %"
        else activity.getString(Resources.string.editors_page_of, current + 1, documentView.pageCount)
        if (page.text.toString() != text) page.text = text
        if (isDragged) {
            val title = documentView.visibleCenter()?.let { (page, _, y) -> chapterAt(known, page, y.toFloat()) }
            chapter.isVisible = title != null
            if (title != null) chapter.text = title
            if (current != shownPage && shownPage >= 0) pill.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        shownPage = current
        pill.translationY = documentView.scrollFraction * (documentView.seenHeight - pill.height).coerceAtLeast(0)
    }

    private fun drag(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // The chapter next to it takes no touches of the document
                if (event.x < page.left - pill.paddingStart) return false
                isDragged = true
                pill.parent.requestDisallowInterceptTouchEvent(true)
                loading?.cancel()
                loading = scope.launch {
                    known = runCatching { chapters() }.getOrDefault(emptyList())
                    if (isDragged) placePill()
                }
            }
            MotionEvent.ACTION_MOVE -> {
                // The finger's place in the view, not in the pill, which follows it
                val room = documentView.seenHeight - pill.height
                if (room > 0) documentView.scrollFraction = ((pill.translationY + event.y - pill.height / 2f) / room).coerceIn(0f, 1f)
                placePill()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDragged = false
                chapter.isVisible = false
                hideSoon()
            }
        }
        return true
    }

    private fun label() = TextView(activity).apply {
        textSize = 13f
        setTextColor(ContextCompat.getColor(activity, Resources.color.editors_icon))
        setBackgroundResource(R.drawable.editor_floating_pill)
        elevation = 3 * density
        setPadding(dp(12), dp(8), dp(12), dp(8))
    }

    private fun wrapped() = LinearLayout.LayoutParams(WRAP, WRAP)

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        const val HIDE_AFTER_DP = 24
        const val CHAPTER_WIDTH_DP = 220
        const val MOVE_MS = 180L
        const val APPEAR_MS = 120L
        const val STAY_MS = 1500L
    }
}
