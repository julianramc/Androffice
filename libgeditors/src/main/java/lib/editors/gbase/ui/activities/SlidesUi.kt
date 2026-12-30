package lib.editors.gbase.ui.activities

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.Menu
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorEngine
import lib.editors.base.engine.EditorState
import lib.editors.base.engine.SlideInfo
import lib.editors.gbase.show.StripOrder
import lib.editors.resources.R as Resources

/**
 * Presentations: a strip of slide thumbnails above the toolbar, or beside the slides on large
 * screens ([vertical]), with a button for a new slide at its end; a tap shows the slide, a long
 * press its menu: duplicate, move, hide, layout, transition, animations, notes, delete; held and
 * moved, the slide goes elsewhere. And the slideshow.
 */
internal class SlidesUi(
    private val context: Context,
    private val scope: CoroutineScope,
    private val document: () -> EditorDocument?,
    private val edit: (EditorDocument.() -> EditorState) -> Unit,
    /** The slide at the given size in pixels. */
    private val render: suspend (page: Int, width: Int, height: Int) -> Bitmap?,
    private val slideAspect: () -> Float,
    /** The slides' width in millimeters. */
    private val slideWidthMm: () -> Double,
    /** Whether slides can be changed (the menu, new slides); viewing shows only the slides. */
    editable: Boolean,
    /** Thumbnails below each other (beside the slides) instead of next to each other. */
    private val vertical: Boolean = false,
    /** Pictures of the layouts to choose from. */
    private val previews: PreviewPicker? = null,
    /** Where the transition's settings open. */
    private val panels: PanelHost? = null
) {

    var editable: Boolean = editable
        set(value) {
            field = value
            addButton.visibility = if (value) View.VISIBLE else View.GONE
        }

    private val density = context.resources.displayMetrics.density
    private val thumbnailWidth = dp(if (vertical) 144 else 96)
    private var slides: List<SlideInfo> = emptyList()
    private var currentSlide = 0

    /** The slides' width by their height. */
    val aspect get() = slideAspect()

    /** The slide shown, from 0. */
    val current get() = currentSlide
    private val thumbnails = LinearLayout(context).apply {
        orientation = if (vertical) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        setPaddingRelative(dp(4), dp(4), dp(4), dp(4))
    }

    // A new slide after the current one, of the layout chosen
    private val addButton = ImageView(context).apply {
        setImageResource(Resources.drawable.ic_editor_slide_add)
        imageTintList = android.content.res.ColorStateList.valueOf(context.getColor(Resources.color.editors_icon))
        scaleType = ImageView.ScaleType.CENTER
        setBackgroundResource(lib.editors.gbase.R.drawable.editor_tool_background)
        contentDescription = context.getString(Resources.string.editors_slides_new)
        androidx.appcompat.widget.TooltipCompat.setTooltipText(this, contentDescription)
        layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply { setMargins(dp(4), dp(4), dp(8), dp(4)) }
        visibility = if (editable) View.VISIBLE else View.GONE
        setOnClickListener { chooseLayout(forNewSlide = true) }
    }

    /** The strip; above the toolbar, or beside the slides when [vertical]. */
    val strip: ViewGroup = (if (vertical) ScrollView(context) else HorizontalScrollView(context)).apply {
        val background = android.util.TypedValue()
        context.theme.resolveAttribute(android.R.attr.colorBackground, background, true)
        setBackgroundColor(background.data)
        elevation = 2 * density
        isHorizontalScrollBarEnabled = false
        isVerticalScrollBarEnabled = false
        addView(LinearLayout(context).apply {
            orientation = if (vertical) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(thumbnails)
            addView(addButton)
        })
        Accessibility.pane(this, context.getString(Resources.string.editors_slides))
    }

    /** After a command: the current slide, and thumbnails of changed slides. */
    fun update(state: EditorState) {
        val current = state.currentPage
        val countChanged = state.layoutChanged
        if (countChanged || state.dirtyPages.isNotEmpty() || slides.isEmpty()) {
            reload(if (countChanged || slides.isEmpty()) null else state.dirtyPages)
        }
        if (current >= 0 && current != currentSlide) {
            currentSlide = current
            highlight()
        }
    }

    // Slide information and thumbnails (null: all of them)
    private fun reload(changed: Set<Int>?) {
        val document = document() ?: return
        scope.launch {
            val list = withContext(EditorEngine.dispatcher) { runCatching { document.slides() }.getOrNull() } ?: return@launch
            val countChanged = list.size != slides.size
            slides = list
            // Views only for a new count: a menu may be open at one
            if (countChanged || thumbnails.childCount != list.size) {
                thumbnails.removeAllViews()
                list.indices.forEach { thumbnails.addView(thumbnailView(it)) }
            }
            highlight()
            val height = (thumbnailWidth / slideAspect()).toInt()
            for (index in list.indices) {
                if (!countChanged && changed != null && index !in changed) continue
                val bitmap = render(index, thumbnailWidth, height) ?: continue
                (thumbnails.getChildAt(index) as? FrameLayout)?.let { frame ->
                    (frame.getChildAt(0) as ImageView).setImageBitmap(bitmap)
                    frame.alpha = if (slides.getOrNull(index)?.hidden == true) 0.4f else 1f
                }
            }
        }
    }

    private fun thumbnailView(index: Int) = FrameLayout(context).apply {
        layoutParams = LinearLayout.LayoutParams(thumbnailWidth + dp(6), (thumbnailWidth / slideAspect()).toInt() + dp(6)).apply {
            if (vertical) bottomMargin = dp(4) else marginEnd = dp(4)
        }
        setPaddingRelative(dp(3), dp(3), dp(3), dp(3))
        addView(ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_XY })
        addView(TextView(context).apply {
            text = "%d".format(index + 1)
            textSize = 10f
            setTextColor(Color.WHITE)
            setBackgroundColor(0x88000000.toInt())
            setPaddingRelative(dp(3), 0, dp(3), 0)
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START))
        contentDescription = context.getString(Resources.string.editors_slides_slide, index + 1)
        setOnClickListener { edit { gotoSlide(index) } }
        setOnLongClickListener {
            if (!editable) return@setOnLongClickListener false
            taken = Taken(this, index)
            true
        }
        setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                pressedAt = along(event)
                taken = null
            }
            taken?.touched(event) ?: false
        }
    }

    // ---------------------------------------------------------------------------------
    // Holding a slide's picture takes it elsewhere; letting it go where it was shows its menu

    private var taken: Taken? = null
    private var pressedAt = 0f

    private fun along(event: MotionEvent) = if (vertical) event.rawY else event.rawX

    private inner class Taken(private val view: View, private val from: Int) {
        private val order = StripOrder(List(thumbnails.childCount) { middle(thumbnails.getChildAt(it)) }, from)
        private val room = (if (vertical) view.height else view.width) + dp(4)
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private val scrolledAt = scrolled()
        private var at = pressedAt
        private var target = from
        private var isMoving = false

        init {
            thumbnails.requestDisallowInterceptTouchEvent(true)
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            view.elevation = 8 * density
            view.animate().scaleX(1.06f).scaleY(1.06f).setDuration(SETTLE_MS).start()
        }

        private fun middle(child: View) = if (vertical) child.top + child.height / 2f else child.left + child.width / 2f

        private fun scrolled() = if (vertical) strip.scrollY else strip.scrollX

        fun touched(event: MotionEvent): Boolean {
            at = along(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    if (!isMoving && abs(at - pressedAt) > slop) {
                        isMoving = true
                        view.postOnAnimation(scroller)
                    }
                    if (isMoving) follow()
                }
                MotionEvent.ACTION_UP -> letGo(isMoving)
                MotionEvent.ACTION_CANCEL -> letGo(false, withMenu = false)
            }
            return true
        }

        private fun follow() {
            val offset = at - pressedAt + scrolled() - scrolledAt
            if (vertical) view.translationY = offset else view.translationX = offset
            val now = order.target(middle(view) + offset)
            if (now == target) return
            target = now
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            for (index in 0 until thumbnails.childCount) {
                val shift = order.shift(index, target) * room.toFloat()
                if (index != from) thumbnails.getChildAt(index).animate().apply { if (vertical) translationY(shift) else translationX(shift) }.setDuration(SETTLE_MS).start()
            }
        }

        // At the strip's ends it goes on
        private val scroller = object : Runnable {
            private val place = IntArray(2)

            override fun run() {
                if (taken !== this@Taken || !isMoving) return
                strip.getLocationOnScreen(place)
                val start = place[if (vertical) 1 else 0]
                val end = start + if (vertical) strip.height else strip.width
                val step = when {
                    at < start + dp(40) -> -dp(6)
                    at > end - dp(40) -> dp(6)
                    else -> 0
                }
                if (step != 0) {
                    if (vertical) strip.scrollBy(0, step) else strip.scrollBy(step, 0)
                    follow()
                }
                view.postOnAnimation(this)
            }
        }

        private fun letGo(isMoved: Boolean, withMenu: Boolean = true) {
            taken = null
            view.isPressed = false
            view.elevation = 0f
            view.animate().scaleX(1f).scaleY(1f).setDuration(SETTLE_MS).start()
            for (index in 0 until thumbnails.childCount) {
                thumbnails.getChildAt(index).apply {
                    animate().cancel()
                    translationX = 0f
                    translationY = 0f
                    scaleX = 1f
                    scaleY = 1f
                }
            }
            val to = target
            when {
                isMoved && to != from -> edit {
                    gotoSlide(from)
                    moveSlide(to)
                }
                !isMoved && withMenu -> {
                    edit { gotoSlide(from) }
                    showSlideMenu(view, from)
                }
            }
        }
    }

    private fun highlight() {
        for (i in 0 until thumbnails.childCount) {
            thumbnails.getChildAt(i).isSelected = i == currentSlide
            thumbnails.getChildAt(i).background = if (i == currentSlide) GradientDrawable().apply {
                setStroke(dp(3), context.getColor(Resources.color.editors_selection_handle))
            } else null
        }
        thumbnails.getChildAt(currentSlide)?.let { child ->
            // Not if the strip was built anew meanwhile (another slide count)
            strip.post { if (child.parent === thumbnails) strip.requestChildFocus(thumbnails, child) }
        }
    }

    // ---------------------------------------------------------------------------------
    // Menu

    private fun showSlideMenu(anchor: View, index: Int) {
        val hidden = slides.getOrNull(index)?.hidden == true
        val actions = listOf<Pair<Int, () -> Unit>>(
            Resources.string.editors_slides_new to { chooseLayout(forNewSlide = true) },
            Resources.string.editors_slides_duplicate to { edit { duplicateSlide() } },
            Resources.string.editors_slides_move_left to { edit { moveSlide(index - 1) } },
            Resources.string.editors_slides_move_right to { edit { moveSlide(index + 1) } },
            (if (hidden) Resources.string.editors_slides_show else Resources.string.editors_slides_hide) to { edit { hideSlide(!hidden) } },
            Resources.string.editors_slides_layout to { chooseLayout(forNewSlide = false) },
            Resources.string.editors_slides_transition to { chooseTransition() },
            Resources.string.editors_animations to { chooseAnimations() },
            Resources.string.editors_slides_notes to { editNotes(index) },
            Resources.string.editors_slides_delete to { edit { deleteSlide() } }
        )
        PopupMenu(context, anchor).apply {
            actions.forEachIndexed { i, (label, _) -> menu.add(Menu.NONE, i, i, label) }
            setOnMenuItemClickListener { actions[it.itemId].second(); true }
        }.show()
    }

    fun chooseLayout(forNewSlide: Boolean, onBack: (() -> Unit)? = null) {
        val title = context.getString(if (forNewSlide) Resources.string.editors_slides_new else Resources.string.editors_slides_layout)
        if (previews != null) {
            previews.show(title, "layouts", columnWidthDp = 136, withNames = true, onBack = onBack) { layout ->
                val index = layout.id.toIntOrNull() ?: return@show
                edit { if (forNewSlide) addSlide(index) else setLayout(index) }
            }
            return
        }
        val document = document() ?: return
        scope.launch {
            val layouts = withContext(EditorEngine.dispatcher) { runCatching { document.layouts() }.getOrNull() } ?: return@launch
            EditorDialog(context)
                .setTitle(if (forNewSlide) Resources.string.editors_slides_new else Resources.string.editors_slides_layout)
                .setItems(layouts.map { it.name }.toTypedArray()) { _, position ->
                    val layout = layouts[position].index
                    edit { if (forNewSlide) addSlide(layout) else setLayout(layout) }
                }
                .show()
        }
    }

    private val transitionPanel by lazy { panels?.let { TransitionPanel(context, it, edit) { reload(null) } } }

    /** The current slide's transition; [onBack] to the panel it was opened from. */
    fun chooseTransition(onBack: (() -> Unit)? = null) {
        transitionPanel?.show(slides.getOrNull(currentSlide)?.transition, onBack)
    }

    private val animationsPanel by lazy {
        panels?.let { AnimationsPanel(context, it, scope, document, edit) { startSlideshow(single = true) } }
    }

    /** The current slide's animations; [onBack] to the panel it was opened from. */
    fun chooseAnimations(onBack: (() -> Unit)? = null) {
        animationsPanel?.show(onBack)
    }

    /** The current slide's, for whoever speaks. */
    fun editNotes() = editNotes(currentSlide)

    /** The current slide is skipped in slideshows. */
    val isHidden get() = slides.getOrNull(currentSlide)?.hidden == true

    private fun editNotes(index: Int) {
        val input = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 4
            gravity = Gravity.TOP
            setText(slides.getOrNull(index)?.notes.orEmpty())
        }
        EditorDialog(context)
            .setTitle(Resources.string.editors_slides_notes)
            .setView(FrameLayout(context).apply {
                setPaddingRelative(dp(24), dp(8), dp(24), 0)
                addView(input)
            })
            .setPositiveButton(android.R.string.ok) { _, _ ->
                edit { setNotes(input.text.toString()) }
                reload(null)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // ---------------------------------------------------------------------------------
    // Slideshow

    /** From the current slide on, or from the beginning ([fromFirst]); or only it, to see its animations ([single]). */
    fun startSlideshow(single: Boolean = false, fromFirst: Boolean = false) {
        val document = document() ?: return
        scope.launch {
            val list = withContext(EditorEngine.dispatcher) { runCatching { document.slides() }.getOrNull() } ?: return@launch
            Slideshow(
                context, scope, list,
                load = { slide, width, height -> document()?.let { SlidePictures.load(it, slide, width, height, slideWidthMm()) } },
                slideAspect(), if (fromFirst) 0 else currentSlide, single
            ).start()
        }
    }

    // ---------------------------------------------------------------------------------

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        const val SETTLE_MS = 150L
    }
}
