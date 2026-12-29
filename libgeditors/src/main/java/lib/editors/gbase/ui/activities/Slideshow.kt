package lib.editors.gbase.ui.activities

import android.app.Dialog
import android.app.Presentation
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PointF
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.SystemClock
import android.view.Display
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.widget.TooltipCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import lib.editors.base.engine.SlideInfo
import lib.editors.gbase.R
import lib.editors.gbase.show.ShowKeys
import lib.editors.gbase.show.ShowPlace
import lib.editors.gbase.show.SlidePicture
import lib.editors.gbase.ui.views.SlideView
import lib.editors.resources.R as Resources

/**
 * A slideshow of the visible slides, full screen: a tap on the right (or a swipe to the left)
 * goes on, to the next animation and then the next slide (unless the slide only goes on after its
 * delay), on the left back; so do the keys of a keyboard or a remote control. Holding a finger on
 * the slide, or the S Pen over it, points at it. The presenter view adds the notes, the next slide
 * and the time. With another screen (a projector, a television), the slides are there and the
 * phone shows the presenter view.
 */
internal class Slideshow(
    private val context: Context,
    private val scope: CoroutineScope,
    private val slides: List<SlideInfo>,
    /** The slide with its animations, at the given size in pixels. */
    private val load: suspend (slide: Int, width: Int, height: Int) -> SlidePicture?,
    private val slideAspect: Float,
    startSlide: Int,
    /** Only this slide, to see its animations. */
    private val single: Boolean = false
) {

    private val place = ShowPlace(if (single) listOf(startSlide) else slides.indices.filter { !slides[it].hidden }, startSlide)
    private val density = context.resources.displayMetrics.density
    private val dialog = Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
    private val view = SlideView(context, slideAspect)
    private val presenter = LinearLayout(context)
    private val presenterButton = TextView(context)
    private val status = TextView(context)
    private val notes = TextView(context)
    private val nextSlide = SlideView(context, slideAspect)
    private val startTime = SystemClock.elapsedRealtime()
    private var showJob: Job? = null
    private var clockJob: Job? = null
    private val pictures = mutableMapOf<Int, Deferred<SlidePicture?>>()
    private var pictureSize = 0 to 0

    // The slides on another screen
    private val displays = context.getSystemService(DisplayManager::class.java)
    private var outside: OutsideScreen? = null
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) = findScreen()
        override fun onDisplayRemoved(id: Int) = findScreen()
        override fun onDisplayChanged(id: Int) = Unit
    }

    private val views get() = listOfNotNull(view, outside?.view)

    fun start() {
        if (place.slides.isEmpty()) return
        val root = object : LinearLayout(context) {
            override fun onConfigurationChanged(newConfig: Configuration) {
                super.onConfigurationChanged(newConfig)
                orient(this)
            }
        }
        root.setBackgroundColor(Color.BLACK)
        root.addView(FrameLayout(context).apply {
            addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            if (!single) {
                addView(presenterButton.apply {
                    text = context.getString(Resources.string.editors_slides_presenter)
                    setTextColor(Color.WHITE)
                    setPaddingRelative(dp(16), dp(12), dp(16), dp(12))
                    minHeight = dp(48)
                    alpha = 0.6f
                    setOnClickListener { presenter.isVisible = !presenter.isVisible }
                }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END))
            }
        })
        root.addView(presenterView())
        orient(root)
        view.setOnTouchListener { _, event -> touched(event) }
        // The S Pen points without touching
        view.setOnHoverListener { _, event ->
            val isPen = event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS
            if (isPen) point(if (event.actionMasked == MotionEvent.ACTION_HOVER_EXIT) null else view.slidePoint(event.x, event.y))
            isPen
        }
        dialog.setContentView(root)
        // The slide keeps the focus: without one, the first key after touching the screen, of a remote
        // control too, would only give it to a button
        view.isFocusableInTouchMode = true
        view.defaultFocusHighlightEnabled = false
        view.requestFocus()
        dialog.window?.let { window ->
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
            }
            WindowCompat.getInsetsController(window, root).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        dialog.setOnKeyListener { _, code, event -> pressed(code, event) }
        dialog.setOnDismissListener {
            showJob?.cancel()
            clockJob?.cancel()
            pictures.values.forEach { it.cancel() }
            displays?.unregisterDisplayListener(displayListener)
            outside?.dismiss()
        }
        dialog.show()
        view.doOnLayout {
            pictureSize = view.slideSize()
            if (!single) {
                displays?.registerDisplayListener(displayListener, null)
                findScreen()
            }
            if (outside == null) show(atEnd = false, animate = false)
        }
        clockJob = scope.launch {
            while (true) {
                updateStatus()
                delay(1000)
            }
        }
    }

    // The slide beside the presenter view or above it
    private fun orient(root: LinearLayout) {
        val wide = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        root.orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        root.getChildAt(0).layoutParams = LinearLayout.LayoutParams(if (wide) 0 else MATCH, if (wide) MATCH else 0, 3f)
        root.getChildAt(1).layoutParams = LinearLayout.LayoutParams(if (wide) 0 else MATCH, if (wide) MATCH else 0, 2f)
    }

    // ---------------------------------------------------------------------------------
    // Going on and back

    private fun forward() {
        if (isBlack()) return toggleBlack()
        when (place.forward()) {
            ShowPlace.Move.STEP -> play(place.step)
            ShowPlace.Move.SLIDE -> show(atEnd = false, animate = true)
            else -> dialog.dismiss()
        }
    }

    private fun back() {
        if (isBlack()) return toggleBlack()
        when (place.back()) {
            ShowPlace.Move.STEP_BACK -> {
                views.forEach { it.play(place.step, animated = false) }
                advance()
            }
            ShowPlace.Move.SLIDE_AT_END -> show(atEnd = true, animate = false)
            else -> Unit
        }
    }

    private fun play(step: Int) {
        views.forEach { it.play(step) }
        advance()
    }

    private fun show(atEnd: Boolean, animate: Boolean) {
        val slide = place.slide
        val info = slides.getOrNull(slide)
        views.forEach { it.isBlack = false }
        showJob?.cancel()
        showJob = scope.launch {
            updateStatus()
            view.contentDescription = context.getString(Resources.string.editors_slides_slide, slide + 1)
            notes.text = info?.notes?.ifEmpty { null } ?: context.getString(Resources.string.editors_slides_no_notes)
            val picture = picture(slide).await() ?: return@launch
            val motion = picture.motion
            place.hasSteps(motion.steps.size, atEnd)
            val transition = info?.transition?.takeIf { animate }
            val looks = if (atEnd) motion.looksAtEnd() else motion.looksAt(0, 0)
            views.forEach { it.show(picture, looks, transition) }
            place.next.let { next ->
                nextSlide.isVisible = next != null
                // Kept for a tap back, and for the next one
                pictures.keys.filter { it != slide && it != next && it != place.previous }.forEach { pictures.remove(it)?.cancel() }
                if (next != null) launch { picture(next).await()?.let { nextSlide.show(it, it.motion.looksAtEnd(), null) } }
            }
            if (atEnd) return@launch
            if (transition != null && transition.type != 0) delay(transition.durationMs.toLong())
            views.forEach { it.play(0) }
            goOnByItself()
        }
    }

    private fun picture(slide: Int): Deferred<SlidePicture?> = pictures.getOrPut(slide) {
        scope.async { load(slide, pictureSize.first, pictureSize.second) }
    }

    // After a step: a slide that goes on by itself does so
    private fun advance() {
        showJob?.cancel()
        showJob = scope.launch { goOnByItself() }
    }

    private suspend fun goOnByItself() {
        val motion = picture(place.slide).await()?.motion ?: return
        delay((motion.steps.getOrNull(place.step)?.duration ?: 0).toLong())
        val transition = slides.getOrNull(place.slide)?.transition ?: return
        if (!transition.advanceAfter || single) return
        delay(transition.afterMs.toLong())
        // Not within this job, which the next slide's ends
        scope.launch { forward() }
    }

    private fun isBlack() = view.isBlack

    private fun toggleBlack() {
        val black = !isBlack()
        views.forEach { it.isBlack = black }
    }

    private fun point(at: PointF?) = views.forEach { it.pointer = at }

    // ---------------------------------------------------------------------------------
    // Touch and keys

    private var pointing = false

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val back = e.x < view.width / 3f
            // "Start on tap" off: the slide goes on by its delay (swipes still go on)
            if (!back && place.step + 1 >= place.steps && slides.getOrNull(place.slide)?.transition?.onClick == false) return true
            if (back) back() else forward()
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            pointing = true
            point(view.slidePoint(e.x, e.y))
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            if (abs(velocityX) < abs(velocityY)) return false
            if (velocityX < 0) forward() else back()
            return true
        }
    })

    private fun touched(event: MotionEvent): Boolean {
        if (pointing) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> point(view.slidePoint(event.x, event.y))
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    pointing = false
                    point(null)
                }
            }
        }
        gestures.onTouchEvent(event)
        return true
    }

    private fun pressed(code: Int, event: KeyEvent): Boolean {
        val action = ShowKeys.of(code) ?: return false
        if (event.action != KeyEvent.ACTION_DOWN) return true
        when (action) {
            ShowKeys.FORWARD -> forward()
            ShowKeys.BACK -> back()
            ShowKeys.BLACK -> toggleBlack()
            ShowKeys.FIRST, ShowKeys.LAST -> {
                place.goTo(if (action == ShowKeys.FIRST) 0 else place.slides.lastIndex)
                show(atEnd = false, animate = false)
            }
            ShowKeys.END -> dialog.dismiss()
        }
        return true
    }

    // ---------------------------------------------------------------------------------
    // The presenter view, and the slides on another screen

    private fun updateStatus() {
        val seconds = (SystemClock.elapsedRealtime() - startTime) / 1000
        status.text = context.getString(
            Resources.string.editors_slides_status, place.position + 1, place.slides.size, seconds / 60, seconds % 60
        )
    }

    private fun presenterView(): View = presenter.apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(PANEL)
        setPaddingRelative(dp(16), dp(8), dp(16), dp(8))
        isVisible = false
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(status.apply { setTextColor(Color.WHITE); textSize = 16f }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            textButton("A−", Resources.string.editors_slides_notes_smaller) { resizeNotes(-1) }
            textButton("A+", Resources.string.editors_slides_notes_larger) { resizeNotes(1) }
        })
        addView(LinearLayout(context).apply {
            addView(ScrollView(context).apply {
                isFillViewport = true
                addView(notes.apply { setTextColor(Color.WHITE); textSize = NOTES_SIZE; setPaddingRelative(0, dp(4), 0, dp(4)) })
            }, LinearLayout.LayoutParams(0, MATCH, 1f))
            addView(nextSlide.apply { contentDescription = context.getString(Resources.string.editors_slides_next) }, LinearLayout.LayoutParams(
                dp(136), (dp(136) / slideAspect).toInt()
            ).apply { marginStart = dp(12) })
        }, LinearLayout.LayoutParams(MATCH, 0, 1f))
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER
            iconButton(Resources.drawable.ic_editor_skip_previous, Resources.string.editors_slides_previous) { back() }
            iconButton(Resources.drawable.ic_editor_skip_next, Resources.string.editors_slides_next) { forward() }
            textButton(context.getString(Resources.string.editors_slides_black), Resources.string.editors_slides_black) { toggleBlack() }
            textButton(context.getString(Resources.string.editors_slides_end), Resources.string.editors_slides_end) { dialog.dismiss() }
        })
    }

    private fun resizeNotes(by: Int) {
        val size = notes.textSize / context.resources.displayMetrics.scaledDensity
        notes.textSize = (size + by * 2).coerceIn(12f, 40f)
    }

    private fun LinearLayout.textButton(text: String, name: Int, onClick: () -> Unit) = addView(TextView(context).apply {
        this.text = text
        contentDescription = context.getString(name)
        TooltipCompat.setTooltipText(this, contentDescription)
        setTextColor(Color.WHITE)
        textSize = 16f
        gravity = Gravity.CENTER
        minWidth = dp(48)
        minHeight = dp(48)
        setPaddingRelative(dp(12), 0, dp(12), 0)
        setBackgroundResource(R.drawable.editor_tool_background)
        setOnClickListener { onClick() }
    })

    private fun LinearLayout.iconButton(icon: Int, name: Int, onClick: () -> Unit) = addView(ImageView(context).apply {
        setImageResource(icon)
        setColorFilter(Color.WHITE)
        contentDescription = context.getString(name)
        TooltipCompat.setTooltipText(this, contentDescription)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        setPadding(dp(12), dp(12), dp(12), dp(12))
        setBackgroundResource(R.drawable.editor_tool_background)
        setOnClickListener { onClick() }
    }, LinearLayout.LayoutParams(dp(72), dp(56)))

    // Shows the slides on another screen while there is one, the presenter view here
    private fun findScreen() {
        val display = displays?.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)?.firstOrNull()
        val shown = outside
        if (shown != null && shown.display.displayId == display?.displayId) return
        shown?.dismiss()
        outside = display?.let { OutsideScreen(context, it) }?.takeIf { screen ->
            try {
                screen.show()
                true
            } catch (_: WindowManager.InvalidDisplayException) {
                // Gone meanwhile
                false
            }
        }
        presenterButton.isVisible = outside == null
        if (outside != null) presenter.isVisible = true else if (shown != null) presenter.isVisible = false
        // As sharp as the larger of the screens needs them
        val here = view.slideSize()
        val there = outside?.slideSize() ?: (0 to 0)
        val size = if (there.first > here.first) there else here
        if (size != pictureSize) {
            pictureSize = size
            pictures.values.forEach { it.cancel() }
            pictures.clear()
        }
        if (outside != null || shown != null) show(atEnd = false, animate = false)
    }

    private inner class OutsideScreen(context: Context, display: Display) : Presentation(context, display) {
        val view = SlideView(getContext(), slideAspect)

        init {
            setContentView(view, ViewGroup.LayoutParams(MATCH, MATCH))
        }

        fun slideSize(): Pair<Int, Int> {
            val metrics = resources.displayMetrics
            val width = minOf(metrics.widthPixels, (metrics.heightPixels * slideAspect).toInt())
            return width.coerceAtLeast(1) to (width / slideAspect).toInt().coerceAtLeast(1)
        }
    }

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val PANEL = 0xFF1E1E1E.toInt()
        const val NOTES_SIZE = 18f
    }
}
