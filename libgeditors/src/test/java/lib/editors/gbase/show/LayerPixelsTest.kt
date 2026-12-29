package lib.editors.gbase.show

import org.junit.Assert.assertArrayEquals
import org.junit.Test

/** The pictures of what moves on a slide, over each other. */
class LayerPixelsTest {

    private fun of(vararg pixels: Long) = IntArray(pixels.size) { pixels[it].toInt() }.also(LayerPixels::timesOpacity)

    private fun pixels(vararg pixels: Long) = IntArray(pixels.size) { pixels[it].toInt() }

    @Test
    fun `what the engine leaves empty covers nothing`() {
        // It is white without any opacity there
        assertArrayEquals(pixels(0, 0), of(0x00FFFFFF, 0x00000000))
    }

    @Test
    fun `what is painted stays`() {
        assertArrayEquals(pixels(0xFF123456, 0xFFFFFFFF), of(0xFF123456, 0xFFFFFFFF))
    }

    @Test
    fun `an edge has a part of its color`() {
        assertArrayEquals(pixels(0x80808080, 0x80402000, 0x01010000), of(0x80FFFFFF, 0x80804000, 0x01FF0000))
    }
}
