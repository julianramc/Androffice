package lib.editors.gbase.reader

import kotlin.math.roundToInt

/**
 * How pages are shown to read them comfortably; the document itself keeps its colours.
 *
 * [matrix]: an [android.graphics.ColorMatrix] (4 rows of 5: the factors of red, green, blue and
 * alpha and what is added), or null to show the document's colours.
 */
enum class PageColors(val matrix: FloatArray?) {
    ORIGINAL(null),

    /** Light and dark swapped, with colours keeping their hue; neither goes to the extreme, which glares. */
    NIGHT(swapLightness(darkest = 24f, lightest = 226f)),

    /** As [NIGHT], with black paper: OLED screens turn those pixels off. */
    AMOLED(swapLightness(darkest = 0f, lightest = 226f)),

    /** Warm paper, as in books. */
    SEPIA(
        floatArrayOf(
            0.72f, 0f, 0f, 0f, 62f,
            0f, 0.72f, 0f, 0f, 50f,
            0f, 0f, 0.64f, 0f, 34f,
            0f, 0f, 0f, 1f, 0f
        )
    );

    /** A colour (ARGB) as it's shown. */
    fun apply(color: Int): Int {
        val matrix = matrix ?: return color
        val parts = intArrayOf(color shr 16 and 0xFF, color shr 8 and 0xFF, color and 0xFF, color ushr 24)
        fun part(row: Int): Int {
            val sum = (0 until 4).fold(matrix[row * 5 + 4]) { sum, i -> sum + matrix[row * 5 + i] * parts[i] }
            return sum.roundToInt().coerceIn(0, 255)
        }
        return (part(3) shl 24) or (part(0) shl 16) or (part(1) shl 8) or part(2)
    }

    /** The colour around the pages, given the screen's usual one. */
    fun surroundings(usual: Int): Int = if (this == AMOLED) BLACK else usual

    companion object {
        private const val BLACK = 0xFF000000.toInt()

        fun from(name: String?): PageColors = entries.find { it.name == name } ?: ORIGINAL
    }
}

// Twice the brightness taken from each colour, and white added: grey is inverted, the
// differences between red, green and blue (the hue) stay
private fun swapLightness(darkest: Float, lightest: Float): FloatArray {
    val range = (lightest - darkest) / 255f
    val brightness = floatArrayOf(0.299f, 0.587f, 0.114f)
    return FloatArray(20) { index ->
        val row = index / 5
        val column = index % 5
        when {
            row == 3 -> if (column == 3) 1f else 0f
            column == 4 -> lightest
            column == 3 -> 0f
            else -> range * ((if (row == column) 1f else 0f) - 2 * brightness[column])
        }
    }
}
