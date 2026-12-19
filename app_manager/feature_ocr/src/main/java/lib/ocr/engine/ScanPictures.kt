package lib.ocr.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import lib.ocr.scan.EdgeFinder
import lib.ocr.scan.Point
import lib.ocr.scan.Quad
import java.io.File
import kotlin.math.roundToInt

/** How a scanned page looks. */
enum class ScanFilter { COLOR, GRAY, DOCUMENT }

/** Photos of sheets: where the sheet is, and the sheet cut out and straightened. */
internal object ScanPictures {

    /** The sheet is looked for on a copy this big. */
    private const val SEARCH_SIDE = 320
    /** A straightened page: about an A4 sheet at 200 dpi, sharp for reading and printing. */
    const val PAGE_SIDE = 2500
    private const val JPEG_QUALITY = 85
    private const val CONTRAST = 1.6f

    /** The sheet's corners on [bitmap]; the whole photo if no sheet stands out. */
    fun findSheet(bitmap: Bitmap): Quad {
        val scale = minOf(1f, SEARCH_SIDE.toFloat() / maxOf(bitmap.width, bitmap.height))
        val width = maxOf(1, (bitmap.width * scale).roundToInt())
        val height = maxOf(1, (bitmap.height * scale).roundToInt())
        val small = Bitmap.createScaledBitmap(bitmap, width, height, true)
        val pixels = IntArray(width * height)
        small.getPixels(pixels, 0, width, 0, 0, width, height)
        if (small !== bitmap) small.recycle()
        val brightness = IntArray(pixels.size) { EdgeFinder.brightness(pixels[it]) }
        val found = EdgeFinder.find(brightness, width, height) ?: return Quad.whole(bitmap.width, bitmap.height)
        return Quad.ordered(found.points.map { Point(it.x * bitmap.width / width, it.y * bitmap.height / height) })
    }

    /** The sheet within [quad] of [bitmap], as a straight page at most [maxSide] pixels a side. */
    fun straighten(bitmap: Bitmap, quad: Quad, filter: ScanFilter, maxSide: Int = PAGE_SIDE): Bitmap {
        val size = quad.straightSize(maxSide)
        val width = size.width.toFloat()
        val height = size.height.toFloat()
        val corners = quad.points.flatMap { listOf(it.x, it.y) }.toFloatArray()
        val matrix = Matrix().apply { setPolyToPoly(corners, 0, floatArrayOf(0f, 0f, width, 0f, width, height, 0f, height), 0, 4) }
        val page = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        page.eraseColor(Color.WHITE)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { colorFilter = colors(filter) }
        Canvas(page).drawBitmap(bitmap, matrix, paint)
        return page
    }

    private fun colors(filter: ScanFilter): ColorMatrixColorFilter? = when (filter) {
        ScanFilter.COLOR -> null
        ScanFilter.GRAY -> ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        // Gray with more contrast: the paper whiter, the letters darker
        ScanFilter.DOCUMENT -> {
            val shift = (-0.5f * CONTRAST + 0.5f) * 255f + 20f
            val contrast = ColorMatrix(
                floatArrayOf(
                    CONTRAST, 0f, 0f, 0f, shift,
                    0f, CONTRAST, 0f, 0f, shift,
                    0f, 0f, CONTRAST, 0f, shift,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f); postConcat(contrast) })
        }
    }

    fun turnRight(bitmap: Bitmap): Bitmap =
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(90f) }, true)

    /** At most [maxSide] pixels a side. */
    fun shrink(bitmap: Bitmap, maxSide: Int): Bitmap {
        val scale = maxSide.toFloat() / maxOf(bitmap.width, bitmap.height)
        if (scale >= 1f) return bitmap
        return Bitmap.createScaledBitmap(bitmap, maxOf(1, (bitmap.width * scale).roundToInt()), maxOf(1, (bitmap.height * scale).roundToInt()), true)
    }

    fun saveJpeg(bitmap: Bitmap, file: File) {
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
    }
}
