package lib.localai.text

/** Recognizes the language of a text by its most common small words. */
internal object TextLanguage {

    private val words = mapOf(
        "Spanish" to "el la los las de del que y en un una es por con para no se su al lo como más pero fue",
        "English" to "the of and to in is that it for was with as are on be at by this have from not we were",
        "French" to "le la les de des du et en un une est que pour dans qui il au pas sur avec ce nous à être",
        "Portuguese" to "o a os as de do da dos das que e em um uma é por com para não se no na ao mais foi à",
        "German" to "der die das und in den von zu mit ist des nicht ein eine dem für auf es im sich wir als",
        "Italian" to "il la le gli di del della che e in un una è per con non si da al alla i lo più sono"
    ).mapValues { (_, list) -> list.split(" ").toSet() }

    // Enough to tell, and quick
    private const val MAX_CHARS = 2000

    /** The English name of the language of [text], or null if it's none of these. */
    fun of(text: String): String? {
        val found = text.take(MAX_CHARS).lowercase().split(Regex("[^\\p{L}]+"))
        val counts = words.mapValues { (_, list) -> found.count { it in list } }
        return counts.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key
    }
}
