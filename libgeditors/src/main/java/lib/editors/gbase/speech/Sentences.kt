package lib.editors.gbase.speech

/** Cuts a text into the sentences that are read, one at a time. */
internal object Sentences {

    /** Longer ones are cut where one breathes: voices take some 4000 characters, and what is read is marked. */
    const val LONGEST = 400

    private const val ENDS = ".!?…"
    // Written without a space after them
    private const val WIDE_ENDS = "。！？"
    private const val CLOSING = "\"'”’»)]}」』"

    // Before a name
    private val TITLES = setOf(
        "sr", "sra", "srta", "sres", "dr", "dra", "drs", "ing", "lic", "arq", "prof", "gral", "cnel", "mons", "sto", "sta",
        "mr", "mrs", "ms", "st", "jr", "vs", "p.ej", "p.e", "e.g", "i.e", "ee"
    )
    // Before a number
    private val NUMBERED = setOf(
        "no", "núm", "num", "nro", "art", "arts", "pág", "págs", "pag", "pp", "p", "cap", "fig", "figs", "sec", "vol", "ec", "tab",
        "cra", "cll", "cl", "av", "tel", "ext", "ref", "ch", "eq", "col", "cód", "cod"
    )

    /** The sentences' places in [text], without the space around them; those without letters or digits aren't there. */
    fun of(text: String): List<IntRange> {
        val sentences = mutableListOf<IntRange>()
        var start = 0
        var i = 0
        while (i < text.length) {
            val end = when {
                text[i] == '\n' || text[i] == '\r' -> i
                text[i] in WIDE_ENDS || text[i] in ENDS -> closing(text, i).takeIf { text[i] in WIDE_ENDS || endsAt(text, start, i, it) }
                else -> null
            }
            if (end == null) {
                i++
            } else {
                add(text, start, end, sentences)
                start = end
                i = maxOf(end, i + 1)
            }
        }
        add(text, start, text.length, sentences)
        return sentences
    }

    // After the marks and what they close: "…?»)"
    private fun closing(text: String, mark: Int): Int {
        var end = mark + 1
        while (end < text.length && (text[end] in ENDS || text[end] in WIDE_ENDS || text[end] in CLOSING)) end++
        return end
    }

    private fun endsAt(text: String, start: Int, mark: Int, end: Int): Boolean {
        if (end == text.length) return true
        if (!text[end].isWhitespace()) return false
        val next = text.drop(end).firstOrNull { it.isLetterOrDigit() } ?: return true
        if (next.isLowerCase()) return false
        if (text[mark] != '.' || end > mark + 1) return true
        val word = text.substring(start, mark).takeLastWhile { !it.isWhitespace() && it !in CLOSING && it != '(' && it != '«' && it != '“' }
        val lower = word.lowercase()
        return when {
            // J. R. Tolkien
            word.length == 1 && word[0].isUpperCase() -> false
            // The number of a paragraph: 1. Uno
            word.isNotEmpty() && word.all { it.isDigit() } && text.substring(start, mark).isBlankBut(word) -> false
            lower in TITLES -> false
            lower in NUMBERED && next.isDigit() -> false
            else -> true
        }
    }

    private fun String.isBlankBut(word: String) = trim() == word

    private fun add(text: String, from: Int, to: Int, sentences: MutableList<IntRange>) {
        var start = from
        var end = to
        while (start < end && text[start].isWhitespace()) start++
        while (end > start && text[end - 1].isWhitespace()) end--
        while (end - start > LONGEST) {
            val piece = text.substring(start, start + LONGEST)
            // Not a short piece because of an early comma
            val cut = listOf(";:", ",", " \t\u00A0").firstNotNullOfOrNull { marks ->
                piece.indexOfLast { it in marks }.takeIf { it > LONGEST / 3 }
            }?.plus(1) ?: LONGEST
            add(text, start, start + cut, sentences)
            start += cut
            while (start < end && text[start].isWhitespace()) start++
        }
        if ((start until end).any { text[it].isLetterOrDigit() }) sentences += start until end
    }
}
