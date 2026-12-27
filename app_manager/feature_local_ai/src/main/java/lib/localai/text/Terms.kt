package lib.localai.text

import java.text.Normalizer

/** The words of a text as they are searched: without accents, case or endings, in Spanish and English. */
internal object Terms {

    // Those every text has, and those of a question
    private val COMMON = (
        "el la los las lo un una unos unas de del al a ante bajo con contra desde en entre hacia hasta para por segun sin sobre tras " +
            "y e o u ni que si no mas pero como cual cuales quien quienes cuando cuanto cuanta cuantos cuantas donde porque " +
            "se su sus mi mis tu tus me te le les nos este esta estos estas ese esa esos esas esto eso aquel aquella ello ella el ellos ellas " +
            "es son era eran fue fueron ser sera sido esta estan estaba hay ha han he haber habia tiene tienen tener puede pueden " +
            "muy ya tambien asi cada todo toda todos todas otro otra otros otras hace hacer dice " +
            "the an and or of to in on at by for with from as is are was were be been being it its this that these those there here " +
            "he she they them his her their we our you your i my me not do does did has have had can could will would shall should may might " +
            "what which who whom whose when where why how many much long if than then so any all each some such about into " +
            "document documento texto text"
        ).split(" ").toSet()

    // The longest come first. What is left has a few letters at least
    private val ENDINGS = (
        "amientos imientos amiento imiento aciones iciones uciones acion icion ucion adores adoras adora ador idades idad mente " +
            "istas ista ables ibles able ible ancias ancia encias encia ados adas idos idas ado ada ido ida ando iendo aron ieron " +
            "aban aba arian aria aran ara eran era iran ira amos emos imos ar er ir an en as es os " +
            "izations ization ations ation ements ement ments ment ness ings ing edly ed ors or ers ies y ly a o e s"
        ).split(" ").sortedByDescending { it.length }

    private const val MIN_ROOT = 3
    // Families of longer words differ after it ("garantía", "garantizar")
    private const val MAX_ROOT = 7
    private val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")
    private val MARKS = Regex("\\p{M}+")

    /** The words of [text] that say something, in order. */
    fun words(text: String): List<String> =
        plain(text).split(SEPARATORS).filter { it.isNotEmpty() && it !in COMMON && (it.length > 1 || it[0].isDigit()) }

    /** What the forms of a word have in common. */
    fun root(word: String): String {
        val plain = plain(word)
        if (plain.any { it.isDigit() }) return plain
        val singular = if (plain.endsWith("ces") && plain.length > MIN_ROOT) plain.dropLast(3) + "z" else plain
        val ending = ENDINGS.firstOrNull { singular.endsWith(it) && singular.length - it.length >= MIN_ROOT }.orEmpty()
        var root = singular.dropLast(ending.length)
        // "delivered" and "deliver"
        if (root.endsWith("er") && root.length - 2 >= MIN_ROOT) root = root.dropLast(2)
        // "running"; "cuesta" and "costar", "cierra" and "cerrar"
        if (root.length > MIN_ROOT && root[root.length - 1] == root[root.length - 2]) root = root.dropLast(1)
        root = root.replace("ue", "o").replace("ie", "e")
        return root.take(MAX_ROOT)
    }

    private fun plain(text: String) = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(MARKS, "")
}
