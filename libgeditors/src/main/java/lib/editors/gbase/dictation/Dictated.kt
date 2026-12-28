package lib.editors.gbase.dictation

/**
 * What was said in [language] ("es-CO"), as it's written: signs and new lines said by their name, a
 * capital letter where a sentence begins, and a space before it if it needs one. In a cell
 * ([isCell]) a new line is the cell below.
 */
internal class Dictated(language: String, private val isCell: Boolean = false) {

    sealed interface Said {
        data class Text(val text: String) : Said

        /** The last that was dictated goes. */
        data object Undo : Said
        data object Stop : Said
    }

    private val words = when (language.substringBefore('-').lowercase()) {
        "es" -> spanish
        "en" -> english
        else -> none
    }

    /** [before]: what the paragraph has before the cursor. */
    fun of(said: String, before: String): Said {
        val spoken = said.trim().split(SPACES).filter { it.isNotEmpty() }
        val plain = spoken.joinToString(" ") { plain(it) }
        if (plain in words.undo) return Said.Undo
        if (plain in words.stop) return Said.Stop
        val written = StringBuilder()
        var index = 0
        while (index < spoken.size) {
            val sign = words.signs.firstOrNull { it.isAt(spoken, index) }
            if (sign == null) {
                add(written, before, spoken[index])
                index++
            } else {
                add(written, before, sign.sign)
                index += sign.size
            }
        }
        return Said.Text(written.toString())
    }

    private fun add(written: StringBuilder, before: String, piece: String) {
        val last = written.lastOrNull() ?: before.lastOrNull()
        val joins = last == null || last.isWhitespace() || last in OPENING || piece[0] in CLOSING || piece[0] == '\n' ||
            // Quotes are the same at both ends
            piece == CLOSING_QUOTE || last == '"' && quotes(before, written) % 2 == 1
        if (!joins) written.append(' ')
        val start = if (written.isEmpty()) before else before + written
        val begins = start.trimEnd(' ', '"', '¿', '¡', '(', '«').let { it.isEmpty() || it.last() in ENDING }
        val text = if (piece == CLOSING_QUOTE || piece == OPENING_QUOTE) "\"" else piece
        written.append(if (begins) text.replaceFirstChar { it.titlecase() } else text)
    }

    private fun quotes(before: String, written: CharSequence) = before.count { it == '"' } + written.count { it == '"' }

    // A sign as it's said, but not after or before some words
    private class Sign(name: String, val sign: String, notAfter: String = "", notBefore: String = "") {
        private val name = name.split(' ').map(::plain)
        private val notAfter = notAfter.split(' ').toSet()
        private val notBefore = notBefore.split(' ').toSet()
        val size get() = name.size

        fun isAt(spoken: List<String>, index: Int): Boolean {
            if (index + size > spoken.size || name.indices.any { plain(spoken[index + it]) != name[it] }) return false
            val previous = spoken.getOrNull(index - 1)?.let(::plain)
            val next = spoken.getOrNull(index + size)?.let(::plain)
            return (previous == null || previous !in notAfter) && (next == null || next !in notBefore)
        }
    }

    private class Words(signs: List<Sign>, val undo: Set<String>, val stop: Set<String>) {
        // "punto y coma" goes before "punto"
        val signs = signs.sortedByDescending { it.size }
    }

    private val none get() = Words(emptyList(), emptySet(), emptySet())

    private val spanish
        get() = Words(
            listOf(
                Sign("punto y aparte", ".\n"), Sign("punto aparte", ".\n"), Sign("punto y seguido", "."), Sign("punto seguido", "."), Sign("punto final", "."),
                Sign("punto y coma", ";"), Sign("puntos suspensivos", "…"),
                Sign("dos puntos", ":", "los las estos esos sus mis tus otros de en a", "de del por mas menos altos bajos en"),
                Sign("punto", ".", ES_ARTICLES, "de del por com"),
                Sign("coma", ",", "en que no la una un se me"),
                Sign("nueva línea", "\n", ES_ARTICLES), Sign("nuevo renglón", "\n", ES_ARTICLES), Sign("nuevo párrafo", "\n", ES_ARTICLES),
                Sign("abrir interrogación", "¿"), Sign("abre interrogación", "¿"), Sign("cerrar interrogación", "?"), Sign("cierra interrogación", "?"),
                Sign("signo de interrogación", "?", ES_ARTICLES), Sign("signo de exclamación", "!", ES_ARTICLES),
                Sign("abrir exclamación", "¡"), Sign("abre exclamación", "¡"), Sign("cerrar exclamación", "!"), Sign("cierra exclamación", "!"),
                Sign("abrir comillas", OPENING_QUOTE), Sign("abre comillas", OPENING_QUOTE), Sign("cerrar comillas", CLOSING_QUOTE), Sign("cierra comillas", CLOSING_QUOTE),
                Sign("abrir paréntesis", "("), Sign("abre paréntesis", "("), Sign("cerrar paréntesis", ")"), Sign("cierra paréntesis", ")")
            ) + if (isCell) listOf(Sign("siguiente", "\n", ES_ARTICLES), Sign("siguiente celda", "\n", ES_ARTICLES)) else emptyList(),
            undo = setOf("borra eso", "borrar eso", "deshacer", "deshaz eso", "borra lo ultimo"),
            stop = setOf("terminar dictado", "termina el dictado", "detener dictado", "deten el dictado", "parar dictado", "fin del dictado")
        )

    private val english
        get() = Words(
            listOf(
                Sign("period", ".", EN_ARTICLES, "of"), Sign("full stop", ".", EN_ARTICLES), Sign("comma", ",", EN_ARTICLES), Sign("semicolon", ";", EN_ARTICLES),
                Sign("colon", ":", EN_ARTICLES), Sign("question mark", "?", EN_ARTICLES), Sign("exclamation mark", "!", EN_ARTICLES),
                Sign("exclamation point", "!", EN_ARTICLES), Sign("ellipsis", "…", EN_ARTICLES), Sign("dot dot dot", "…"),
                Sign("new line", "\n", EN_ARTICLES), Sign("new paragraph", "\n", EN_ARTICLES),
                Sign("open quote", OPENING_QUOTE), Sign("open quotes", OPENING_QUOTE), Sign("close quote", CLOSING_QUOTE), Sign("close quotes", CLOSING_QUOTE),
                Sign("open parenthesis", "("), Sign("close parenthesis", ")")
            ) + if (isCell) listOf(Sign("next cell", "\n", EN_ARTICLES)) else emptyList(),
            undo = setOf("undo that", "undo", "delete that", "scratch that"),
            stop = setOf("stop dictation", "end dictation", "stop dictating")
        )

    private companion object {
        val SPACES = Regex("\\s+")
        val ACCENTS = Regex("\\p{M}+")
        const val OPENING = "(¿¡«"
        const val CLOSING = ".,;:?!…)»"
        const val ENDING = ".?!\n"
        const val OPENING_QUOTE = "\"<"
        const val CLOSING_QUOTE = "\">"
        const val ES_ARTICLES = "el la los las un una este esta ese esa aquel aquella estos esos del al cada su mi tu primer segundo tercer ultimo algun ningun otro otra que de a en"
        const val EN_ARTICLES = "a an the this that these those each every his her my your our their one another of in"

        fun plain(word: String) = java.text.Normalizer.normalize(word, java.text.Normalizer.Form.NFD).replace(ACCENTS, "").lowercase().trimEnd('.', ',')
    }
}
