package lib.editors.gbase.ui.views

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import lib.editors.base.engine.SlideTransition
import lib.editors.gbase.show.SlideMotion
import lib.editors.gbase.show.SlidePicture

/**
 * A slide of a slide show, as large as fits: it comes with its transition (fade, push, wipe,
 * split, cover, uncover, clock, zoom with their options; others fade), then its objects move
 * ([play]). A black screen instead, and a pointer over it.
 */
internal class SlideView(context: Context, private val slideAspect: Float) : View(context) {

    var isBlack = false
        set(value) {
            field = value
            invalidate()
        }

    /** Where the pointer is on the slide (from 0 to 1 of its width and height), null without. */
    var pointer: PointF? = null
        set(value) {
            field = value
            invalidate()
        }

    private var picture: SlidePicture? = null
    private var looks: List<SlideMotion.Look> = emptyList()

    // While a transition goes on: the slide that comes and the one that goes
    private var current: Bitmap? = null
    private var previous: Bitmap? = null
    private var transition: SlideTransition? = null
    private var progress = 1f
    private var animator: ValueAnimator? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val pointerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    // Reused while drawing transitions
    private val clipArea = RectF()
    private val clipShape = Path()

    /** The size slides are drawn at here: the largest that fits. */
    fun slideSize(): Pair<Int, Int> {
        val area = slideArea()
        return area.width().toInt().coerceAtLeast(1) to area.height().toInt().coerceAtLeast(1)
    }

    /** The place on the slide (from 0 to 1) at a point of the view, null beside it. */
    fun slidePoint(x: Float, y: Float): PointF? = slideArea().let { area ->
        PointF((x - area.left) / area.width(), (y - area.top) / area.height()).takeIf { it.x in 0f..1f && it.y in 0f..1f }
    }

    /** Another slide, as it is with [looks]; with its transition if there is one. */
    fun show(picture: SlidePicture, looks: List<SlideMotion.Look>, transition: SlideTransition?) {
        animator?.cancel()
        val before = this.picture?.takeIf { transition != null && transition.type != 0 && transition.durationMs > 0 }?.flat(this.looks)
        this.picture = picture
        this.looks = looks
        progress = 1f
        if (before == null || transition == null) {
            invalidate()
            return
        }
        previous = before
        current = picture.flat(looks)
        this.transition = transition
        progress = 0f
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = transition.durationMs.toLong()
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                progress = it.animatedValue as Float
                if (progress >= 1f) {
                    previous = null
                    current = null
                }
                invalidate()
            }
            start()
        }
    }

    /** The slide's step at [index] plays, or is as at its end at once if not [animated]. */
    fun play(index: Int, animated: Boolean = true) {
        val motion = picture?.motion ?: return
        val step = motion.steps.getOrNull(index) ?: return
        animator?.cancel()
        progress = 1f
        looks = motion.looksAt(index, if (animated) 0 else Int.MAX_VALUE)
        invalidate()
        if (!animated || step.duration == 0) return
        animator = ValueAnimator.ofInt(0, step.duration).apply {
            duration = step.duration.toLong()
            interpolator = LinearInterpolator()
            addUpdateListener {
                looks = motion.looksAt(index, it.animatedValue as Int)
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    private fun slideArea(): RectF {
        val w = width.toFloat()
        val h = height.toFloat()
        return if (w / h > slideAspect) {
            val sw = h * slideAspect
            RectF((w - sw) / 2, 0f, (w + sw) / 2, h)
        } else {
            val sh = w / slideAspect
            RectF(0f, (h - sh) / 2, w, (h + sh) / 2)
        }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.BLACK)
        if (isBlack) return
        val area = slideArea()
        val now = current
        val before = previous
        val t = transition
        if (now == null || before == null || t == null || progress >= 1f) {
            drawSlide(canvas, area)
        } else {
            drawTransition(canvas, area, now, before, t)
        }
        val at = pointer ?: return
        val x = area.left + at.x * area.width()
        val y = area.top + at.y * area.height()
        val radius = area.width() / 90
        for ((size, color) in POINTER) {
            pointerPaint.color = color
            canvas.drawCircle(x, y, radius * size, pointerPaint)
        }
    }

    private fun drawSlide(canvas: Canvas, area: RectF) {
        val slide = picture ?: return
        canvas.save()
        canvas.clipRect(area)
        canvas.translate(area.left, area.top)
        canvas.scale(area.width() / slide.width, area.height() / slide.height)
        slide.draw(canvas, looks)
        canvas.restore()
    }

    private fun drawTransition(canvas: Canvas, area: RectF, now: Bitmap, before: Bitmap, t: SlideTransition) {
        val p = progress
        // The side or corner the new slide comes from: Asc.c_oAscSlideTransitionParams left 2,
        // top 3, right 4, bottom 5, top left 6, top right 7, bottom left 8, bottom right 9
        val (fx, fy) = when (t.option) {
            2 -> -1f to 0f
            3 -> 0f to -1f
            4 -> 1f to 0f
            5 -> 0f to 1f
            6 -> -1f to -1f
            7 -> 1f to -1f
            8 -> -1f to 1f
            9 -> 1f to 1f
            else -> 1f to 0f
        }
        val w = area.width()
        val h = area.height()
        canvas.save()
        canvas.clipRect(area)
        when (t.type) {
            // Fade: smoothly, or through black (option 1)
            1 -> if (t.option == 1) {
                if (p < 0.5f) draw(canvas, before, area, 0f, 0f, ((1 - 2 * p) * 255).toInt())
                else draw(canvas, now, area, 0f, 0f, ((2 * p - 1) * 255).toInt())
            } else {
                draw(canvas, before, area, 0f, 0f, 255)
                draw(canvas, now, area, 0f, 0f, (p * 255).toInt())
            }
            // Push: both move
            2 -> {
                draw(canvas, before, area, -fx * p * w, -fy * p * h, 255)
                draw(canvas, now, area, fx * (1 - p) * w, fy * (1 - p) * h, 255)
            }
            // Wipe: the new slide is revealed from its side or corner
            3 -> {
                draw(canvas, before, area, 0f, 0f, 255)
                canvas.save()
                canvas.clipPath(wipePath(area, fx, fy, p))
                draw(canvas, now, area, 0f, 0f, 255)
                canvas.restore()
            }
            // Split: vertical (10 in, 11 out) or horizontal (12 in, 13 out) halves
            4 -> {
                val vertical = t.option == 10 || t.option == 11
                val inward = t.option == 10 || t.option == 12
                // Out: the new slide from the middle; in: from the sides, the old one in the middle
                val band = if (inward) 1 - p else p
                val middle = if (vertical) clipArea.apply { set(area.centerX() - band * w / 2, area.top, area.centerX() + band * w / 2, area.bottom) }
                else clipArea.apply { set(area.left, area.centerY() - band * h / 2, area.right, area.centerY() + band * h / 2) }
                draw(canvas, if (inward) now else before, area, 0f, 0f, 255)
                canvas.save()
                canvas.clipRect(middle)
                draw(canvas, if (inward) before else now, area, 0f, 0f, 255)
                canvas.restore()
            }
            // Uncover: the old slide moves away
            5 -> {
                draw(canvas, now, area, 0f, 0f, 255)
                draw(canvas, before, area, -fx * p * w, -fy * p * h, 255)
            }
            // Cover: the new slide moves over the old one
            6 -> {
                draw(canvas, before, area, 0f, 0f, 255)
                draw(canvas, now, area, fx * (1 - p) * w, fy * (1 - p) * h, 255)
            }
            // Clock: a hand from 12 o'clock reveals the new slide clockwise (14),
            // counterclockwise (15) or both ways (16, wedge)
            7 -> {
                draw(canvas, before, area, 0f, 0f, 255)
                val radius = kotlin.math.hypot(w, h)
                val circle = clipArea.apply { set(area.centerX() - radius, area.centerY() - radius, area.centerX() + radius, area.centerY() + radius) }
                val wedge = clipShape.apply {
                    reset()
                    moveTo(area.centerX(), area.centerY())
                    when (t.option) {
                        15 -> arcTo(circle, -90f, -360f * p)
                        16 -> arcTo(circle, -90f - 180f * p, 360f * p)
                        else -> arcTo(circle, -90f, 360f * p)
                    }
                    close()
                }
                canvas.save()
                canvas.clipPath(wedge)
                draw(canvas, now, area, 0f, 0f, 255)
                canvas.restore()
            }
            // Zoom: the new slide grows in (17), the old one shrinks away (18), or the new one
            // grows in turning (19)
            8 -> if (t.option == 18) {
                draw(canvas, now, area, 0f, 0f, 255)
                val scale = 1f - 0.7f * p
                canvas.save()
                canvas.scale(scale, scale, area.centerX(), area.centerY())
                draw(canvas, before, area, 0f, 0f, ((1 - p) * 255).toInt())
                canvas.restore()
            } else {
                draw(canvas, before, area, 0f, 0f, 255)
                val scale = 0.3f + 0.7f * p
                canvas.save()
                canvas.scale(scale, scale, area.centerX(), area.centerY())
                if (t.option == 19) canvas.rotate(360f * (1 - p), area.centerX(), area.centerY())
                draw(canvas, now, area, 0f, 0f, (p * 255).toInt())
                canvas.restore()
            }
            else -> {
                draw(canvas, before, area, 0f, 0f, 255)
                draw(canvas, now, area, 0f, 0f, (p * 255).toInt())
            }
        }
        canvas.restore()
    }

    // The part of the slide a wipe from side or corner (fx, fy) has revealed at progress p:
    // behind a line across the wipe's direction, which moves from that side or corner over
    // the whole slide
    private fun wipePath(area: RectF, fx: Float, fy: Float, p: Float): Path {
        val length = kotlin.math.hypot(fx, fy)
        val dx = -fx / length
        val dy = -fy / length
        // Where the wipe starts and how far it goes (to the farthest corner)
        val startX = if (fx < 0) area.left else if (fx > 0) area.right else area.centerX()
        val startY = if (fy < 0) area.top else if (fy > 0) area.bottom else area.centerY()
        val distance = maxOf(
            maxOf((area.left - startX) * dx + (area.top - startY) * dy, (area.right - startX) * dx + (area.top - startY) * dy),
            maxOf((area.left - startX) * dx + (area.bottom - startY) * dy, (area.right - startX) * dx + (area.bottom - startY) * dy)
        )
        val lineX = startX + dx * distance * p
        val lineY = startY + dy * distance * p
        val far = (area.width() + area.height()) * 2
        // Across the direction (nx, ny), and back towards the start
        val nx = -dy
        val ny = dx
        return clipShape.apply {
            reset()
            moveTo(lineX + nx * far, lineY + ny * far)
            lineTo(lineX - nx * far, lineY - ny * far)
            lineTo(lineX - nx * far - dx * far, lineY - ny * far - dy * far)
            lineTo(lineX + nx * far - dx * far, lineY + ny * far - dy * far)
            close()
        }
    }

    private fun draw(canvas: Canvas, bitmap: Bitmap, area: RectF, dx: Float, dy: Float, alpha: Int) {
        paint.alpha = alpha.coerceIn(0, 255)
        canvas.drawBitmap(bitmap, null, RectF(area.left + dx, area.top + dy, area.right + dx, area.bottom + dy), paint)
    }

    private companion object {
        // A red light: its glow and its middle
        val POINTER = listOf(2.2f to 0x40FF1744, 1.5f to 0x80FF1744.toInt(), 1f to 0xFFFF1744.toInt(), 0.45f to 0xFFFFCDD2.toInt())
    }
}
