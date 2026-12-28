package lib.pdftools.sign

/**
 * How a signature with a certificate looks in its box, from the bottom left: the drawn signature
 * above and the lines (who, when) below it, as large as they fit.
 */
internal class SignatureLayout(val picture: Place?, val size: Float, val lines: List<Line>) {

    data class Place(val x: Float, val y: Float, val width: Float, val height: Float)
    data class Line(val text: String, val x: Float, val y: Float)

    companion object {
        private const val LARGEST = 9f
        private const val SMALLEST = 3f
        private const val STEP = 0.25f
        private const val LEADING = 1.2f
        // Of the height, for the lines below a drawn signature
        private const val LINES_PART = 0.45f

        /** [aspect]: the width of the drawn signature by its height, null without one. [measure]: how wide a text of a size is. */
        fun of(width: Float, height: Float, aspect: Float?, lines: List<String>, measure: (String, Float) -> Float): SignatureLayout {
            val room = if (aspect == null) height else height * LINES_PART
            var size = LARGEST
            while (size > SMALLEST && (lines.size * size * LEADING > room || lines.any { measure(it, size) > width })) size -= STEP
            val textHeight = lines.size * size * LEADING
            val top = if (aspect == null) (height + textHeight) / 2 else textHeight
            val placed = lines.mapIndexed { index, line -> Line(shortened(line, width, size, measure), 0f, top - (index + 1) * size * LEADING + size * (LEADING - 1)) }
            val picture = aspect?.let {
                val free = height - textHeight
                val shown = minOf(width, free * it)
                Place(0f, textHeight + (free - shown / it) / 2, shown, shown / it)
            }
            return SignatureLayout(picture, size, placed)
        }

        private fun shortened(text: String, width: Float, size: Float, measure: (String, Float) -> Float): String {
            if (measure(text, size) <= width) return text
            var end = text.length
            while (end > 1 && measure(text.take(end) + "...", size) > width) end--
            return text.take(end) + "..."
        }
    }
}
