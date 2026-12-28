package lib.pdftools

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.EOFException

class PixelsTest {

    private fun input(vararg values: Int) = ByteArrayInputStream(ByteArray(values.size) { values[it].toByte() })
    private fun gray(value: Int) = 0xFF shl 24 or (value shl 16) or (value shl 8) or value

    @Test
    fun `colors are read as they are`() {
        val pixels = Pixels.read(input(1, 2, 3, 250, 251, 252), 2, 1, components = 3, sample = 1)
        assertEquals(2, pixels.width)
        assertEquals(1, pixels.height)
        assertArrayEquals(intArrayOf(0xFF010203.toInt(), 0xFFFAFBFC.toInt()), pixels.colors)
    }

    @Test
    fun `smaller, each one is the average of those it stands for`() {
        val pixels = Pixels.read(input(10, 20, 100, 30, 40, 200), 3, 2, components = 1, sample = 2)
        assertEquals(2, pixels.width)
        assertEquals(1, pixels.height)
        assertArrayEquals(intArrayOf(gray(25), gray(150)), pixels.colors)
    }

    @Test(expected = EOFException::class)
    fun `a picture cut short is none`() {
        Pixels.read(input(1, 2, 3), 2, 2, components = 1, sample = 1)
    }
}
