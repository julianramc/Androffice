package lib.editors.gbase.ink

import android.os.Build
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.MotionEvent
import kotlin.math.max

/**
 * Stands before a window's views: what the hand touches while a pen writes doesn't reach them
 * (see [PalmGuard]), neither the document nor the tools around it.
 *
 * It also makes a pen's events what views understand: Samsung's S Pen, with its button held,
 * sends actions of its own (211 to 214) instead of down, up, move and cancel.
 */
class PenFilter(
    metrics: DisplayMetrics,
    /** Whether a point of the window is on the document, not on the tools. */
    private val isOnDocument: (x: Float, y: Float) -> Boolean,
    /** Gives an event to the views. */
    private val dispatch: (MotionEvent) -> Boolean
) {

    private val guard = PalmGuard()
    private val pixelsPerMm = max(metrics.xdpi, metrics.ydpi) / 25.4f
    // The gesture of fingers under way, to cancel it
    private var fingersDownTime = 0L

    /** A pen was used since the window opened. */
    val penSeen get() = guard.penSeen

    /** Called when a pen is used for the first time. */
    var onPenSeen: (() -> Unit)? = null

    /** Called when a pen touches, before the views get it. */
    var onPenDown: (() -> Unit)? = null

    fun onTouch(event: MotionEvent): Boolean {
        val pen = withStandardAction(event)
        if (pen != null) {
            track(pen)
            return dispatch(pen).also { pen.recycle() }
        }
        if (isPen(event)) {
            track(event)
            return dispatch(event)
        }
        if (event.getToolType(0) != MotionEvent.TOOL_TYPE_FINGER) return dispatch(event)
        val counts = when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                fingersDownTime = event.downTime
                guard.fingersDown(event.eventTime, sizeMm(event), isOnDocument(event.x, event.y))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> !guard.fingersUp()
            else -> {
                if (guard.fingersMove(sizeMm(event))) cancelFingers()
                !guard.isIgnoringFingers
            }
        }
        if (!counts) return true
        // The system found it was a palm
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && event.actionMasked == MotionEvent.ACTION_UP &&
            event.flags and MotionEvent.FLAG_CANCELED != 0
        ) {
            cancelFingers()
            return true
        }
        return dispatch(event)
    }

    /** The pen above the screen: hover events. */
    fun onHover(event: MotionEvent) {
        if (!isPen(event)) return
        val first = !guard.penSeen
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> guard.penHover(event.eventTime)
            MotionEvent.ACTION_HOVER_EXIT -> guard.penHoverEnd(event.eventTime)
        }
        if (first && guard.penSeen) onPenSeen?.invoke()
    }

    // The pen's touches, before the views get them: what a hand did so far ends first
    private fun track(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val first = !guard.penSeen
                if (guard.penDown(event.eventTime)) cancelFingers()
                if (first) onPenSeen?.invoke()
                onPenDown?.invoke()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> guard.penUp(event.eventTime)
        }
    }

    private fun cancelFingers() {
        val cancel = MotionEvent.obtain(fingersDownTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        dispatch(cancel)
        cancel.recycle()
    }

    private fun isPen(event: MotionEvent): Boolean {
        val type = event.getToolType(0)
        return type == MotionEvent.TOOL_TYPE_STYLUS || type == MotionEvent.TOOL_TYPE_ERASER
    }

    private fun sizeMm(event: MotionEvent) = (0 until event.pointerCount).maxOf { event.getTouchMajor(it) } / pixelsPerMm

    // A pen's event with its button held as Samsung sends it, with a standard action and the
    // button; null for any other
    private fun withStandardAction(event: MotionEvent): MotionEvent? {
        val action = when (event.action) {
            SAMSUNG_DOWN -> MotionEvent.ACTION_DOWN
            SAMSUNG_UP -> MotionEvent.ACTION_UP
            SAMSUNG_MOVE -> MotionEvent.ACTION_MOVE
            SAMSUNG_CANCEL -> MotionEvent.ACTION_CANCEL
            else -> return null
        }
        val properties = arrayOf(MotionEvent.PointerProperties().also { event.getPointerProperties(0, it) })
        fun coordinates(history: Int) = arrayOf(MotionEvent.PointerCoords().also {
            if (history < 0) event.getPointerCoords(0, it) else event.getHistoricalPointerCoords(0, history, it)
        })
        val hasHistory = event.historySize > 0
        val copy = MotionEvent.obtain(
            event.downTime, if (hasHistory) event.getHistoricalEventTime(0) else event.eventTime, action, 1, properties,
            coordinates(if (hasHistory) 0 else -1), event.metaState, event.buttonState or MotionEvent.BUTTON_STYLUS_PRIMARY,
            event.xPrecision, event.yPrecision, event.deviceId, event.edgeFlags, event.source, event.flags
        )
        if (hasHistory) {
            for (i in 1 until event.historySize) copy.addBatch(event.getHistoricalEventTime(i), coordinates(i), event.metaState)
            copy.addBatch(event.eventTime, coordinates(-1), event.metaState)
        }
        return copy
    }

    private companion object {
        const val SAMSUNG_DOWN = 211
        const val SAMSUNG_UP = 212
        const val SAMSUNG_MOVE = 213
        const val SAMSUNG_CANCEL = 214
    }
}
