package lib.ocr.scan

import lib.ocr.text.Box

/**
 * Where the text read from a scan goes on its PDF page: invisible, over the words of the picture,
 * so it can be found, selected and copied.
 */
object TextLayer {

    /** The letters' size for the height of a line of text. */
    const val FONT_PER_HEIGHT = 1f
    /** How far the letters stand above a line's bottom, for its height (the part of g, p, y below). */
    const val DESCENT = 0.2f
    /** The longest side of a page, in points: A4's. */
    private const val PAGE_LONG_SIDE = 842f

    /** Where a line goes on a page, in points, from its bottom left. */
    data class Place(val x: Float, val baseline: Float, val width: Float, val fontSize: Float)

    /** The size of a page, in points, for a scan [width] x [height] pixels: as big as an A4 sheet. */
    fun pageSize(width: Int, height: Int): Pair<Float, Float> {
        val scale = PAGE_LONG_SIDE / maxOf(width, height, 1)
        return width * scale to height * scale
    }

    /** Where the line in [box] of a picture goes on the page; null if it isn't on the picture. */
    fun place(box: Box, pictureWidth: Int, pictureHeight: Int, pageWidth: Float, pageHeight: Float): Place? {
        val left = box.left.coerceIn(0, pictureWidth)
        val right = box.right.coerceIn(0, pictureWidth)
        val top = box.top.coerceIn(0, pictureHeight)
        val bottom = box.bottom.coerceIn(0, pictureHeight)
        if (right <= left || bottom <= top) return null
        val scaleX = pageWidth / pictureWidth
        val scaleY = pageHeight / pictureHeight
        val height = (bottom - top) * scaleY
        return Place(
            x = left * scaleX,
            baseline = pageHeight - bottom * scaleY + height * DESCENT,
            width = (right - left) * scaleX,
            fontSize = height * FONT_PER_HEIGHT
        )
    }

    /** The horizontal scaling (percent) that makes a text as wide as its line. */
    fun stretch(textWidthAtSize: Float, lineWidth: Float): Float =
        if (textWidthAtSize <= 0f) 100f else lineWidth / textWidthAtSize * 100f
}
