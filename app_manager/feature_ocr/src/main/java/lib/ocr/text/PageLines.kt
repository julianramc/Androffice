package lib.ocr.text

import kotlin.math.roundToInt

/** Gathers the text a PDF's page has into lines with their places, as if they were read from a picture. */
class PageLines {

    /** A letter that starts at [x] and stands on [baseline], [width] wide, of a font of this [size]; in points. */
    class Letter(val x: Float, val baseline: Float, val width: Float, val size: Float)

    private val ended = mutableListOf<OcrLine>()
    private val words = mutableListOf<OcrWord>()

    fun word(text: String, letters: List<Letter>) {
        if (text.isBlank() || letters.isEmpty()) return
        val baseline = letters.maxOf { it.baseline }
        val size = letters.maxOf { it.size }
        words += OcrWord(
            text.trim(),
            Box(scaled(letters.minOf { it.x }), scaled(baseline - size * ABOVE), scaled(letters.maxOf { it.x + it.width }), scaled(baseline + size * BELOW))
        )
    }

    fun endLine() {
        if (words.isEmpty()) return
        val box = Box(words.minOf { it.box.left }, words.minOf { it.box.top }, words.maxOf { it.box.right }, words.maxOf { it.box.bottom })
        ended += OcrLine(words.joinToString(" ") { it.text }, box, words.toList())
        words.clear()
    }

    fun lines(): List<OcrLine> {
        endLine()
        return ended.toList()
    }

    private fun scaled(points: Float) = (points * SCALE).roundToInt()

    private companion object {
        // Boxes are whole numbers: a point is this many
        const val SCALE = 10
        // Of the letters' size, how much is over and under the line they stand on
        const val ABOVE = 0.78f
        const val BELOW = 0.22f
    }
}
