package lib.editors.gbase.dictation

/** Which of the languages that the phone understands is meant with another tag. */
internal object DictationLanguages {

    // Spanish as it's spoken in America: the phones have it for a few countries
    private val AMERICAN = listOf("es-419", "es-US", "es-MX")

    /** The one of [available] for [wanted] ("es-CO"): itself, or the same language of a place nearby. */
    fun best(wanted: String, available: List<String>): String? {
        available.firstOrNull { it.equals(wanted, ignoreCase = true) }?.let { return it }
        val language = language(wanted)
        val same = available.filter { language(it) == language }
        val isAmerican = language == "es" && '-' in wanted && !wanted.endsWith("-ES", ignoreCase = true)
        return (if (isAmerican) AMERICAN.firstNotNullOfOrNull { tag -> same.firstOrNull { it.equals(tag, ignoreCase = true) } } else null) ?: same.firstOrNull()
    }

    private fun language(tag: String) = tag.replace('_', '-').substringBefore('-').lowercase()
}
