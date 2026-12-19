package lib.ocr.scan

import java.text.Normalizer

/** Text that the PDF's standard font (Helvetica, WinAnsiEncoding) can write: others become "?". */
object WinAnsi {

    // Windows-1252's letters and signs between 0x80 and 0x9F
    private const val EXTRA = "€‚ƒ„…†‡ˆ‰Š‹ŒŽ‘’“”•–—˜™š›œžŸ"

    fun clean(text: String): String {
        val composed = Normalizer.normalize(text, Normalizer.Form.NFC)
        val result = StringBuilder(composed.length)
        var index = 0
        while (index < composed.length) {
            val code = composed.codePointAt(index)
            index += Character.charCount(code)
            result.append(
                when {
                    code < 0x20 || code in 0x7F..0x9F -> ' '
                    code < 0x7F || code in 0xA0..0xFF -> code.toChar()
                    code < 0x10000 && code.toChar() in EXTRA -> code.toChar()
                    else -> '?'
                }
            )
        }
        return result.toString()
    }
}
