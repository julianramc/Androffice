package lib.localai

import lib.localai.text.GrowingText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GrowingTextTest {

    private val sender = GrowingText.Sender(maxPiece = 10)
    private val receiver = GrowingText.Receiver()

    private fun send(text: String): List<GrowingText.Piece> = sender.pieces(text).onEach(receiver::add)

    @Test
    fun `Only what is new is sent`() {
        assertEquals(listOf(GrowingText.Piece(0, "Hello")), send("Hello"))
        assertEquals(listOf(GrowingText.Piece(5, " you")), send("Hello you"))
        assertEquals("Hello you", receiver.text)
    }

    @Test
    fun `The end may change, as letters come in parts`() {
        send("canci\u00c3")
        assertEquals(listOf(GrowingText.Piece(5, "\u00f3n")), send("canci\u00f3n"))
        assertEquals("canci\u00f3n", receiver.text)
        send("can")
        assertEquals("can", receiver.text)
        send("")
        assertEquals("", receiver.text)
    }

    @Test
    fun `A long text goes in several pieces`() {
        val text = "0123456789".repeat(3) + "end"
        val pieces = send(text)
        assertEquals(4, pieces.size)
        assertTrue(pieces.all { it.text.length <= 10 })
        assertEquals(text, receiver.text)
    }

    @Test
    fun `The same text needs nothing`() {
        send("same")
        assertEquals(emptyList<GrowingText.Piece>(), send("same"))
    }
}
