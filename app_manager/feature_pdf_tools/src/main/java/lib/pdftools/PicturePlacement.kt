package lib.pdftools

/**
 * Where a picture goes on an A4 page of its own, which lies if the picture does. The matrix (a to f)
 * takes a square of side 1 there, as PDFs draw pictures.
 */
internal data class PicturePlacement(
    val paperWidth: Float,
    val paperHeight: Float,
    val a: Float,
    val b: Float,
    val c: Float,
    val d: Float,
    val e: Float,
    val f: Float
) {
    companion object {
        private const val SHORT = 595.27563f
        private const val LONG = 841.8898f
        private const val MARGIN = 24f

        /** [degrees]: to the right, in quarters of a turn. */
        fun of(width: Int, height: Int, degrees: Int): PicturePlacement {
            val turn = degrees.mod(360)
            val isOnItsSide = turn == 90 || turn == 270
            val turnedWidth = if (isOnItsSide) height else width
            val turnedHeight = if (isOnItsSide) width else height
            val paperWidth = if (turnedHeight >= turnedWidth) SHORT else LONG
            val paperHeight = if (turnedHeight >= turnedWidth) LONG else SHORT
            val scale = minOf((paperWidth - 2 * MARGIN) / turnedWidth, (paperHeight - 2 * MARGIN) / turnedHeight)
            val w = turnedWidth * scale
            val h = turnedHeight * scale
            val left = (paperWidth - w) / 2
            val bottom = (paperHeight - h) / 2
            return when (turn) {
                90 -> PicturePlacement(paperWidth, paperHeight, 0f, -h, w, 0f, left, bottom + h)
                180 -> PicturePlacement(paperWidth, paperHeight, -w, 0f, 0f, -h, left + w, bottom + h)
                270 -> PicturePlacement(paperWidth, paperHeight, 0f, h, -w, 0f, left + w, bottom)
                else -> PicturePlacement(paperWidth, paperHeight, w, 0f, 0f, h, left, bottom)
            }
        }
    }
}
