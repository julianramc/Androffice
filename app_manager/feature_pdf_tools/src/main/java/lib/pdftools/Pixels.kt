package lib.pdftools

import java.io.DataInputStream
import java.io.InputStream

/** A picture's [colors], as Android's bitmaps take them. */
internal class Pixels private constructor(val width: Int, val height: Int, val colors: IntArray) {

    companion object {
        /**
         * Reads [width] by [height] pixels of [components] bytes (1: grays; 3: red, green and blue).
         * Each square of [sample] by [sample] becomes one, so that a big picture needs little memory.
         */
        fun read(input: InputStream, width: Int, height: Int, components: Int, sample: Int): Pixels {
            val data = DataInputStream(input)
            val newWidth = (width + sample - 1) / sample
            val newHeight = (height + sample - 1) / sample
            val colors = IntArray(newWidth * newHeight)
            val row = ByteArray(width * components)
            val sums = IntArray(newWidth * components)
            for (newRow in 0 until newHeight) {
                sums.fill(0)
                val rows = minOf(sample, height - newRow * sample)
                repeat(rows) {
                    data.readFully(row)
                    for (index in row.indices) sums[index / components / sample * components + index % components] += row[index].toInt() and 0xFF
                }
                for (column in 0 until newWidth) {
                    val count = rows * minOf(sample, width - column * sample)
                    fun value(component: Int) = sums[column * components + component % components] / count
                    colors[newRow * newWidth + column] = OPAQUE or (value(0) shl 16) or (value(1) shl 8) or value(2)
                }
            }
            return Pixels(newWidth, newHeight, colors)
        }

        private const val OPAQUE = 0xFF shl 24
    }
}
