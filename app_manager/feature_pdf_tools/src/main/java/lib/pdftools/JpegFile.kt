package lib.pdftools

import java.io.ByteArrayOutputStream

/**
 * What a PDF needs to know of a JPEG to show it as it is. [components]: 1 for grays, 3 for colors, 4
 * for print. [clean]: the picture without what isn't one, such as who took it, where and when, or
 * the video that some cameras add.
 */
internal class JpegFile private constructor(val width: Int, val height: Int, val components: Int, val clean: ByteArray) {

    /** Reads the parts of the file: each starts with 0xFF and its mark. */
    private class Reader(private val bytes: ByteArray) {

        private val out = ByteArrayOutputStream(bytes.size)
        private var at = 0
        private var width = 0
        private var height = 0
        private var components = 0

        fun read(): JpegFile? {
            if (bytes.size < 4 || number(0) != START) return null
            keep(2)
            while (at + 1 < bytes.size) {
                if (byte(at) != 0xFF) return null
                val mark = byte(at + 1)
                when {
                    // Only fills the room between two parts
                    mark == 0xFF -> at++
                    mark == END -> {
                        keep(2)
                        return if (components == 0) null else JpegFile(width, height, components, out.toByteArray())
                    }
                    else -> if (!part(mark)) return null
                }
            }
            return null
        }

        private fun part(mark: Int): Boolean {
            if (at + 4 > bytes.size) return false
            val length = 2 + number(at + 2)
            if (length < 4 || at + length > bytes.size) return false
            if (mark in FRAMES) {
                // Others hold more than 8 bits, or are written in a way that PDFs don't know
                if (mark > LAST_KNOWN_FRAME || length < 10 || byte(at + 4) != 8) return false
                height = number(at + 5)
                width = number(at + 7)
                components = byte(at + 9)
            }
            if (belongs(mark, at + 4)) keep(length) else at += length
            if (mark == SCAN) keep(scanLength())
            return true
        }

        // The picture itself: 0xFF is followed there by 0, or by a mark to start again from
        private fun scanLength(): Int {
            var end = at
            while (end + 1 < bytes.size && (byte(end) != 0xFF || byte(end + 1).let { it == 0 || it in RESTARTS })) end++
            return end - at
        }

        private fun belongs(mark: Int, data: Int) = when (mark) {
            // The colors' profile; other parts with this mark are about more pictures
            PROFILE -> PROFILE_NAME.indices.all { data + it < bytes.size && byte(data + it) == PROFILE_NAME[it].code }
            // How the first and the last of them say to read the colors
            FIRST_DATA, ADOBE -> true
            in DATA, COMMENT -> false
            else -> true
        }

        private fun keep(length: Int) {
            out.write(bytes, at, length)
            at += length
        }

        private fun byte(index: Int) = bytes[index].toInt() and 0xFF

        private fun number(index: Int) = byte(index) shl 8 or byte(index + 1)
    }

    companion object {
        private const val START = 0xFFD8
        private const val END = 0xD9
        private const val SCAN = 0xDA
        private const val COMMENT = 0xFE
        private const val FIRST_DATA = 0xE0
        private const val PROFILE = 0xE2
        private const val ADOBE = 0xEE
        private const val LAST_KNOWN_FRAME = 0xC2
        private const val PROFILE_NAME = "ICC_PROFILE"
        private val DATA = 0xE0..0xEF
        private val RESTARTS = 0xD0..0xD7
        // Without the tables that are among them
        private val FRAMES = (0xC0..0xCF).toSet() - setOf(0xC4, 0xC8, 0xCC)

        /** Null if [bytes] aren't a JPEG that a PDF can show. */
        fun of(bytes: ByteArray): JpegFile? = Reader(bytes).read()
    }
}
