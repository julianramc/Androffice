package lib.localai.text

/** A text that grows while another process writes it: only what is new is sent, in pieces of a size it can send. */
object GrowingText {

    /** [text] takes the place of all there is from [at] on. */
    data class Piece(val at: Int, val text: String)

    class Sender(private val maxPiece: Int) {

        private var sent = ""

        fun pieces(text: String): List<Piece> {
            val same = sent.commonPrefixWith(text).length
            if (same == text.length && same == sent.length) return emptyList()
            sent = text
            if (same == text.length) return listOf(Piece(same, ""))
            return (same until text.length step maxPiece).map { Piece(it, text.substring(it, minOf(it + maxPiece, text.length))) }
        }
    }

    class Receiver {

        private val received = StringBuilder()

        val text get() = received.toString()

        fun add(piece: Piece) {
            received.setLength(piece.at)
            received.append(piece.text)
        }
    }
}
