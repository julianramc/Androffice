package lib.editors.gbase.ink

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.core.view.ViewCompat
import kotlin.math.hypot
import kotlin.math.max

/**
 * Writing on a view that shows pages: what a pen (or a finger, [fingerDraws]) draws shows at once
 * and goes to the document as a whole stroke when it is lifted, so that the line keeps up with
 * the pen however long the document takes. A stroke stays on the view until the page's picture
 * has it ([Surface.isDrawn]).
 *
 * The pen's side button, and its other end, erase. Held still at the end of a line, the pen makes
 * a clean shape of it ([ShapeGuess]).
 *
 * While [active] is false a pen that is dragged starts writing ([onStart]), if [startsWithPen]; its
 * taps and presses go on to the view.
 */
class InkInput(private val view: View, private val surface: Surface) {

    /** Where the view shows its pages. */
    interface Surface {
        /** The page at (or nearest to) a view point, or -1. */
        fun pageAt(x: Float, y: Float): Int
        fun toMmX(page: Int, x: Float): Double
        fun toMmY(page: Int, y: Float): Double
        fun toViewX(page: Int, xMm: Double): Float
        fun toViewY(page: Int, yMm: Double): Float
        /** Pixels for a millimeter of the page. */
        fun scale(page: Int): Double
        /** A number that grows with each change of the page. */
        fun version(page: Int): Int
        /** Whether what the view shows of the page has all its changes up to [version]. */
        fun isDrawn(page: Int, version: Int): Boolean
        /** The pen paused: pictures of the pages held back ([isWriting]) may be made. */
        fun onPause()
    }

    interface Listener {
        /** A stroke for the document; [onDone] once its state is shown (false: it didn't take it). */
        fun onStroke(stroke: InkStroke, onDone: (Boolean) -> Unit)
        /** The eraser went along [way] (x, y pairs) with [radius], in millimeters; [onDone] once its state is shown. */
        fun onErase(page: Int, way: DoubleArray, radius: Double, onDone: () -> Unit)
        /** The pen writes on its own: the tools should show ([active] is true from here). */
        fun onStart()
    }

    private class Wet(val page: Int, val pen: InkPen, val path: Path, val line: DoubleArray) {
        // The page's version that has it; none yet
        var version: Int? = null
        var gone = false
    }

    var listener: Listener? = null

    /** Writing: the pen draws, fingers scroll and zoom ([fingerDraws]: one finger draws, two scroll). */
    var active = false
        set(value) {
            if (field == value) return
            field = value
            cancelStroke()
            pending = null
        }

    var startsWithPen = false
    var fingerDraws = false
    var tool = InkTool.PEN
    var pen = InkPen("000000", 0.7)

    /** The eraser's radius on the screen. */
    private val eraserRadius = ERASER_DP * view.resources.displayMetrics.density
    private val density = view.resources.displayMetrics.density
    private val slop = android.view.ViewConfiguration.get(view.context).scaledTouchSlop

    private val wet = mutableListOf<Wet>()

    // The stroke being drawn: its points in millimeters, the page and what draws it
    private var page = -1
    private val points = Points()
    private val path = Path()
    private var drawing = false
    private var erasing = false
    private var byPen = false
    private var pointerId = -1
    private var shape: DoubleArray? = null
    private var lastX = 0f
    private var lastY = 0f
    private var stillX = 0f
    private var stillY = 0f
    private val eraserWay = Points()
    private var lastErase = 0L

    // A pen down that may start writing: its points in the view, until it moves far enough
    private var pending: Points? = null

    private val pace = InkPace()

    /** The pen writes, or paused only for a moment. */
    val isWriting get() = pace.isWriting(SystemClock.uptimeMillis())

    /** Something written isn't in the document yet. */
    val isDelivering get() = pace.isDelivering

    /** Does it once the document has all that was written. */
    fun whenDelivered(action: () -> Unit) = pace.whenTaken(action)

    /** Whether the event is of a pen (its tip, button or eraser), not of fingers. */
    fun isPen(event: MotionEvent) = penIndex(event) >= 0

    /** Whether the event is of a pen with its side button held. */
    fun isButtonHeld(event: MotionEvent) = isPen(event) && event.buttonState and PEN_BUTTONS != 0

    private fun penIndex(event: MotionEvent) = (0 until event.pointerCount).firstOrNull {
        val type = event.getToolType(it)
        type == MotionEvent.TOOL_TYPE_STYLUS || type == MotionEvent.TOOL_TYPE_ERASER
    } ?: -1

    /** True if the event was the pen's and goes no further. */
    fun onTouch(event: MotionEvent): Boolean {
        if (!active) return watchPen(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val index = penIndex(event)
                if (index < 0 && !(fingerDraws && event.getToolType(0) == MotionEvent.TOOL_TYPE_FINGER)) return false
                return begin(event, max(index, 0))
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (!drawing) return false
                // A second finger: it was going to scroll or zoom. The pen's own stroke goes on.
                if (event.getToolType(max(event.findPointerIndex(pointerId), 0)) != MotionEvent.TOOL_TYPE_FINGER) return true
                cancelStroke()
                return false
            }
            MotionEvent.ACTION_MOVE -> if (drawing) move(event)
            MotionEvent.ACTION_UP -> if (drawing) {
                move(event)
                end()
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> if (drawing && event.getPointerId(event.actionIndex) == pointerId) {
                end()
                return true
            }
            MotionEvent.ACTION_CANCEL -> if (drawing) {
                if (PalmGuard.keepsCancelled(byPen, InkGeometry.length(points.toArray()))) end() else cancelStroke()
                return true
            }
        }
        return drawing
    }

    // Not writing yet: a pen that is dragged starts, its taps and long presses are the view's
    private fun watchPen(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            pending = null
            val index = penIndex(event)
            if (startsWithPen && index == 0 && event.buttonState and PEN_BUTTONS == 0 && surface.pageAt(event.x, event.y) >= 0) {
                pending = Points().apply { add(event.x.toDouble(), event.y.toDouble()) }
            }
            return false
        }
        val start = pending ?: return false
        if (event.actionMasked != MotionEvent.ACTION_MOVE) {
            pending = null
            return false
        }
        for (i in 0 until event.historySize) start.add(event.getHistoricalX(i).toDouble(), event.getHistoricalY(i).toDouble())
        start.add(event.x.toDouble(), event.y.toDouble())
        if (hypot(event.x - start.x(0), event.y - start.y(0)) < slop) return false
        pending = null
        val toolThen = tool
        // The view's own gestures end here: this stroke is the pen's
        active = true
        listener?.onStart()
        if (!active) return false
        if (toolThen == InkTool.ERASER) tool = InkTool.PEN
        byPen = true
        beginAt(start.x(0).toFloat(), start.y(0).toFloat(), event.getPointerId(0), eraser = false)
        for (i in 1 until start.size) moveTo(start.x(i).toFloat(), start.y(i).toFloat())
        return true
    }

    /** Leaves out a long press or selection the view made of the pen's touch. */
    fun forgetPending() {
        pending = null
    }

    private fun begin(event: MotionEvent, index: Int): Boolean {
        val type = event.getToolType(index)
        val eraser = tool == InkTool.ERASER || type == MotionEvent.TOOL_TYPE_ERASER || event.buttonState and PEN_BUTTONS != 0
        byPen = type != MotionEvent.TOOL_TYPE_FINGER
        if (!beginAt(event.getX(index), event.getY(index), event.getPointerId(index), eraser)) return false
        // Each point as the digitizer has it, not once a frame
        if (type != MotionEvent.TOOL_TYPE_FINGER && event.isFromSource(InputDevice.SOURCE_STYLUS)) view.requestUnbufferedDispatch(event)
        return true
    }

    private fun beginAt(x: Float, y: Float, pointer: Int, eraser: Boolean): Boolean {
        page = surface.pageAt(x, y)
        if (page < 0) return false
        view.parent?.requestDisallowInterceptTouchEvent(true)
        pointerId = pointer
        drawing = true
        erasing = eraser
        pace.begin(eraser)
        shape = null
        points.clear()
        path.rewind()
        eraserWay.clear()
        lastX = x
        lastY = y
        if (eraser) {
            eraserWay.add(surface.toMmX(page, x), surface.toMmY(page, y))
            lastErase = 0L
            erase()
        } else {
            points.add(surface.toMmX(page, x), surface.toMmY(page, y))
            path.moveTo(points.x(0).toFloat(), points.y(0).toFloat())
            path.lineTo(points.x(0).toFloat() + 0.01f, points.y(0).toFloat())
            watchStill(x, y)
        }
        view.invalidate()
        return true
    }

    private fun move(event: MotionEvent) {
        val index = event.findPointerIndex(pointerId)
        if (index < 0) return
        for (i in 0 until event.historySize) moveTo(event.getHistoricalX(index, i), event.getHistoricalY(index, i))
        moveTo(event.getX(index), event.getY(index))
    }

    private fun moveTo(x: Float, y: Float) {
        if (hypot(x - lastX, y - lastY) < MIN_MOVE_PX) return
        if (erasing) {
            eraserWay.add(surface.toMmX(page, x), surface.toMmY(page, y))
            lastX = x
            lastY = y
            if (SystemClock.uptimeMillis() - lastErase >= ERASE_INTERVAL_MS) erase()
            view.invalidate()
            return
        }
        // Made a clean shape: it stays until the pen is lifted
        if (shape != null) return
        val fromX = points.x(points.size - 1).toFloat()
        val fromY = points.y(points.size - 1).toFloat()
        val xMm = surface.toMmX(page, x)
        val yMm = surface.toMmY(page, y)
        points.add(xMm, yMm)
        // Smooth through the middles between the points
        path.quadTo(fromX, fromY, (fromX + xMm.toFloat()) / 2, (fromY + yMm.toFloat()) / 2)
        lastX = x
        lastY = y
        if (hypot(x - stillX, y - stillY) > STILL_DP * density) watchStill(x, y)
        view.invalidate()
    }

    private fun end() {
        drawing = false
        view.removeCallbacks(straighten)
        pace.end(SystemClock.uptimeMillis())
        if (erasing) {
            erase()
        } else {
            val curves = shape ?: StrokeFitter.fit(points.toArray(), tolerance())
            val stroke = InkStroke(page, curves, pen)
            val added = Wet(page, pen, curvePath(curves), StrokeFitter.flatten(curves))
            wet += added
            pauseLater()
            pace.given()
            listener?.onStroke(stroke) { taken ->
                if (taken) added.version = surface.version(added.page) else wet.remove(added)
                view.invalidate()
                pace.taken()
            }
        }
        view.invalidate()
    }

    /** The stroke being drawn is dropped (a second finger, the hand). */
    fun cancelStroke() {
        if (!drawing) return
        drawing = false
        view.removeCallbacks(straighten)
        pace.cancel()
        // Pictures held back for it
        pauseLater()
        view.invalidate()
    }

    /** Nothing of what was drawn is still to come: the document was opened again. */
    fun clear() {
        cancelStroke()
        pace.clear()
        wet.clear()
        view.invalidate()
    }

    private val pause = Runnable { surface.onPause() }

    private fun pauseLater() {
        view.removeCallbacks(pause)
        view.postDelayed(pause, InkPace.PAUSE_MS)
    }

    // Finer when zoomed in
    private fun tolerance() = (TOLERANCE_PX * density / surface.scale(page)).coerceIn(0.015, 0.12)

    // ---------------------------------------------------------------------------------
    // Clean shapes

    private fun watchStill(x: Float, y: Float) {
        stillX = x
        stillY = y
        view.removeCallbacks(straighten)
        if (tool != InkTool.ERASER) view.postDelayed(straighten, STILL_MS)
    }

    private val straighten = Runnable {
        if (!drawing || erasing || shape != null) return@Runnable
        val clean = ShapeGuess.guess(points.toArray()) ?: return@Runnable
        shape = clean
        path.set(curvePath(clean))
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        view.invalidate()
    }

    // ---------------------------------------------------------------------------------
    // The eraser

    private fun erase() {
        if (eraserWay.size == 0) return
        lastErase = SystemClock.uptimeMillis()
        val way = eraserWay.toArray()
        val radius = eraserRadius / surface.scale(page)
        // On from here
        val x = eraserWay.x(eraserWay.size - 1)
        val y = eraserWay.y(eraserWay.size - 1)
        eraserWay.clear()
        eraserWay.add(x, y)
        for (stroke in wet) {
            if (stroke.page == page && InkGeometry.touches(stroke.line, way, radius + stroke.pen.widthMm / 2)) stroke.gone = true
        }
        pace.given()
        listener?.onErase(page, way, radius) { pace.taken() }
    }

    // ---------------------------------------------------------------------------------
    // Drawing

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = Color.GRAY
    }

    /** What isn't in the pages' pictures yet, over them; [colors] as the pages are shown in. */
    fun draw(canvas: Canvas, colors: (Int) -> Int = { it }) {
        if (wet.isNotEmpty()) {
            wet.removeAll { stroke -> stroke.version.let { it != null && surface.isDrawn(stroke.page, it) } }
            for (stroke in wet) if (!stroke.gone) drawPath(canvas, stroke.page, stroke.path, stroke.pen, stroke.line[0], stroke.line[1], colors)
        }
        if (!drawing) return
        if (erasing) canvas.drawCircle(lastX, lastY, eraserRadius, eraserPaint)
        else drawPath(canvas, page, path, pen, points.x(0), points.y(0), colors)
    }

    private fun drawPath(canvas: Canvas, page: Int, path: Path, pen: InkPen, xMm: Double, yMm: Double, colors: (Int) -> Int) {
        val scale = surface.scale(page).toFloat()
        canvas.save()
        // By a point of it: a sheet's frozen cells don't scroll with the others
        canvas.translate(surface.toViewX(page, xMm) - xMm.toFloat() * scale, surface.toViewY(page, yMm) - yMm.toFloat() * scale)
        canvas.scale(scale, scale)
        paint.color = colors(Color.parseColor("#${pen.color}"))
        paint.alpha = Math.round(pen.opacity * 255).toInt()
        paint.strokeWidth = pen.widthMm.toFloat()
        canvas.drawPath(path, paint)
        canvas.restore()
    }

    private fun curvePath(curves: DoubleArray) = Path().apply {
        moveTo(curves[0].toFloat(), curves[1].toFloat())
        for (i in 2 until curves.size - 5 step 6) {
            cubicTo(
                curves[i].toFloat(), curves[i + 1].toFloat(), curves[i + 2].toFloat(), curves[i + 3].toFloat(), curves[i + 4].toFloat(), curves[i + 5].toFloat()
            )
        }
    }

    /**
     * While writing, the system's gestures at the edges (going back) leave the hand alone, as far
     * as Android lets an app: 200 dp of each edge, here the lower ones, where it rests.
     */
    fun excludeGestures() {
        if (!active) {
            ViewCompat.setSystemGestureExclusionRects(view, emptyList())
            return
        }
        val height = (GESTURE_DP * density).toInt()
        val edge = (EDGE_DP * density).toInt()
        ViewCompat.setSystemGestureExclusionRects(view, listOf(
            Rect(0, view.height - height, edge, view.height), Rect(view.width - edge, view.height - height, view.width, view.height)
        ))
    }

    // Growing x, y pairs
    private class Points {
        private var values = DoubleArray(256)
        var size = 0
            private set

        fun add(x: Double, y: Double) {
            if (2 * size + 2 > values.size) values = values.copyOf(values.size * 2)
            values[2 * size] = x
            values[2 * size + 1] = y
            size++
        }

        fun x(i: Int) = values[2 * i]
        fun y(i: Int) = values[2 * i + 1]
        fun toArray() = values.copyOf(2 * size)
        fun clear() {
            size = 0
        }
    }

    companion object {
        /** The buttons of a pen (S Pen: one) while it writes. */
        const val PEN_BUTTONS = MotionEvent.BUTTON_STYLUS_PRIMARY or MotionEvent.BUTTON_STYLUS_SECONDARY or MotionEvent.BUTTON_SECONDARY
        private const val ERASER_DP = 8f
        private const val MIN_MOVE_PX = 0.75f
        private const val TOLERANCE_PX = 0.35f
        private const val ERASE_INTERVAL_MS = 60L
        private const val STILL_MS = 600L
        private const val STILL_DP = 4f
        private const val GESTURE_DP = 200f
        private const val EDGE_DP = 32f
    }
}
