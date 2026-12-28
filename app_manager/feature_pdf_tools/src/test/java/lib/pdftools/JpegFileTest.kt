package lib.pdftools

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JpegFileTest {

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    private fun segment(marker: Int, data: ByteArray): ByteArray {
        val length = data.size + 2
        return bytes(0xFF, marker, length shr 8, length and 0xFF) + data
    }

    private val start = bytes(0xFF, 0xD8)
    private val end = bytes(0xFF, 0xD9)
    private val jfif = segment(0xE0, "JFIF".toByteArray())
    private val exif = segment(0xE1, "Exif: taken at home".toByteArray())
    private val colors = segment(0xE2, "ICC_PROFILE".toByteArray())
    private val more = segment(0xE2, "MPF".toByteArray())
    private val comment = segment(0xFE, "by me".toByteArray())
    private val tables = segment(0xDB, bytes(1, 2, 3))

    // 8 bits, 1500 high, 2000 wide
    private fun frame(components: Int, marker: Int = 0xC0) =
        segment(marker, bytes(8, 1500 shr 8, 1500 and 0xFF, 2000 shr 8, 2000 and 0xFF, components) + ByteArray(3 * components))

    // With a 0xFF of the picture itself (0xFF00) and a restart mark, which end nothing
    private val scan = segment(0xDA, bytes(1, 1, 0)) + bytes(1, 2, 0xFF, 0x00, 3, 0xFF, 0xD0, 4)

    @Test
    fun `tells its size and its colors`() {
        val jpeg = JpegFile.of(start + jfif + tables + frame(3) + scan + end)!!
        assertEquals(2000, jpeg.width)
        assertEquals(1500, jpeg.height)
        assertEquals(3, jpeg.components)
        assertEquals(1, JpegFile.of(start + frame(1, marker = 0xC2) + scan + end)!!.components)
    }

    @Test
    fun `nothing about who took it and where stays`() {
        val jpeg = JpegFile.of(start + jfif + exif + colors + comment + tables + frame(3) + scan + end)!!
        assertArrayEquals(start + jfif + colors + tables + frame(3) + scan + end, jpeg.clean)
    }

    @Test
    fun `what cameras add after the picture goes too`() {
        val video = "a video of the moment".toByteArray()
        val jpeg = JpegFile.of(start + jfif + more + frame(3) + scan + scan + end + start + exif + end + video)!!
        assertArrayEquals(start + jfif + frame(3) + scan + scan + end, jpeg.clean)
    }

    @Test
    fun `other files are none`() {
        assertNull(JpegFile.of("%PDF-1.7".toByteArray()))
        assertNull(JpegFile.of(ByteArray(0)))
        assertNull(JpegFile.of(start + jfif + end))
        // Cut short
        assertNull(JpegFile.of(start + jfif + frame(3).copyOf(6)))
        assertNull(JpegFile.of(start + frame(3) + scan))
    }
}
