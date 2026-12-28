package lib.pdftools.sign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignatureLayoutTest {

    // Every letter half as wide as its size
    private fun of(width: Float, height: Float, aspect: Float?, vararg lines: String) =
        SignatureLayout.of(width, height, aspect, lines.toList()) { text, size -> text.length * size / 2 }

    @Test
    fun `lines alone go in the middle, as large as usual`() {
        val layout = of(200f, 60f, null, "Ana", "Hoy")
        assertNull(layout.picture)
        assertEquals(9f, layout.size)
        assertTrue(layout.lines[0].y > layout.lines[1].y)
        assertEquals(60f, layout.lines[0].y + 9 + (layout.lines[1].y - 1.8f), 0.1f)
    }

    @Test
    fun `smaller to fit the width and the height`() {
        assertTrue(of(50f, 60f, null, "A longer name here").let { it.size < 9 && it.lines[0].text.length * it.size / 2 <= 50 })
        val low = of(200f, 10f, null, "One", "Two")
        assertTrue(low.size * 2 * 1.2f <= 10 && low.lines.all { it.y >= 0 && it.y + low.size <= 10.5 })
    }

    @Test
    fun `cut where not even small letters fit`() {
        val line = of(20f, 60f, null, "A name that is much longer than its box").lines[0].text
        assertTrue(line.endsWith("...") && line.length * 3 / 2f <= 20)
    }

    @Test
    fun `the drawn signature above the lines, with its shape`() {
        val layout = of(120f, 60f, 3f, "Ana Gómez", "28/12/2026")
        val picture = layout.picture!!
        assertEquals(3f, picture.width / picture.height, 0.01f)
        assertTrue(picture.width <= 120 && picture.y + picture.height <= 60)
        assertTrue(layout.lines.all { it.y + layout.size * 0.8f <= picture.y + 1 })
    }
}
