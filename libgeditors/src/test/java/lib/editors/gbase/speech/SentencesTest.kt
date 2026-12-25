package lib.editors.gbase.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SentencesTest {

    private fun split(text: String) = Sentences.of(text).map { text.substring(it.first, it.last + 1) }

    @Test
    fun `sentences end at a point, a question or an exclamation`() =
        assertEquals(
            listOf("Hola a todos.", "¿Cómo están?", "¡Muy bien!", "Gracias"),
            split("Hola a todos. ¿Cómo están? ¡Muy bien! Gracias")
        )

    @Test
    fun `quotes and brackets that close stay with their sentence`() =
        assertEquals(listOf("Dijo «ya voy.»", "(Y no vino.)", "Fin."), split("Dijo «ya voy.» (Y no vino.) Fin."))

    @Test
    fun `abbreviations, initials and numbers don't end one`() {
        assertEquals(listOf("El Sr. Ramírez y la Dra. Gómez vinieron."), split("El Sr. Ramírez y la Dra. Gómez vinieron."))
        assertEquals(listOf("Vea la fig. 3 y el art. 5.", "No."), split("Vea la fig. 3 y el art. 5. No."))
        assertEquals(listOf("Dijo que no.", "Luego salió."), split("Dijo que no. Luego salió."))
        assertEquals(listOf("La circular No. 12 de 2026."), split("La circular No. 12 de 2026."))
        assertEquals(listOf("J. R. Tolkien nació en 1892."), split("J. R. Tolkien nació en 1892."))
        assertEquals(listOf("Viajó a EE. UU. en 3.5 horas."), split("Viajó a EE. UU. en 3.5 horas."))
        assertEquals(listOf("Compró pan, leche, etc. y se fue."), split("Compró pan, leche, etc. y se fue."))
    }

    @Test
    fun `lines are read apart`() = assertEquals(listOf("Uno", "dos"), split("Uno\n dos "))

    @Test
    fun `text that is written without spaces`() = assertEquals(listOf("你好。", "再见！"), split("你好。再见！"))

    @Test
    fun `what has no letters or digits isn't read`() {
        assertEquals(emptyList<String>(), split(" ... — \uFFFC "))
        assertEquals(listOf("a"), split("***\na\n---"))
    }

    @Test
    fun `a very long one is cut where one breathes`() {
        val part = "una frase que sigue y sigue sin terminar nunca"
        val text = List(20) { part }.joinToString(", ") + "."
        val pieces = split(text)
        assertTrue(pieces.size > 1)
        assertTrue(pieces.all { it.length <= Sentences.LONGEST })
        assertTrue(pieces.dropLast(1).all { it.endsWith(",") })
        assertEquals(text, pieces.joinToString(" "))
        val unbroken = "x".repeat(2 * Sentences.LONGEST + 5)
        assertEquals(unbroken, split(unbroken).joinToString(""))
    }
}
