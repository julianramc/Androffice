package lib.editors.gbase.ui.views

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.min
import lib.editors.gbase.tools.CropBox

/** A whole picture with the part of it that shows, whose corners, sides and inside are dragged. */
internal class CropView(context: Context, private val picture: Bitmap, box: CropBox) : View(context) {

    var box = box
        private set

    /** The ratio the part keeps, or null. */
    var ratio: Double? = null
        set(value) {
            field = value
            if (value != null) change(box.shaped(value))
        }

    private val density = resources.displayMetrics.density
    private val picturePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val shade = Paint().apply { color = Color.argb(150, 0, 0, 0) }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeWidth = 1.5f * density
    }
    private val thirds = Paint(line).apply { alpha = 110 }
    private val grip = Paint(line).apply {
        strokeWidth = 4 * density
        strokeCap = Paint.Cap.ROUND
    }
    private val frame = RectF()
    private val source = Rect(0, 0, picture.width, picture.height)
    private var held: CropBox.Grab? = null
    private var lastX = 0f
    private var lastY = 0f

    fun change(new: CropBox) {
        box = new
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        // The whole picture, not higher than half the screen, with room for the grips
        val room = 2 * MARGIN_DP * density
        val height = min((width - room) * picture.height / picture.width, resources.displayMetrics.heightPixels * 0.5f) + room
        setMeasuredDimension(width, height.toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val margin = MARGIN_DP * density
        val scale = min((w - 2 * margin) / picture.width, (h - 2 * margin) / picture.height)
        val width = picture.width * scale
        val height = picture.height * scale
        frame.set((w - width) / 2, (h - height) / 2, (w + width) / 2, (h + height) / 2)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawBitmap(picture, source, frame, picturePaint)
        val left = frame.left + (frame.width() * box.left).toFloat()
        val top = frame.top + (frame.height() * box.top).toFloat()
        val right = frame.left + (frame.width() * box.right).toFloat()
        val bottom = frame.top + (frame.height() * box.bottom).toFloat()
        // What goes away, darker
        canvas.drawRect(frame.left, frame.top, frame.right, top, shade)
        canvas.drawRect(frame.left, bottom, frame.right, frame.bottom, shade)
        canvas.drawRect(frame.left, top, left, bottom, shade)
        canvas.drawRect(right, top, frame.right, bottom, shade)
        canvas.drawRect(left, top, right, bottom, line)
        for (third in 1..2) {
            val x = left + (right - left) * third / 3
            val y = top + (bottom - top) * third / 3
            canvas.drawLine(x, top, x, bottom, thirds)
            canvas.drawLine(left, y, right, y, thirds)
        }
        val length = min(GRIP_DP * density, min(right - left, bottom - top) / 3)
        for ((x, inX) in listOf(left to 1f, right to -1f)) for ((y, inY) in listOf(top to 1f, bottom to -1f)) {
            canvas.drawLine(x, y, x + inX * length, y, grip)
            canvas.drawLine(x, y, x, y + inY * length, grip)
        }
        val middleX = (left + right) / 2
        val middleY = (top + bottom) / 2
        for (y in listOf(top, bottom)) canvas.drawLine(middleX - length / 2, y, middleX + length / 2, y, grip)
        for (x in listOf(left, right)) canvas.drawLine(x, middleY - length / 2, x, middleY + length / 2, grip)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val reach = REACH_DP * density.toDouble()
                held = box.at((x - frame.left) / frame.width().toDouble(), (y - frame.top) / frame.height().toDouble(), reach / frame.width(), reach / frame.height())
                    ?: return false
                // The panel doesn't scroll meanwhile
                parent.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> held?.let { change(box.moved(it, (x - lastX) / frame.width().toDouble(), (y - lastY) / frame.height().toDouble(), ratio)) }
            MotionEvent.ACTION_UP -> {
                held = null
                performClick()
            }
            MotionEvent.ACTION_CANCEL -> held = null
        }
        lastX = x
        lastY = y
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    private companion object {
        const val MARGIN_DP = 16f
        const val GRIP_DP = 22f
        const val REACH_DP = 28f
    }
}
