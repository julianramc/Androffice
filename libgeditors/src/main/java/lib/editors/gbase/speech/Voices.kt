package lib.editors.gbase.speech

import java.util.Locale

/** The voice to read with: only those on the phone, which need no network. */
internal object Voices {

    /** [language] and [country] as ISO 639 and 3166 codes of two letters or, as some engines give them, three. */
    data class Voice(
        val name: String, val language: String, val country: String, val quality: Int = 0,
        val needsNetwork: Boolean = false, val installed: Boolean = true
    )

    // A Spanish voice of Latin America for its countries, not Spain's
    private val LATIN_SPANISH = listOf("US", "MX", "CO", "AR", "PE", "CL")

    /** The voices for [language]: those of [country] first, then the best. */
    fun of(voices: List<Voice>, language: String, country: String): List<Voice> = voices
        .filter { !it.needsNetwork && it.installed && iso3(it.language) == iso3(language) }
        .sortedWith(
            compareBy<Voice> { nearness(it, language, country) }.thenByDescending { it.quality }.thenBy { it.name }
        )

    /** [chosen]: the name of the one picked before for [language]. */
    fun choose(voices: List<Voice>, language: String, country: String, chosen: String?): Voice? {
        val fitting = of(voices, language, country)
        return fitting.firstOrNull { it.name == chosen } ?: fitting.firstOrNull()
    }

    private fun nearness(voice: Voice, language: String, country: String): Int = when {
        country.isEmpty() -> 0
        iso3Country(voice.country) == iso3Country(country) -> 0
        iso3(language) == "spa" && country != "ES" && LATIN_SPANISH.any { iso3Country(it) == iso3Country(voice.country) } -> 1
        else -> 2
    }

    fun iso3(language: String): String =
        if (language.length == 3) language.lowercase() else runCatching { Locale(language).isO3Language }.getOrDefault(language)

    private fun iso3Country(country: String): String =
        if (country.length == 3) country.uppercase() else runCatching { Locale("", country).isO3Country }.getOrDefault(country)
}
