package lib.localai

import lib.localai.text.TokenizerLetters
import org.junit.Assert.assertEquals
import org.junit.Test

class TokenizerLettersTest {

    // Like the tokenizer of the models: the longest known piece first, single characters otherwise
    private val pieces = listOf("pid", "ió", "reg", " ent", "Ã³", "ÃŃ", "Â¿", " R", "os")
    private fun count(text: String): Int {
        var position = 0
        var tokens = 0
        while (position < text.length) {
            position += pieces.filter { text.startsWith(it, position) }.maxOfOrNull { it.length } ?: 1
            tokens++
        }
        return tokens
    }

    private val letters = TokenizerLetters(::count)

    @Test
    fun `letters that are a token of their own are written the model's way`() {
        assertEquals("entregÃ³", letters.encode("entregó"))
        assertEquals("Marta RÃŃos", letters.encode("Marta Ríos"))
        assertEquals("Â¿Y?\nx", letters.encode("¿Y?\nx"))
    }

    @Test
    fun `letters within a larger token stay`() {
        assertEquals("pidió", letters.encode("pidió"))
    }

    @Test
    fun `the model's letters are read`() {
        assertEquals("pidió a Ríos: ¿qué?", letters.decode("pidiÃ³ a RÃŃos: Â¿qué?"))
        assertEquals("Ã 100 €", letters.decode("Ã 100 €"))
    }
}
