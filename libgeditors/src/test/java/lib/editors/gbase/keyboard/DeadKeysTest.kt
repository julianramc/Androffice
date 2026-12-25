package lib.editors.gbase.keyboard

import org.junit.Assert.assertEquals
import org.junit.Test

class DeadKeysTest {

    private val accents = mapOf(('´' to 'a') to 'á', ('´' to 'E') to 'É', ('¨' to 'u') to 'ü')

    private val keys = DeadKeys { accent, char -> accents[accent.toChar() to char.toChar()]?.code ?: 0 }

    private fun dead(accent: Char) = accent.code or DeadKeys.DEAD

    @Test
    fun `letters are as they are`() {
        assertEquals("a", keys.type('a'.code))
        assertEquals("ñ", keys.type('ñ'.code))
    }

    @Test
    fun `an accent waits for its letter`() {
        assertEquals("", keys.type(dead('´')))
        assertEquals("á", keys.type('a'.code))
        assertEquals("a", keys.type('a'.code))
        assertEquals("", keys.type(dead('¨')))
        assertEquals("ü", keys.type('u'.code))
    }

    @Test
    fun `without a letter it is written on its own`() {
        assertEquals("", keys.type(dead('´')))
        assertEquals("´", keys.type(' '.code))
        assertEquals("", keys.type(dead('´')))
        assertEquals("´t", keys.type('t'.code))
        assertEquals("", keys.type(dead('´')))
        assertEquals("´", keys.type(dead('´')))
        assertEquals("a", keys.type('a'.code))
    }

    @Test
    fun `forgotten when another key is pressed`() {
        assertEquals("", keys.type(dead('´')))
        keys.forget()
        assertEquals("a", keys.type('a'.code))
    }
}
