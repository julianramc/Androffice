package lib.editors.gbase.ui.views

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.content.ContextCompat
import lib.editors.base.engine.TabStop
import lib.editors.gbase.page.RulerModel
import lib.editors.gbase.page.RulerModel.Change
import lib.editors.gbase.page.RulerModel.Grab
import lib.editors.gbase.page.RulerModel.Handle
import lib.editors.resources.R as Resources
import kotlin.math.abs

/**
 * The ruler above the page (or, [vertical], at its left, with the top and bottom margins): the
 * page's margins, the paragraph's indents and tabs, dragged by hand. A tap on the text's part adds
 * a tab, one pulled down goes away.
 */
@SuppressLint("ViewConstructor")
internal class RulerView(context: Context, private val vertical: Boolean) : View(context) {

    /** The page at the cursor; null: no ruler. */
    var model: RulerModel? = null
        set(value) {
            if (grab != null) return
            field = value
            preview = null
            invalidate()
        }

    /** Where a place on the page's edge is on this view (pixels), and how many a millimeter has. */
    var toView: (mm: Double) -> Float = { 0f }
    var pixelsPerMm: () -> Double = { 1.0 }

    var onChange: (Change) -> Unit = {}

    /** A line goes over the page there while something is dragged, with how far it is from the text's side; null after it. */
    var onGuide: (mm: Double?, text: String) -> Unit = { _, _ -> }

    /** A tab was tapped, to choose what it is like. */
    var onTab: (index: Int, x: Float) -> Unit = { _, _ -> }

    private val density = resources.displayMetrics.density
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val point = java.text.DecimalFormatSymbols.getInstance().decimalSeparator

    private var grab: Grab? = null
    private var dragging = false
    private var pulledOff = false
    private var downX = 0f
    private var downY = 0f
    // As it will be when the finger lets go
    private var preview: RulerModel? = null
    private var change: Change? = null

    private fun paint(color: Int, stroke: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = ContextCompat.getColor(context, color)
        if (stroke) {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * density
        }
    }

    private val ground = paint(Resources.color.editors_sheet_header)
    private val marginPaint = paint(Resources.color.editors_sheet_header_line)
    private val textPaint = paint(Resources.color.editors_bar)
    private val linePaint = paint(Resources.color.editors_icon_disabled)
    private val numberPaint = paint(Resources.color.editors_icon).apply {
        textSize = 9 * resources.displayMetrics.scaledDensity
        textAlign = Paint.Align.CENTER
    }
    private val handlePaint = paint(Resources.color.editors_selection_handle)
    private val tabPaint = paint(Resources.color.editors_icon, stroke = true).apply { strokeWidth = 2 * density }

    init {
        contentDescription = context.getString(Resources.string.editors_ruler)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), ground)
        val shown = preview ?: model ?: return
        // Along the ruler, whichever way it goes
        canvas.save()
        val thickness = (if (vertical) width else height).toFloat()
        val length = (if (vertical) height else width).toFloat()
        val ruler = shown.ruler
        val near = thickness * 0.2f
        val far = thickness * 0.8f
        fun band(from: Float, to: Float, paint: Paint) {
            if (vertical) canvas.drawRect(near, from, far, to, paint) else canvas.drawRect(from, near, to, far, paint)
        }
        val size = if (vertical) ruler.height else ruler.width
        val start = if (vertical) ruler.top else ruler.left
        val end = if (vertical) ruler.bottom else ruler.right
        band(toView(0.0), toView(size), marginPaint)
        band(toView(start), toView(end), textPaint)

        val centimeter = (pixelsPerMm() * 10).toFloat()
        val every = when {
            centimeter < 11 * density -> 5
            centimeter < 20 * density -> 2
            else -> 1
        }
        for (number in RulerModel.centimeters(start, 0.0, size)) {
            val at = toView(start + number * 10)
            if (at < -centimeter || at > length + centimeter) continue
            if (number != 0 && number % every == 0) {
                if (vertical) canvas.drawText(abs(number).toString(), thickness / 2, at - (numberPaint.ascent() + numberPaint.descent()) / 2, numberPaint)
                else canvas.drawText(abs(number).toString(), at, thickness / 2 - (numberPaint.ascent() + numberPaint.descent()) / 2, numberPaint)
            }
            // The half between two
            if (centimeter >= 20 * density) {
                val half = at + centimeter / 2
                if (vertical) canvas.drawLine(thickness * 0.4f, half, thickness * 0.6f, half, linePaint) else canvas.drawLine(half, thickness * 0.4f, half, thickness * 0.6f, linePaint)
            }
        }
        if (!vertical) drawHandles(canvas, shown, thickness)
        canvas.restore()
    }

    private fun drawHandles(canvas: Canvas, shown: RulerModel, height: Float) {
        val half = 6 * density
        fun triangle(at: Float, down: Boolean) = canvas.drawPath(Path().apply {
            val base = if (down) 0f else height
            val tip = if (down) height * 0.42f else height * 0.58f
            moveTo(at - half, base)
            lineTo(at + half, base)
            lineTo(at + half, base + (tip - base) * 0.4f)
            lineTo(at, tip)
            lineTo(at - half, base + (tip - base) * 0.4f)
            close()
        }, handlePaint)
        for ((index, tab) in shown.ruler.tabs.withIndex()) {
            val at = toView(shown.place(Grab(Handle.TAB, index)))
            val top = height * 0.5f
            val bottom = height * 0.82f
            canvas.drawLine(at, top, at, bottom, tabPaint)
            val from = if (tab.type == TabStop.LEFT) at else at - half
            val to = if (tab.type == TabStop.RIGHT) at else at + half
            canvas.drawLine(from, bottom, to, bottom, tabPaint)
            if (tab.type == TabStop.DECIMAL) canvas.drawCircle(at + half * 0.7f, top + density, 1.2f * density, tabPaint)
        }
        triangle(toView(shown.place(Grab(Handle.FIRST_LINE))), down = true)
        triangle(toView(shown.place(Grab(Handle.LEFT))), down = false)
        triangle(toView(shown.place(Grab(Handle.RIGHT))), down = false)
    }

    private fun toMm(event: MotionEvent): Double = ((if (vertical) event.y else event.x) - toView(0.0)) / pixelsPerMm()

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val model = model ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val reach = TOUCH_DP * density / pixelsPerMm()
                val mm = toMm(event)
                grab = if (!vertical) model.at(mm, event.y < height / 2f, reach)
                else listOf(Handle.MARGIN_TOP, Handle.MARGIN_BOTTOM).map { Grab(it) }.minBy { abs(model.place(it) - mm) }.takeIf { abs(model.place(it) - mm) <= reach }
                dragging = false
                pulledOff = false
                change = null
                downX = event.x
                downY = event.y
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                val grab = grab ?: return true
                if (!dragging) {
                    if (abs(event.x - downX) < slop && abs(event.y - downY) < slop) return true
                    dragging = true
                    performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                }
                // From where the handle is, not from where the finger took it
                val moved = if (vertical) event.y - downY else event.x - downX
                val target = model.place(grab) + moved / pixelsPerMm()
                pulledOff = grab.handle == Handle.TAB && event.y > height + PULL_DP * density
                val next = if (pulledOff) model.withoutTab(grab.tab) else model.moved(grab, target)
                change = next
                preview = model.after(next)
                if (pulledOff) onGuide(null, "") else guide(grab, next)
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                val grab = grab
                val change = change
                this.grab = null
                onGuide(null, "")
                when {
                    dragging -> if (change != null && change != unchanged(model, grab)) onChange(change) else preview = null
                    grab?.handle == Handle.TAB -> onTab(grab.tab, event.x)
                    grab == null && !vertical -> model.withTab(toMm(event))?.let {
                        preview = model.after(it)
                        performClick()
                        onChange(it)
                    }
                }
                dragging = false
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> {
                grab = null
                dragging = false
                preview = null
                onGuide(null, "")
                invalidate()
            }
        }
        return true
    }

    private fun unchanged(model: RulerModel, grab: Grab?) = grab?.let { model.moved(it, model.place(it)) }?.takeIf { model.after(it).ruler == model.ruler }

    // A tab may have another place in the list after it is dragged past others
    private fun guide(grab: Grab, change: Change) {
        val model = model ?: return
        val after = preview ?: return
        val place = if (grab.handle != Handle.TAB) after.place(grab) else {
            val others = model.ruler.tabs.filterIndexed { index, _ -> index != grab.tab }
            val moved = (change as Change.Tabs).tabs.firstOrNull { it !in others } ?: return
            after.ruler.left + moved.atMm
        }
        val from = when (grab.handle) {
            Handle.RIGHT -> after.ruler.right - place
            Handle.MARGIN_RIGHT -> after.ruler.width - place
            Handle.MARGIN_BOTTOM -> after.ruler.height - place
            Handle.MARGIN_LEFT, Handle.MARGIN_TOP -> place
            else -> place - after.ruler.left
        }
        onGuide(place, context.getString(Resources.string.editors_format_cm_value, RulerModel.text(from, point)))
    }

    override fun performClick(): Boolean = super.performClick()

    private companion object {
        const val TOUCH_DP = 18
        const val PULL_DP = 28
    }
}
