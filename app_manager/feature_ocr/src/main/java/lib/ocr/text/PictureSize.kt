package lib.ocr.text

import kotlin.math.sqrt

/** How big a picture is read: sharp enough for small letters, small enough for the memory. */
data class PictureSize(val width: Int, val height: Int) {

    companion object {
        const val MAX_SIDE = 4000
        private const val MAX_PIXELS = 12_000_000
        private const val DPI = 300
        private const val POINTS_PER_INCH = 72f

        /** The size to draw a PDF page in, from its size in points. */
        fun ofPage(widthPoints: Float, heightPoints: Float): PictureSize {
            val width = maxOf(widthPoints, 1f) * DPI / POINTS_PER_INCH
            val height = maxOf(heightPoints, 1f) * DPI / POINTS_PER_INCH
            val scale = minOf(1f, MAX_SIDE / maxOf(width, height), sqrt(MAX_PIXELS / (width * height)))
            return PictureSize(maxOf(1, (width * scale + 0.001f).toInt()), maxOf(1, (height * scale + 0.001f).toInt()))
        }

        /** By how much to shrink a photo when it's opened (Android's inSampleSize: 1, 2, 4...). */
        fun sampling(width: Int, height: Int): Int {
            var sample = 1
            while (maxOf(width, height) / sample > MAX_SIDE) sample *= 2
            return sample
        }
    }
}
