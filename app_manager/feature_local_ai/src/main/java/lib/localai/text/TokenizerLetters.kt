package lib.localai.text

/**
 * Qwen's vocabulary writes bytes as characters: ó (the bytes C3 B3) is "Ã³". The model files have
 * it as text, except where a character was there already as the name of a byte: the token for ó is
 * still "Ã³" in them, and their "ó" is the byte F3, which means nothing to the model. It affects
 * the accented letters of Spanish and other languages where they are a token of their own.
 */
internal class TokenizerLetters(private val countTokens: (String) -> Int) {

    private val words = HashMap<String, String>()

    /** [text] with these letters as the model knows them. Those within a larger token are right. */
    fun encode(text: String): String = WORD.replace(text) { match -> words.getOrPut(match.value) { encodeWord(match.value) } }

    private fun encodeWord(word: String): String {
        var result = word
        // From the end, so that the positions before stay
        for (index in word.indices.reversed()) {
            val written = WRITTEN[word[index]] ?: continue
            val changed = result.replaceRange(index, index + 1, written)
            // One token for another; splitting a larger one would take more
            if (countTokens(changed) == countTokens(result)) result = changed
        }
        return result
    }

    fun decode(text: String): String = LETTER.replace(text) { READ.getValue(it.value).toString() }

    private companion object {
        // With the space before, which belongs to a word's first token
        val WORD = Regex(" ?\\S+")

        // The characters of the bytes: themselves if they can be printed, the next free ones otherwise
        val BYTES: List<Char> = run {
            var next = 256
            (0..255).map { if (it in 33..126 || it in 161..172 || it in 174..255) it.toChar() else (next++).toChar() }
        }

        val WRITTEN: Map<Char, String> = BYTES.filter { it.code > 127 }.associateWith { letter ->
            letter.toString().toByteArray().map { BYTES[it.toInt() and 0xFF] }.joinToString("")
        }
        val READ: Map<String, Char> = WRITTEN.entries.associate { (letter, written) -> written to letter }
        val LETTER = Regex(READ.keys.joinToString("|") { Regex.escape(it) })
    }
}
