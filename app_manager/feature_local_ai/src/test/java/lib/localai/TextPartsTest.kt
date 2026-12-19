package lib.localai

import lib.localai.text.TextParts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextPartsTest {

    // A token is a word
    private val count: (String) -> Int = { text -> text.split(Regex("\\s+")).count { it.isNotEmpty() } }

    @Test
    fun `a short text stays whole`() {
        assertEquals(listOf("One two.\nThree."), TextParts.split("One two.\nThree.\n", 10, count))
    }

    @Test
    fun `nothing has no parts`() {
        assertEquals(emptyList<String>(), TextParts.split(" \n ", 10, count))
    }

    @Test
    fun `paragraphs are kept together where they fit`() {
        assertEquals(listOf("a b c\nd e", "f g h"), TextParts.split("a b c\nd e\nf g h", 5, count))
    }

    @Test
    fun `a long paragraph is split at its sentences`() {
        assertEquals(listOf("A b c.", "D e f."), TextParts.split("A b c. D e f.", 4, count))
    }

    @Test
    fun `a text without spaces is split too`() {
        val parts = TextParts.split("x".repeat(100), 10) { it.length }
        assertTrue(parts.all { it.length <= 10 })
        assertEquals("x".repeat(100), parts.joinToString(""))
    }

    @Test
    fun `nothing is lost`() {
        val text = (1..500).joinToString(" ") { if (it % 7 == 0) "w$it.\n" else "w$it" }
        val parts = TextParts.split(text, 20, count)
        assertTrue(parts.all { count(it) <= 20 })
        assertEquals(text.split(Regex("\\s+")).filter { it.isNotEmpty() }, parts.flatMap { it.split(Regex("\\s+")) })
    }

    @Test
    fun `parts about the question are found and keep their order`() {
        val parts = listOf("El clima fue bueno.", "La garantía dura dos años.", "Precio total: 300.", "La garantia no cubre golpes.")
        assertEquals(listOf(parts[1], parts[3]), TextParts.relevant(parts, "¿Cuánto dura la garantía?", 11, count))
    }

    @Test
    fun `without common words the beginning is used`() {
        assertEquals(listOf("a b", "c d"), TextParts.relevant(listOf("a b", "c d", "e f"), "¿xyz?", 4, count))
    }
}
