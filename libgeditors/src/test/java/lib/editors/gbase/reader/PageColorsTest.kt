package lib.editors.gbase.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageColorsTest {

    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()

    private fun red(color: Int) = color shr 16 and 0xFF
    private fun green(color: Int) = color shr 8 and 0xFF
    private fun blue(color: Int) = color and 0xFF

    @Test
    fun `the document's colours aren't filtered`() {
        assertNull(PageColors.ORIGINAL.matrix)
        assertEquals(white, PageColors.ORIGINAL.apply(white))
    }

    @Test
    fun `at night the paper is dark and the text light`() {
        assertTrue(red(PageColors.NIGHT.apply(white)) < 0x30)
        assertTrue(red(PageColors.NIGHT.apply(black)) > 0xD0)
    }

    @Test
    fun `at night blue links stay blue`() {
        val link = PageColors.NIGHT.apply(0xFF0000FF.toInt())
        assertTrue(blue(link) > red(link) && blue(link) > green(link))
    }

    @Test
    fun `on OLED screens the paper is off, and links keep their hue`() {
        assertEquals(black, PageColors.AMOLED.apply(white))
        assertTrue(red(PageColors.AMOLED.apply(black)) > 0xD0)
        val link = PageColors.AMOLED.apply(0xFF0000FF.toInt())
        assertTrue(blue(link) > red(link) && blue(link) > green(link))
    }

    @Test
    fun `what surrounds the pages is black too only on OLED screens`() {
        assertEquals(black, PageColors.AMOLED.surroundings(0xFFE0E0E0.toInt()))
        assertEquals(0xFFE0E0E0.toInt(), PageColors.NIGHT.surroundings(0xFFE0E0E0.toInt()))
    }

    @Test
    fun `sepia paper is warm and its text stays dark`() {
        val paper = PageColors.SEPIA.apply(white)
        assertTrue(red(paper) > green(paper) && green(paper) > blue(paper) && blue(paper) > 0xA0)
        assertTrue(red(PageColors.SEPIA.apply(black)) < 0x60)
    }

    @Test
    fun `filtering keeps the opacity`() {
        assertEquals(0x80, PageColors.NIGHT.apply(0x80FFFFFF.toInt()) ushr 24)
    }

    @Test
    fun `the saved choice is read back`() {
        PageColors.entries.forEach { assertEquals(it, PageColors.from(it.name)) }
        assertEquals(PageColors.ORIGINAL, PageColors.from(null))
        assertEquals(PageColors.ORIGINAL, PageColors.from("OTHER"))
    }
}
