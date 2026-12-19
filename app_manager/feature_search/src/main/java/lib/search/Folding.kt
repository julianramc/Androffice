package lib.search

import java.text.Normalizer

/** Text compared without case or accents: "Número" is "numero". */
object Folding {

    /** The same length as [text], so places in one are places in the other. */
    fun fold(text: String): String {
        val result = CharArray(text.length)
        for (index in text.indices) result[index] = fold(text[index])
        return String(result)
    }

    private fun fold(char: Char): Char {
        val lower = Character.toLowerCase(char)
        if (lower.code < 0x80) return lower
        val decomposed = Normalizer.normalize(lower.toString(), Normalizer.Form.NFD)
        return if (decomposed.isNotEmpty() && decomposed[0].isLetterOrDigit()) decomposed[0] else lower
    }

    /** Composed letters: "o" and a separate accent become "ó". */
    fun compose(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC)

    /** The words of [text] for the index: folded, with everything else as spaces. */
    fun forIndex(text: String): String {
        val folded = fold(compose(text)).toCharArray()
        for (index in folded.indices) if (!folded[index].isLetterOrDigit()) folded[index] = ' '
        return String(folded)
    }

    /** The folded words of [text]. */
    fun words(text: String): List<String> = forIndex(text).split(' ').filter { it.isNotEmpty() }
}
