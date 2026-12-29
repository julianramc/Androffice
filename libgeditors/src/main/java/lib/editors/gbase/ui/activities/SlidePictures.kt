package lib.editors.gbase.ui.activities

import android.graphics.Bitmap
import android.util.Log
import java.nio.IntBuffer
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sqrt
import kotlinx.coroutines.withContext
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorEngine
import lib.editors.gbase.show.LayerPixels
import lib.editors.gbase.show.SlideMotion
import lib.editors.gbase.show.SlidePicture

/** Draws the slides of a slideshow: a picture of each object that moves, and of what stays between them. */
internal object SlidePictures {

    /** The slide at the size in pixels; without its animations if they can't be read, null if it can't be drawn. */
    suspend fun load(document: EditorDocument, slide: Int, width: Int, height: Int, slideWidthMm: Double): SlidePicture? =
        withContext(EditorEngine.dispatcher) {
            runCatching { draw(document, slide, width, height, slideWidthMm) }
                .onFailure { Log.w("EditorViewer", "slide ${slide + 1} without its animations", it) }.getOrNull()
                ?: runCatching { still(document, slide, width, height, slideWidthMm) }.getOrNull()
        }

    private fun still(document: EditorDocument, slide: Int, width: Int, height: Int, slideWidthMm: Double): SlidePicture {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        document.renderTile(slide, width, height, 0, 0, bitmap)
        return SlidePicture(SlideMotion.STILL, listOf(SlidePicture.Layer(bitmap, 0, 0)), width, height, (width / slideWidthMm).toFloat())
    }

    private fun draw(document: EditorDocument, slide: Int, fullWidth: Int, fullHeight: Int, slideWidthMm: Double): SlidePicture {
        val motion = SlideMotion.of(document.slideShow(slide)) ?: SlideMotion.STILL
        if (!motion.moves && motion.layers.size == 1) return still(document, slide, fullWidth, fullHeight, slideWidthMm).let { it.with(motion) }
        // Many large objects: less sharp instead of too much memory
        val pixels = motion.layers.sumOf { area ->
            if (area == null) fullWidth.toDouble() * fullHeight else (fullWidth / slideWidthMm).let { (area.width + 2 * AROUND_MM) * it * (area.height + 2 * AROUND_MM) * it }
        }
        val share = if (pixels > MOST_PIXELS) sqrt(MOST_PIXELS / pixels) else 1.0
        val width = (fullWidth * share).toInt().coerceAtLeast(1)
        val height = (fullHeight * share).toInt().coerceAtLeast(1)
        val scale = width / slideWidthMm
        val layers = motion.layers.mapIndexed { index, area ->
            // Shadows and lines go beyond the object's place
            val left = if (area == null) 0 else floor((area.x - AROUND_MM) * scale).toInt()
            val top = if (area == null) 0 else floor((area.y - AROUND_MM) * scale).toInt()
            val right = if (area == null) width else ceil((area.x + area.width + AROUND_MM) * scale).toInt()
            val bottom = if (area == null) height else ceil((area.y + area.height + AROUND_MM) * scale).toInt()
            val bitmap = Bitmap.createBitmap((right - left).coerceIn(1, 3 * width), (bottom - top).coerceIn(1, 3 * height), Bitmap.Config.ARGB_8888)
            document.renderLayer(index, slide, width, height, left, top, bitmap)
            timesOpacity(bitmap)
            SlidePicture.Layer(bitmap, left, top)
        }
        return SlidePicture(motion, layers, width, height, scale.toFloat())
    }

    private fun timesOpacity(bitmap: Bitmap) {
        val pixels = IntBuffer.allocate(bitmap.width * bitmap.height)
        bitmap.copyPixelsToBuffer(pixels)
        LayerPixels.timesOpacity(pixels.array())
        pixels.rewind()
        bitmap.copyPixelsFromBuffer(pixels)
    }

    private const val AROUND_MM = 4.0
    private const val MOST_PIXELS = 24_000_000.0
}
