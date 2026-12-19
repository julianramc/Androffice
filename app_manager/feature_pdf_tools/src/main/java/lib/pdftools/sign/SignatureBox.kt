package lib.pdftools.sign

/**
 * A page of a PDF: its crop box (what is shown, in points, from the bottom left) and how far it
 * is turned clockwise when shown.
 */
data class PageFrame(val x: Float, val y: Float, val width: Float, val height: Float, val rotation: Int) {

    private val turn get() = ((rotation % 360) + 360) % 360

    /** Its size as shown, turned. */
    val shownSize: Pair<Float, Float> get() = if (turn == 90 || turn == 270) height to width else width to height

    /** Where a point shown at ([u], [v]) (parts of the shown width and height, from the top left) is on the page. */
    internal fun toPage(u: Float, v: Float): Pair<Float, Float> = when (turn) {
        90 -> x + v * width to y + u * height
        180 -> x + (1 - u) * width to y + v * height
        270 -> x + (1 - v) * width to y + (1 - u) * height
        else -> x + u * width to y + (1 - v) * height
    }
}

/** How to draw a picture on a page: the matrix (a b c d e f) that takes its unit square there. */
data class Placement(val a: Float, val b: Float, val c: Float, val d: Float, val e: Float, val f: Float) {
    val values get() = listOf(a, b, c, d, e, f)
}

/** Where a signature goes on a page as shown: parts of its width and height, from the top left. */
data class SignatureBox(val left: Float, val top: Float, val width: Float, val height: Float) {

    /** The signature drawn upright in the box as the page is shown, whichever way the page is turned. */
    fun placement(page: PageFrame): Placement {
        // The picture's bottom left, and the ends of its bottom and left sides
        val origin = page.toPage(left, top + height)
        val right = page.toPage(left + width, top + height)
        val up = page.toPage(left, top)
        return Placement(
            right.first - origin.first, right.second - origin.second,
            up.first - origin.first, up.second - origin.second,
            origin.first, origin.second
        )
    }

    fun moved(byX: Float, byY: Float) = copy(
        left = (left + byX).coerceIn(0f, maxOf(0f, 1f - width)),
        top = (top + byY).coerceIn(0f, maxOf(0f, 1f - height))
    )

    /** Wider by [byWidth], the same shape, on the page. */
    fun resized(byWidth: Float): SignatureBox {
        val shape = height / width
        var newWidth = (width + byWidth).coerceIn(MIN_WIDTH, maxOf(MIN_WIDTH, 1f - left))
        if (newWidth * shape > 1f - top) newWidth = maxOf(MIN_WIDTH, (1f - top) / shape)
        return copy(width = newWidth, height = newWidth * shape)
    }

    companion object {
        const val MIN_WIDTH = 0.05f
        private const val WIDTH = 0.35f
        private const val MARGIN_X = 0.05f
        private const val MARGIN_Y = 0.08f

        /** At the bottom right of a page shown [pageWidth] x [pageHeight], as wide as a signature usually is. */
        fun initial(signatureAspect: Float, pageWidth: Float, pageHeight: Float): SignatureBox {
            val height = minOf(0.9f, WIDTH * pageWidth / signatureAspect / pageHeight)
            val width = height * signatureAspect * pageHeight / pageWidth
            return SignatureBox(1f - MARGIN_X - width, maxOf(0f, 1f - MARGIN_Y - height), width, height)
        }
    }
}

/** The part of a drawing pad with ink, from left to right and top to bottom, in pixels. */
data class Bounds(val left: Float, val top: Float, val right: Float, val bottom: Float)

object Ink {

    /** What was drawn ([strokes] of points), with [padding] around, on a [width] x [height] pad. */
    fun bounds(strokes: List<List<Pair<Float, Float>>>, padding: Float, width: Int, height: Int): Bounds? {
        val points = strokes.flatten()
        if (points.isEmpty()) return null
        return Bounds(
            (points.minOf { it.first } - padding).coerceIn(0f, width.toFloat()),
            (points.minOf { it.second } - padding).coerceIn(0f, height.toFloat()),
            (points.maxOf { it.first } + padding).coerceIn(0f, width.toFloat()),
            (points.maxOf { it.second } + padding).coerceIn(0f, height.toFloat())
        )
    }
}
