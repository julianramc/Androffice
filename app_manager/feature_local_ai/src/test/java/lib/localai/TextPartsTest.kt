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
    fun `the spaces between the parts are known, to put a text together again`() {
        val text = "A b c. D e f.\n\nG h i.\n"
        val ranges = TextParts.ranges(text, 4, count)
        assertEquals(listOf("A b c.", "D e f.", "G h i."), ranges.map { text.substring(it.start, it.end) })
        assertEquals(listOf(" ", "\n\n"), ranges.zipWithNext { one, next -> text.substring(one.end, next.start) })
    }

    @Test
    fun `passages begin with the last 10 to 15 percent of the one before`() {
        val text = (1..1000).joinToString(" ") { if (it % 9 == 0) "w$it." else "w$it" }
        val passages = TextParts.passages(text, 100, count)
        assertTrue(passages.size > 9)
        assertTrue(passages.all { count(text.substring(it.start, it.end)) <= 100 })
        passages.zipWithNext { one, next ->
            val shared = count(text.substring(next.start, one.end))
            assertTrue("$shared words are shared", shared in 10..15)
        }
        assertEquals(0 to text.length, passages.first().start to passages.last().end)
    }

    @Test
    fun `passages overlap in the middle of a long sentence too, at a word`() {
        val text = (1..500).joinToString(" ") { "word$it" }
        TextParts.passages(text, 40, count).zipWithNext { one, next ->
            assertTrue(count(text.substring(next.start, one.end)) in 4..6)
            assertTrue(text.startsWith("word", next.start))
        }
    }

    @Test
    fun `passages of a text without spaces overlap too`() {
        val text = "\uD83D\uDE00".repeat(300)
        val passages = TextParts.passages(text, 50) { it.length }
        assertTrue(passages.size > 1)
        passages.zipWithNext { one, next -> assertTrue(next.start < one.end) }
        assertTrue(passages.none { text[it.start].isLowSurrogate() || text[it.end - 1].isHighSurrogate() })
    }

    @Test
    fun `an answer at the edge of a passage is whole in one of them`() {
        val filler = { from: Int, to: Int -> (from..to).joinToString(" ") { "x$it" } }
        val text = "${filler(1, 95)}. La multa por mora es del cinco por ciento mensual. ${filler(96, 200)}."
        assertTrue(TextParts.passages(text, 104, count).any { "multa por mora es del cinco por ciento mensual" in text.substring(it.start, it.end) })
        assertTrue(TextParts.passages(text, 100, count).any { "multa por mora es del cinco por ciento mensual" in text.substring(it.start, it.end) })
    }

    @Test
    fun `parts about the question are found and keep their order`() {
        val text = "El clima fue bueno.\nLa garantía dura dos años.\nPrecio total: 300.\nLa garantia no cubre golpes."
        assertEquals("La garantía dura dos años.\nLa garantia no cubre golpes.", TextParts.about(text, "¿Cuánto dura la garantía?", 11, 5, count))
    }

    @Test
    fun `what two passages share is given once`() {
        val words = (1..200).map { if (it in 80..110) "garantia$it" else "x$it" }
        val given = TextParts.about(words.joinToString(" "), "garantia95 garantia80 garantia110", 150, 50, count)
        assertEquals(given.split(Regex("\\s+")).size, given.split(Regex("\\s+")).toSet().size)
        assertTrue((80..110).all { "garantia$it" in given })
    }

    @Test
    fun `without common words the beginning is used`() {
        assertEquals("a b\nc d", TextParts.about("a b\nc d\ne f", "¿xyz?", 4, 2, count))
    }
}
