package lib.editors.gbase.page

import kotlin.math.abs

/**
 * How a page looks from afar: the mean colors of its squares, [ACROSS] in a row. Two pictures of
 * the same page [differs][differsFrom] when some of it went somewhere else, disappeared or changed
 * its color, and not when only the shape of its letters is another.
 */
class PageLook private constructor(private val columns: Int, private val squares: IntArray) {

    fun differsFrom(other: PageLook): Boolean {
        if (columns != other.columns || squares.size != other.squares.size) return true
        return changedSquares(other) > MOST_CHANGED * (squares.size / CHANNELS)
    }

    /** How many squares have another color. */
    internal fun changedSquares(other: PageLook): Int = (squares.indices step CHANNELS).count { square ->
        (0 until CHANNELS).maxOf { abs(squares[square + it] - other.squares[square + it]) } > SAME_COLOR
    }

    companion object {
        /** Enough to tell a line of text from the one below. */
        const val WIDTH_PX = 480
        private const val ACROSS = 40
        private const val CHANNELS = 3
        private const val SAME_COLOR = 40
        private const val MOST_CHANGED = 0.015

        /** Of a picture of [width] by [height] pixels (0xAARRGGBB), row by row. */
        fun of(pixels: IntArray, width: Int, height: Int): PageLook {
            val side = maxOf(1, width / ACROSS)
            val columns = (width + side - 1) / side
            val rows = (height + side - 1) / side
            val sums = LongArray(columns * rows * CHANNELS)
            val counts = IntArray(columns * rows)
            for (y in 0 until height) for (x in 0 until width) {
                val square = y / side * columns + x / side
                val color = pixels[y * width + x]
                counts[square]++
                for (channel in 0 until CHANNELS) sums[square * CHANNELS + channel] += (color shr (8 * channel) and 0xFF).toLong()
            }
            return PageLook(columns, IntArray(sums.size) { (sums[it] / maxOf(1, counts[it / CHANNELS])).toInt() })
        }
    }
}
