package lib.pdftools

/** How much is kept of the pictures of a new PDF. Text and drawings are always kept whole. */
internal enum class Quality(
    private val dpi: Int,
    /** For [android.graphics.Bitmap.compress], from 0 to 1. */
    val jpeg: Float,
    // How many times the pixels it needs a picture already in a PDF may have before it's touched
    private val spare: Float,
    private val maxBytesPerPixel: Float
) {
    /** Photos and pages as they are. */
    ORIGINAL(dpi = 0, jpeg = 0.95f, spare = 1f, maxBytesPerPixel = Float.MAX_VALUE),
    /** Sharp in print. Scans of up to 300 dpi stay as they are. */
    BALANCED(dpi = 200, jpeg = 0.85f, spare = 1.6f, maxBytesPerPixel = Float.MAX_VALUE),
    /** To send: sharp on a screen. */
    LIGHT(dpi = 140, jpeg = 0.6f, spare = 1f, maxBytesPerPixel = 0.25f);

    /** The longest side of a picture on a paper whose longest side is [paper] points. */
    fun maxPixels(paper: Float): Int = if (this == ORIGINAL) Int.MAX_VALUE else pixels(paper).toInt()

    /** Whether a picture that is in a PDF, in [bytes], should be made smaller. */
    fun isTooMuch(width: Int, height: Int, bytes: Long, paper: Float): Boolean = this != ORIGINAL &&
        (maxOf(width, height) > pixels(paper) * spare || bytes > maxBytesPerPixel * width * height)

    private fun pixels(paper: Float) = maxOf(paper, A4) / POINTS_PER_INCH * dpi

    companion object {
        private const val A4 = 842f
        private const val POINTS_PER_INCH = 72f
        private const val WORTH_IT = 0.8
        private const val LEAST_SAVING = 3

        /** Whether the new picture takes enough less: each time some detail is lost. */
        fun isWorthIt(before: Long, after: Long): Boolean = after < before * WORTH_IT

        /** How much less, in percent, [after] is than [before]; null when it's hardly any. */
        fun saving(before: Long, after: Long): Int? =
            if (before <= 0) null else ((before - after) * 100 / before).toInt().takeIf { it >= LEAST_SAVING }

        /** How many pixels in a row can be read as one (a power of 2) for [needed] of [longest] to be left. */
        fun sample(longest: Int, needed: Int): Int = Integer.highestOneBit(maxOf(1, longest / maxOf(1, needed)))
    }
}
