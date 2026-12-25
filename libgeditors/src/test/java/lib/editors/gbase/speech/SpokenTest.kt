package lib.editors.gbase.speech

import org.junit.Assert.assertEquals
import org.junit.Test

class SpokenTest {

    private fun spoken(text: String, label: String = "", start: Int = 0, end: Int = text.length) =
        Spoken.of(Sentence(0, 0, SpokenBlock("a", text, label), start, end))

    @Test
    fun `a list's number is said before its first sentence only`() {
        assertEquals("1. Uno.", spoken("Uno. Dos.", "1.", 0, 4).text)
        assertEquals("Dos.", spoken("Uno. Dos.", "1.", 5, 9).text)
    }

    @Test
    fun `bullets aren't said`() {
        assertEquals("Uno", spoken("Uno", "•").text)
        assertEquals("Uno", spoken("Uno", "\uF0B7").text)
    }

    @Test
    fun `lines to fill in, leaders and pictures are silent`() {
        assertEquals("Nombre:       fecha", spoken("Nombre: _____ fecha").text)
        assertEquals("Capítulo 1       5", spoken("Capítulo 1......\t5").text)
        assertEquals("a b", spoken("a\uFFFCb").text)
        assertEquals("Bueno... no", spoken("Bueno... no").text)
    }

    @Test
    fun `a place in what is said is a place in the paragraph`() {
        val spoken = spoken("Uno. Dos tres.", "1.", 0, 4)
        assertEquals(0 until 3, spoken.range(3, 6))
        // While the number is said, the whole sentence's start
        assertEquals(null, spoken.range(0, 2))
        val second = spoken("Uno. Dos tres.", "1.", 5, 14)
        assertEquals(9 until 13, second.range(4, 8))
        assertEquals(9 until 14, second.range(4, 80))
    }

    @Test
    fun `it goes on from the word where it stopped`() {
        val sentence = Sentence(0, 0, SpokenBlock("a", "Uno dos tres", "2)"), 0, 12)
        assertEquals("dos tres", Spoken.of(sentence, from = 4).text)
        assertEquals(4 until 7, Spoken.of(sentence, from = 4).range(0, 3))
        assertEquals("2) Uno dos tres", Spoken.of(sentence, from = 0).text)
    }
}
