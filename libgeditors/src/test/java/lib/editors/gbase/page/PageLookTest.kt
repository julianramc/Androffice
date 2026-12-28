package lib.editors.gbase.page

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageLookTest {

    private class Picture(val width: Int = 480, val height: Int = 620, background: Int = 0xFFFFFF) {
        val pixels = IntArray(width * height) { 0xFF shl 24 or background }

        fun box(x: Int, y: Int, boxWidth: Int, boxHeight: Int, color: Int) = apply {
            for (row in y until minOf(height, y + boxHeight)) for (column in x until minOf(width, x + boxWidth)) {
                pixels[row * width + column] = 0xFF shl 24 or color
            }
        }

        // Lines of letters, a mark of [letter] pixels every 6
        fun text(x: Int = 60, y: Int = 80, lines: Int = 14, letter: Int = 3) = apply {
            for (line in 0 until lines) for (mark in 0 until 50) box(x + mark * 6, y + line * 16, letter, 7, 0x000000)
        }

        fun turned() = Picture(width, height).also { turned -> pixels.indices.forEach { turned.pixels[pixels.size - 1 - it] = pixels[it] } }

        val look get() = PageLook.of(pixels, width, height)
    }

    @Test
    fun `the same page with other letters`() {
        assertFalse(Picture().text().look.differsFrom(Picture().text().look))
        assertFalse("bolder", Picture().text(letter = 3).look.differsFrom(Picture().text(letter = 4).look))
        assertFalse("a bit further", Picture().text().look.differsFrom(Picture().text(x = 62, y = 81).look))
    }

    @Test
    fun `text that went somewhere else`() {
        assertTrue("turned", Picture().text().look.differsFrom(Picture().text().turned().look))
        assertTrue("lower", Picture().text().look.differsFrom(Picture().text(y = 330).look))
        assertTrue("gone", Picture().text().look.differsFrom(Picture().look))
    }

    @Test
    fun `a picture that isn't there and another background`() {
        val page = Picture().text().box(300, 450, 110, 60, 0x3366CC)
        assertTrue(page.look.differsFrom(Picture().text().look))
        assertTrue(Picture().text().look.differsFrom(Picture(background = 0xCCCCCC).text().look))
        assertFalse("a slightly different white", Picture().text().look.differsFrom(Picture(background = 0xF4F6FF).text().look))
    }

    @Test
    fun `pages of other sizes, and tiny ones`() {
        assertTrue(Picture().look.differsFrom(Picture(height = 480).look))
        assertFalse(Picture(3, 2).look.differsFrom(Picture(3, 2).look))
    }
}
