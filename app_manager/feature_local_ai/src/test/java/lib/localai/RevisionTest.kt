package lib.localai

import lib.localai.text.Revision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RevisionTest {

    // "one [two|too] three"
    private fun shown(before: String, after: String) = Revision.of(before, after).pieces.joinToString("") {
        when (it) {
            is Revision.Same -> it.text
            is Revision.Change -> "[${it.before}|${it.after}]"
        }
    }

    @Test
    fun `equal texts have no changes`() {
        assertEquals("Hola, mundo.", shown("Hola, mundo.", "Hola, mundo."))
        assertFalse(Revision.of("a b", "a b").hasChanges)
        assertEquals("", shown("", ""))
    }

    @Test
    fun `words change as a whole`() {
        assertEquals("Ayer [fuimo|fuimos] a la [reunion|reunión].", shown("Ayer fuimo a la reunion.", "Ayer fuimos a la reunión."))
    }

    @Test
    fun `what is added and what is taken away`() {
        assertEquals("Hola[|,] Ana", shown("Hola Ana", "Hola, Ana"))
        assertEquals("El [el |]perro", shown("El el perro", "El perro"))
        assertEquals("[|¿]Vienes[|?]", shown("Vienes", "¿Vienes?"))
    }

    @Test
    fun `changes with only a space between them are one`() {
        assertEquals("[aver si|a ver sí] vienes", shown("aver si vienes", "a ver sí vienes"))
    }

    @Test
    fun `a text that has nothing to do with the other changes whole`() {
        val revision = Revision.of("uno dos", "three")
        assertEquals("uno dos", revision.result { false })
        assertEquals("three", revision.result { true })
    }

    @Test
    fun `each change can be left as it was`() {
        val revision = Revision.of("Ayer fuimo a la reunion.", "Ayer fuimos a la reunión.")
        assertEquals(2, revision.changes.size)
        assertEquals("Ayer fuimos a la reunion.", revision.result { it == 0 })
        assertEquals("Ayer fuimo a la reunión.", revision.result { it == 1 })
        assertEquals("Ayer fuimos a la reunión.", revision.result { true })
        assertEquals("Ayer fuimo a la reunion.", revision.result { false })
    }

    @Test
    fun `both texts come out as they were, whatever they are`() {
        val random = java.util.Random(7)
        val words = listOf("a", "b", "c", " ", " ", "\n", ",", ".", "ñ", "\uD83D\uDE00")
        repeat(300) {
            val before = (0..random.nextInt(30)).joinToString("") { words[random.nextInt(words.size)] }
            val after = (0..random.nextInt(30)).joinToString("") { words[random.nextInt(words.size)] }
            val revision = Revision.of(before, after)
            assertEquals(before, revision.result { false })
            assertEquals(after, revision.result { true })
        }
    }

    @Test
    fun `many changes in a document of many lines are all told apart`() {
        val before = (1..3000).joinToString("\n") { "la linea numero $it de un texto" }
        val after = before.replace("linea", "línea").replace("numero", "número")
        val revision = Revision.of(before, after)
        assertEquals(3000, revision.changes.size)
        assertEquals(after, revision.result { true })
        assertEquals(before, revision.result { false })
    }

    @Test
    fun `a long document is compared in a moment`() {
        val before = (1..40_000).joinToString(" ") { "palabra$it" }
        val after = (1..40_000).joinToString(" ") { if (it % 50 == 0) "cambio$it" else "palabra$it" }
        val start = System.nanoTime()
        val revision = Revision.of(before, after)
        assertEquals(800, revision.changes.size)
        assertEquals(after, revision.result { true })
        assertTrue(System.nanoTime() - start < 5_000_000_000)
        // And one that is all different ends too
        val other = (1..40_000).joinToString(" ") { "otra$it" }
        assertEquals(other, Revision.of(before, other).result { true })
        assertTrue(System.nanoTime() - start < 10_000_000_000)
    }
}
