package lib.editors.gbase.ui.activities

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import lib.editors.base.engine.Comment
import lib.editors.base.engine.PageOutlineItem
import lib.editors.base.engine.PageSize
import lib.editors.gbase.R
import lib.editors.resources.R as Resources
import kotlin.math.abs

/**
 * Collapsible left-edge navigation drawer for PDFs (Adobe Acrobat-style):
 * switchable between Page Thumbnails (with quick insert/rotate/delete actions),
 * Chapter Outline (bookmarks), and Comments/Sticky Notes.
 */
internal class PdfNavDrawerUi(
    private val activity: Activity,
    private val scope: CoroutineScope,
    private val host: Host
) {

    enum class Tab { PAGES, OUTLINE, NOTES }

    interface Host {
        val isEditing: Boolean
        fun currentPage(): Int
        fun pages(): List<PageSize>
        suspend fun outline(): List<PageOutlineItem>
        fun comments(): List<Comment>
        suspend fun renderThumbnail(page: Int, width: Int, height: Int): Bitmap?
        fun goToPage(page: Int, yMm: Float = 0f)
        fun askGoToPage()
        fun openComment(comment: Comment)
        fun insertBlankAfter(page: Int)
        fun rotatePage(page: Int)
        fun deletePage(page: Int)
    }

    private val density = activity.resources.displayMetrics.density
    private val content: View = activity.findViewById(R.id.editorContent)
    private val layer = FrameLayout(activity)

    var isOpen: Boolean = false
        private set

    private var activeTab: Tab = Tab.PAGES
    private var renderJob: Job? = null
    private val renderedThumbs = HashSet<Int>()
    private val thumbImages = HashMap<Int, ImageView>()

    private val shade = View(activity).apply {
        setBackgroundColor(ContextCompat.getColor(activity, Resources.color.editors_shade))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        setOnClickListener { close() }
        isVisible = false
    }

    private val list = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(10), dp(6), dp(10), dp(24))
    }

    private val scroll = ScrollView(activity).apply {
        addView(list)
        setOnScrollChangeListener { _, _, _, _, _ -> if (activeTab == Tab.PAGES) renderVisibleThumbnails() }
    }

    private val tabButtons = EnumMapHolder()

    private inner class EnumMapHolder {
        val views = mutableMapOf<Tab, TextView>()
    }

    private val pane = LeftPane(activity).apply {
        orientation = LinearLayout.VERTICAL
        isClickable = true
        // Header row: title + Go to page + Close
        addView(LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(16), dp(6), dp(4), dp(2))
            addView(TextView(activity).apply {
                setText(Resources.string.editors_doc_navigation)
                textSize = 16f
                setTypeface(typeface, Typeface.BOLD)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(ContextCompat.getColor(activity, Resources.color.editors_icon))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(iconButton(Resources.drawable.ic_editor_page_find, Resources.string.editors_tool_go_to_page) {
                close()
                host.askGoToPage()
            })
            addView(iconButton(Resources.drawable.ic_editor_close, Resources.string.editors_side_close) { close() })
        })
        // 3-Tab Switcher
        addView(LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(10), dp(4), dp(10), dp(8))
            val tabs = listOf(
                Tab.PAGES to Resources.string.editors_pdf_nav_pages,
                Tab.OUTLINE to Resources.string.editors_pdf_nav_outline,
                Tab.NOTES to Resources.string.editors_pdf_nav_notes
            )
            for ((tab, titleRes) in tabs) {
                val chip = TextView(activity).apply {
                    setText(titleRes)
                    textSize = 13f
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(dp(8), dp(7), dp(8), dp(7))
                    setOnClickListener { selectTab(tab) }
                }
                tabButtons.views[tab] = chip
                addView(chip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = if (tab != Tab.NOTES) dp(6) else 0
                })
            }
        })
        addView(View(activity).apply {
            setBackgroundColor(ContextCompat.getColor(activity, Resources.color.editors_bar_divider))
        }, LinearLayout.LayoutParams(MATCH, maxOf(1, dp(1))))
        addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        isVisible = false
    }

    init {
        layer.addView(shade, FrameLayout.LayoutParams(MATCH, MATCH))
        layer.addView(pane, FrameLayout.LayoutParams(drawerWidth(), MATCH, Gravity.START))
        activity.addContentView(layer, ViewGroup.LayoutParams(MATCH, MATCH))
        content.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> layer.post(::place) }
        updateTabStyles()
    }

    fun open(tab: Tab = activeTab) {
        activeTab = tab
        val wasOpen = isOpen
        isOpen = true
        shade.isVisible = true
        pane.isVisible = true
        place()
        updateTabStyles()
        rebuild()
        if (!wasOpen) slide(true)
    }

    fun toggle(tab: Tab = activeTab) {
        if (isOpen && activeTab == tab) close() else open(tab)
    }

    fun close() {
        if (!isOpen) return
        isOpen = false
        renderJob?.cancel()
        shade.isVisible = false
        pane.isVisible = false
        pane.translationX = 0f
    }

    fun back(): Boolean = isOpen.also { if (it) close() }

    fun refreshIfOpen() {
        if (isOpen) rebuild()
    }

    fun covers(x: Float, y: Float): Boolean {
        if (!isOpen) return false
        val at = IntArray(2)
        return listOf(shade, pane).any { view ->
            view.isVisible && run {
                view.getLocationInWindow(at)
                x >= at[0] && y >= at[1] && x < at[0] + view.width && y < at[1] + view.height
            }
        }
    }

    private fun selectTab(tab: Tab) {
        if (activeTab == tab) return
        activeTab = tab
        updateTabStyles()
        scroll.scrollTo(0, 0)
        rebuild()
    }

    private fun updateTabStyles() {
        val accent = ContextCompat.getColor(activity, Resources.color.editors_accent)
        val onAccent = ContextCompat.getColor(activity, Resources.color.editors_on_accent)
        val normalText = ContextCompat.getColor(activity, Resources.color.editors_icon)
        val subtleBg = (accent and 0x00FFFFFF) or 0x18000000
        for ((tab, view) in tabButtons.views) {
            val selected = tab == activeTab
            view.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
            view.setTextColor(if (selected) onAccent else normalText)
            view.background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(if (selected) accent else subtleBg)
            }
        }
    }

    private fun rebuild() {
        renderJob?.cancel()
        renderedThumbs.clear()
        thumbImages.clear()
        list.removeAllViews()
        when (activeTab) {
            Tab.PAGES -> buildPages()
            Tab.OUTLINE -> buildOutline()
            Tab.NOTES -> buildNotes()
        }
    }

    private fun buildPages() {
        val pages = host.pages()
        val current = host.currentPage()
        val accent = ContextCompat.getColor(activity, Resources.color.editors_accent)
        val divider = ContextCompat.getColor(activity, Resources.color.editors_bar_divider)
        val thumbW = dp(136)
        pages.forEachIndexed { index, size ->
            val thumbH = (thumbW * (size.heightMm / size.widthMm.coerceAtLeast(1.0))).toInt().coerceIn(dp(72), dp(220))
            val isCurrent = index == current
            val card = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(8), dp(8), dp(8))
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(if (isCurrent) ((accent and 0x00FFFFFF) or 0x16000000) else Color.TRANSPARENT)
                    setStroke(dp(if (isCurrent) 2 else 1), if (isCurrent) accent else divider)
                }
                setOnClickListener {
                    host.goToPage(index)
                    close()
                }
            }
            val frame = FrameLayout(activity).apply {
                val img = ImageView(activity).apply {
                    scaleType = ImageView.ScaleType.FIT_XY
                    setBackgroundColor(Color.WHITE)
                }
                thumbImages[index] = img
                addView(img, FrameLayout.LayoutParams(thumbW, thumbH))
                addView(TextView(activity).apply {
                    text = (index + 1).toString()
                    textSize = 11f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    background = GradientDrawable().apply {
                        cornerRadius = dp(6).toFloat()
                        setColor(if (isCurrent) accent else 0xAA000000.toInt())
                    }
                    setPadding(dp(6), dp(2), dp(6), dp(2))
                }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START).apply {
                    setMargins(dp(4), dp(4), dp(4), dp(4))
                })
            }
            card.addView(frame)

            val metaCol = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPaddingRelative(dp(10), 0, 0, 0)
                addView(TextView(activity).apply {
                    text = activity.getString(Resources.string.editors_pages_page, index + 1)
                    textSize = 13f
                    setTypeface(typeface, if (isCurrent) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(ContextCompat.getColor(activity, Resources.color.editors_icon))
                })
                if (host.isEditing) {
                    addView(LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(0, dp(8), 0, 0)
                        addView(smallAction(Resources.drawable.ic_editor_rotate, Resources.string.editors_tool_turn_right) {
                            host.rotatePage(index)
                        })
                        addView(smallAction(Resources.drawable.ic_editor_page_blank, Resources.string.editors_tool_page_after) {
                            host.insertBlankAfter(index)
                        })
                        if (pages.size > 1) {
                            addView(smallAction(Resources.drawable.ic_editor_delete, Resources.string.editors_tool_page_delete) {
                                host.deletePage(index)
                            })
                        }
                    })
                }
            }
            card.addView(metaCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            list.addView(card, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            })
        }
        scroll.post { renderVisibleThumbnails() }
    }

    private fun renderVisibleThumbnails() {
        if (renderJob?.isActive == true || !isOpen || activeTab != Tab.PAGES) return
        renderJob = scope.launch {
            while (isOpen && activeTab == Tab.PAGES) {
                val top = scroll.scrollY - dp(120)
                val bottom = scroll.scrollY + scroll.height + dp(160)
                val nextIndex = (0 until list.childCount).firstOrNull { idx ->
                    val child = list.getChildAt(idx)
                    idx !in renderedThumbs && child != null && child.bottom >= top && child.top <= bottom
                } ?: break
                renderedThumbs += nextIndex
                val img = thumbImages[nextIndex] ?: continue
                val w = img.layoutParams.width.takeIf { it > 0 } ?: dp(136)
                val h = img.layoutParams.height.takeIf { it > 0 } ?: dp(180)
                host.renderThumbnail(nextIndex, w, h)?.let { bmp ->
                    if (isOpen && activeTab == Tab.PAGES) img.setImageBitmap(bmp)
                }
            }
        }
    }

    private fun buildOutline() {
        scope.launch {
            val items = host.outline()
            if (!isOpen || activeTab != Tab.OUTLINE) return@launch
            list.removeAllViews()
            if (items.isEmpty()) {
                list.addView(emptyMessage(Resources.string.editors_pdf_nav_no_outline))
                return@launch
            }
            val textColor = ContextCompat.getColor(activity, Resources.color.editors_icon)
            val accent = ContextCompat.getColor(activity, Resources.color.editors_accent)
            for (item in items) {
                val indent = ((item.level - 1).coerceIn(0, 5)) * dp(14)
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPaddingRelative(dp(10) + indent, dp(10), dp(10), dp(10))
                    setBackgroundResource(R.drawable.editor_tool_background)
                    addView(TextView(activity).apply {
                        text = item.title.ifBlank { activity.getString(Resources.string.editors_pages_page, item.page + 1) }
                        textSize = if (item.level <= 1) 14f else 13f
                        setTypeface(typeface, if (item.level <= 1) Typeface.BOLD else Typeface.NORMAL)
                        setTextColor(textColor)
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    addView(TextView(activity).apply {
                        text = (item.page + 1).toString()
                        textSize = 12f
                        setTypeface(typeface, Typeface.BOLD)
                        setTextColor(accent)
                        setPaddingRelative(dp(8), 0, 0, 0)
                    })
                    setOnClickListener {
                        host.goToPage(item.page, item.yMm)
                        close()
                    }
                }
                list.addView(row, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
        }
    }

    private fun buildNotes() {
        val notes = host.comments().sortedWith(compareBy({ it.page }, { it.y }))
        if (notes.isEmpty()) {
            list.addView(emptyMessage(Resources.string.editors_pdf_nav_no_notes))
            return
        }
        val textColor = ContextCompat.getColor(activity, Resources.color.editors_icon)
        val accent = ContextCompat.getColor(activity, Resources.color.editors_accent)
        val divider = ContextCompat.getColor(activity, Resources.color.editors_bar_divider)
        for (comment in notes) {
            val card = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setStroke(maxOf(1, dp(1)), divider)
                }
                addView(LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(TextView(activity).apply {
                        text = comment.user.ifBlank { activity.getString(Resources.string.editors_tool_note) }
                        textSize = 12f
                        setTypeface(typeface, Typeface.BOLD)
                        setTextColor(textColor)
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    if (comment.page >= 0) {
                        addView(TextView(activity).apply {
                            text = activity.getString(Resources.string.editors_pages_page, comment.page + 1)
                            textSize = 11f
                            setTypeface(typeface, Typeface.BOLD)
                            setTextColor(accent)
                        })
                    }
                })
                if (comment.quote.isNotBlank()) {
                    addView(TextView(activity).apply {
                        text = "“${comment.quote.trim()}”"
                        textSize = 12f
                        setTypeface(typeface, Typeface.ITALIC)
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                        setTextColor(textColor)
                        alpha = 0.75f
                        setPadding(0, dp(4), 0, 0)
                    })
                }
                if (comment.text.isNotBlank()) {
                    addView(TextView(activity).apply {
                        text = comment.text.trim()
                        textSize = 13f
                        maxLines = 3
                        ellipsize = TextUtils.TruncateAt.END
                        setTextColor(textColor)
                        setPadding(0, dp(4), 0, 0)
                    })
                }
                setOnClickListener {
                    close()
                    host.openComment(comment)
                }
            }
            list.addView(card, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            })
        }
    }

    private fun emptyMessage(textRes: Int) = TextView(activity).apply {
        setText(textRes)
        textSize = 14f
        gravity = Gravity.CENTER
        setTextColor(ContextCompat.getColor(activity, Resources.color.editors_icon))
        alpha = 0.75f
        setPadding(dp(16), dp(36), dp(16), dp(24))
    }

    private fun iconButton(iconRes: Int, labelRes: Int, onClick: () -> Unit) = ImageView(activity).apply {
        setImageResource(iconRes)
        imageTintList = ContextCompat.getColorStateList(activity, Resources.color.editors_tool_icon)
        contentDescription = activity.getString(labelRes)
        setPadding(dp(11), dp(11), dp(11), dp(11))
        setBackgroundResource(R.drawable.editor_tool_background)
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
    }

    private fun smallAction(iconRes: Int, labelRes: Int, onClick: () -> Unit) = ImageView(activity).apply {
        setImageResource(iconRes)
        imageTintList = ColorStateList.valueOf(ContextCompat.getColor(activity, Resources.color.editors_icon))
        contentDescription = activity.getString(labelRes)
        setPadding(dp(7), dp(7), dp(7), dp(7))
        setBackgroundResource(R.drawable.editor_tool_background)
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(4) }
    }

    private fun drawerWidth(): Int {
        val screenDp = activity.resources.configuration.screenWidthDp
        return dp(minOf(312, (screenDp - 48).coerceAtLeast(248)))
    }

    private fun place() {
        if (!content.isLaidOut || !layer.isLaidOut) return
        val layerLoc = IntArray(2)
        val contentLoc = IntArray(2)
        layer.getLocationInWindow(layerLoc)
        content.getLocationInWindow(contentLoc)
        val top = contentLoc[1] - layerLoc[1]
        val bottom = (layer.height - top - content.height).coerceAtLeast(0)
        (shade.layoutParams as FrameLayout.LayoutParams).apply {
            topMargin = top
            bottomMargin = bottom
            shade.layoutParams = this
        }
        (pane.layoutParams as FrameLayout.LayoutParams).apply {
            topMargin = top
            bottomMargin = bottom
            width = drawerWidth()
            pane.layoutParams = this
        }
    }

    private var animator: ValueAnimator? = null

    private fun slide(opening: Boolean) {
        animator?.cancel()
        if (!opening) {
            pane.translationX = 0f
            return
        }
        val from = -drawerWidth() * 0.35f * pane.sideways
        pane.translationX = from
        pane.alpha = 0f
        animator = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 160L
            addUpdateListener {
                val fraction = it.animatedValue as Float
                pane.translationX = from * fraction
                pane.alpha = 1f - fraction
            }
            doOnEnd { pane.alpha = 1f }
            start()
        }
    }

    private inner class LeftPane(context: Context) : LinearLayout(context) {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var velocity: VelocityTracker? = null
        val sideways get() = if (layoutDirection == View.LAYOUT_DIRECTION_RTL) -1 else 1

        init {
            val radius = dp(20).toFloat()
            val rtl = activity.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
            background = GradientDrawable().apply {
                setColor(ContextCompat.getColor(context, Resources.color.editors_bar))
                setStroke(maxOf(1, dp(1)), ContextCompat.getColor(context, Resources.color.editors_bar_divider))
                cornerRadii = if (rtl) floatArrayOf(radius, radius, 0f, 0f, 0f, 0f, radius, radius)
                else floatArrayOf(0f, 0f, radius, radius, radius, radius, 0f, 0f)
            }
            elevation = 8 * density
        }

        override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    velocity = VelocityTracker.obtain()
                }
                MotionEvent.ACTION_MOVE -> {
                    val pushBack = (downX - event.rawX) * sideways
                    if (pushBack > slop && pushBack > 2 * abs(event.rawY - downY)) return true
                }
            }
            return false
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            velocity?.addMovement(MotionEvent.obtain(event).apply { setLocation(event.rawX, event.rawY) })
            val pushBack = ((downX - event.rawX) * sideways).coerceAtLeast(0f)
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> translationX = -pushBack * sideways
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val fast = velocity?.run {
                        computeCurrentVelocity(1000)
                        -xVelocity * sideways > 500 * density
                    } == true
                    velocity?.recycle()
                    velocity = null
                    if (event.actionMasked == MotionEvent.ACTION_UP && (pushBack > width / 3f || fast && pushBack > slop)) close()
                    else animate().translationX(0f).setDuration(160L)
                }
            }
            return true
        }
    }

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    }
}
