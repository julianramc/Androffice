package lib.editors.gbase.ui.views

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.content.ContextCompat
import lib.editors.gbase.panel.SidePaneWidth
import lib.editors.resources.R as Resources
import kotlin.math.abs

/**
 * Between the document and the panel beside it: dragged, it makes the [pane] wider or narrower
 * when it is let go (the document is drawn again once), and a tap makes it wide or as it was.
 */
class PaneDivider(context: Context, attributes: AttributeSet?) : View(context, attributes) {

    /** What it changes the width of, the width, and where it is kept. */
    var pane: View? = null
    var kept: SidePaneWidth = SidePaneWidth(null)
    var onChanged: (Int) -> Unit = {}

    private val density = resources.displayMetrics.density
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val held = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, Resources.color.editors_accent) }
    private val still = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, Resources.color.editors_icon_disabled) }
    private var start = 0f
    private var moved = false

    private val screen get() = (rootView.width / density).toInt()
    private val towardsPane get() = if (layoutDirection == LAYOUT_DIRECTION_RTL) -1 else 1

    init {
        isClickable = true
        isFocusable = true
    }

    /** The pane as wide as it was left. */
    fun show(shown: Boolean) {
        visibility = if (shown) VISIBLE else GONE
        if (shown) setPane(kept.on((resources.displayMetrics.widthPixels / density).toInt()))
    }

    override fun onDraw(canvas: Canvas) {
        val thick = 4 * density
        val long = 40 * density
        val left = (width - thick) / 2
        val top = (height - long) / 2
        canvas.drawRoundRect(left, top, left + thick, top + long, thick / 2, thick / 2, if (moved || isPressed) held else still)
    }

    override fun performClick(): Boolean {
        super.performClick()
        changed(kept.tapped(screen))
        return true
    }

    @SuppressLint("ClickableViewAccessibility") // performClick: a touch that didn't move
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                start = event.rawX
                isPressed = true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!moved && abs(event.rawX - start) > slop) {
                    moved = true
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                if (moved) translationX = (kept.on(screen) - asked(event)) * density * towardsPane
            }
            MotionEvent.ACTION_UP -> {
                val dragged = moved
                val dp = asked(event)
                letGo()
                if (dragged) changed(kept.dropped(dp, screen)) else performClick()
            }
            MotionEvent.ACTION_CANCEL -> letGo()
        }
        invalidate()
        return true
    }

    private fun asked(event: MotionEvent) =
        kept.held((kept.on(screen) - (event.rawX - start) / density * towardsPane).toInt(), screen)

    private fun letGo() {
        moved = false
        isPressed = false
        translationX = 0f
    }

    private fun changed(dp: Int) {
        setPane(dp)
        onChanged(dp)
    }

    private fun setPane(dp: Int) {
        val pane = pane ?: return
        pane.layoutParams = pane.layoutParams.apply { width = (dp * density).toInt() }
    }
}
