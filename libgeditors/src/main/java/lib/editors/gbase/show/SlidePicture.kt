package lib.editors.gbase.show

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.hypot

/**
 * A slide ready to be shown, [width] x [height] pixels of [pixelsPerMm]: the pictures of its
 * layers and how they move ([motion]). Drawn as it is at a moment, also into one picture.
 */
class SlidePicture(val motion: SlideMotion, private val layers: List<Layer>, val width: Int, val height: Int, private val pixelsPerMm: Float) {

    /** The picture of a layer, with its corner at ([left], [top]) of the slide. */
    class Layer(val bitmap: Bitmap, val left: Int, val top: Int)

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    // Reused while drawing
    private val shape = Path()
    private val matrix = Matrix()
    private val values = FloatArray(9)

    /** The same pictures with other steps. */
    fun with(motion: SlideMotion) = SlidePicture(motion, layers, width, height, pixelsPerMm)

    /** The whole slide as it is with [looks], in one picture. */
    fun flat(looks: List<SlideMotion.Look>): Bitmap {
        if (layers.size == 1 && looks.first() == SlideMotion.Look() && layers[0].bitmap.width == width && layers[0].bitmap.height == height) return layers[0].bitmap
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { draw(Canvas(it), looks) }
    }

    /** At the canvas's origin, in the slide's own pixels. */
    fun draw(canvas: Canvas, looks: List<SlideMotion.Look>) {
        layers.forEachIndexed { index, layer ->
            val look = looks.getOrNull(index) ?: return@forEachIndexed
            if (look.isVisible && look.opacity > 0) draw(canvas, layer, motion.layers.getOrNull(index), look)
        }
    }

    private fun draw(canvas: Canvas, layer: Layer, area: SlideMotion.Area?, look: SlideMotion.Look) {
        val mask = look.mask?.let(LayerMask::of)
        paint.alpha = (look.opacity * (mask?.opacity ?: 1.0) * 255).toInt().coerceIn(0, 255)
        if (paint.alpha == 0) return
        // The object's place in its slide, in pixels; the picture may begin a part of a pixel before it
        val left = (area?.x ?: 0.0).toFloat() * pixelsPerMm
        val top = (area?.y ?: 0.0).toFloat() * pixelsPerMm
        val objectWidth = area?.let { it.width.toFloat() * pixelsPerMm } ?: width.toFloat()
        val objectHeight = area?.let { it.height.toFloat() * pixelsPerMm } ?: height.toFloat()
        val saved = canvas.save()
        val place = look.place
        if (place == null) {
            canvas.translate(left, top)
        } else {
            val (a, b, c, d) = place
            values[Matrix.MSCALE_X] = a.toFloat()
            values[Matrix.MSKEW_X] = c.toFloat()
            values[Matrix.MTRANS_X] = place[4].toFloat() * pixelsPerMm
            values[Matrix.MSKEW_Y] = b.toFloat()
            values[Matrix.MSCALE_Y] = d.toFloat()
            values[Matrix.MTRANS_Y] = place[5].toFloat() * pixelsPerMm
            values[Matrix.MPERSP_2] = 1f
            matrix.setValues(values)
            canvas.concat(matrix)
        }
        if (mask != null) {
            shape.rewind()
            mask.shapes.forEach { add(it, objectWidth, objectHeight) }
            if (mask.isHidden) canvas.clipOutPath(shape) else canvas.clipPath(shape)
            canvas.translate(mask.shiftX.toFloat() * objectWidth, mask.shiftY.toFloat() * objectHeight)
        }
        canvas.drawBitmap(layer.bitmap, layer.left - left, layer.top - top, paint)
        canvas.restoreToCount(saved)
    }

    private fun add(part: LayerMask.Shape, width: Float, height: Float) {
        val x = width / 2
        val y = height / 2
        when (part) {
            is LayerMask.Box -> shape.addRect(
                part.left.toFloat() * width, part.top.toFloat() * height, part.right.toFloat() * width, part.bottom.toFloat() * height, Path.Direction.CW
            )
            is LayerMask.Oval -> (part.x.toFloat() * width to part.y.toFloat() * height).let { (rx, ry) ->
                shape.addOval(x - rx, y - ry, x + rx, y + ry, Path.Direction.CW)
            }
            is LayerMask.Diamond -> (part.x.toFloat() * width to part.y.toFloat() * height).let { (rx, ry) ->
                shape.moveTo(x, y - ry)
                shape.lineTo(x + rx, y)
                shape.lineTo(x, y + ry)
                shape.lineTo(x - rx, y)
                shape.close()
            }
            is LayerMask.Slice -> hypot(x, y).let { radius ->
                val circle = RectF(x - radius, y - radius, x + radius, y + radius)
                // A whole turn would be none
                if (part.sweep >= 359.9) shape.addOval(circle, Path.Direction.CW)
                else {
                    shape.moveTo(x, y)
                    shape.arcTo(circle, part.from.toFloat() - 90, part.sweep.toFloat())
                    shape.close()
                }
            }
        }
    }
}
