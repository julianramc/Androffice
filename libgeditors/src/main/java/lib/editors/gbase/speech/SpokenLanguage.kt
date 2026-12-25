package lib.editors.gbase.speech

/**
 * The language a text is in, for its voice: documents often say another one (the one of the
 * program that made them). By its letters, or by the short words that each language has.
 */
internal object SpokenLanguage {

    private val SCRIPTS = listOf(
        "ja" to listOf(Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA),
        "zh" to listOf(Character.UnicodeScript.HAN),
        "ko" to listOf(Character.UnicodeScript.HANGUL),
        "ru" to listOf(Character.UnicodeScript.CYRILLIC),
        "el" to listOf(Character.UnicodeScript.GREEK),
        "ar" to listOf(Character.UnicodeScript.ARABIC),
        "he" to listOf(Character.UnicodeScript.HEBREW),
        "hi" to listOf(Character.UnicodeScript.DEVANAGARI),
        "th" to listOf(Character.UnicodeScript.THAI)
    )

    private val WORDS = mapOf(
        "es" to "el la los las de del que y en un una por con para se es no su al lo como más pero sus le ya este esta entre cuando muy sin sobre también hasta donde quien desde todo nos son fue ser está",
        "en" to "the of and to in is that for it as was with be by on not he his but at are this have from or had an they which one you were her all she there would their we him been has when who will more no if out so what",
        "pt" to "o a os as de do da dos das que e em um uma não para com se por mais no na nos nas ao à foi mas é são seu sua ele ela pelo pela isso está você também já muito quando até",
        "fr" to "le la les de des du et en un une que est pour dans qui par sur pas plus ne se au avec ce il elle sont nous vous cette aux mais ou son sa ses été être avait leur",
        "de" to "der die das und in den von zu mit sich des auf für ist im dem nicht ein eine als auch es an werden aus er hat dass sie nach wird bei einer um am sind noch wie einem über uns",
        "it" to "il lo la i gli le di che e un una per non con del della dei delle nel nella sono più come ma si da al alla anche è ha questo questa essere sul dal se ci suo sua"
    ).mapValues { it.value.split(' ').toSet() }

    // Only in one of them
    private val LETTERS = mapOf("es" to "ñ¿¡", "pt" to "ãõ", "de" to "ßäöü", "fr" to "œêèçùâ")

    /** Its ISO code; null when there is too little to tell. [sure]: enough to change the voice in the middle. */
    fun of(text: String, sure: Boolean = false): String? {
        val sample = text.take(SAMPLE)
        val letters = sample.filter { it.isLetter() }
        if (letters.isEmpty()) return null
        val scripts = letters.groupingBy { Character.UnicodeScript.of(it.code) }.eachCount()
        // Japanese has Chinese signs too: any sign of its own is enough
        for ((language, own) in SCRIPTS) {
            val count = own.sumOf { scripts[it] ?: 0 }
            if (count > 0 && (language == "ja" || 2 * count > letters.length)) return language
        }
        val words = sample.lowercase().split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }
        val scores = WORDS.map { (language, short) ->
            language to words.count { it in short } + 2 * sample.count { it.lowercaseChar() in LETTERS[language].orEmpty() }
        }.sortedByDescending { it.second }
        val (best, second) = scores
        val isClear = if (sure) best.second >= SURE && best.second >= second.second + 2 else best.second >= ENOUGH && best.second > second.second
        return best.first.takeIf { isClear }
    }

    private const val SAMPLE = 2000
    private const val ENOUGH = 3
    private const val SURE = 5
}
