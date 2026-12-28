package lib.localai.text

/** Where in the document something is told: its [page], from 1, and the words there. */
data class Citation(val page: Int, val quote: String)

/**
 * The places of a document that an answer comes from. The model isn't asked for them, as small
 * ones make them up: they are the sentences that share the most words with it.
 */
internal object Citations {

    private const val MOST = 4
    // Of an answer's sentence, the words that a place has to have
    private const val SHARED = 0.5
    private const val MIN_WORDS = 2
    private const val MAX_QUOTE = 160
    private val SENTENCE_END = Regex("(?<=[.!?…])\\s+|\n+")

    fun of(answer: String, document: PagedText): List<Citation> {
        if (document.pages < 2) return emptyList()
        val places = sentences(document.text).map { (start, text) -> Triple(start, text, roots(text)) }
        val found = mutableListOf<Citation>()
        for ((_, sentence) in sentences(answer)) {
            val asked = roots(sentence)
            if (asked.size < MIN_WORDS) continue
            // Rare words tell more than those the whole document has
            val weights = asked.associateWith { root -> 1.0 / (1 + places.count { root in it.third }) }
            val best = places.maxByOrNull { place -> weights.entries.sumOf { (root, weight) -> if (root in place.third) weight else 0.0 } } ?: continue
            val shared = asked.count { it in best.third }
            if (shared < MIN_WORDS || shared < asked.size * SHARED) continue
            val quote = best.second.let { if (it.length > MAX_QUOTE) it.take(MAX_QUOTE).substringBeforeLast(' ') + "…" else it }
            found += Citation(document.pageAt(best.first), quote)
        }
        return found.distinct().take(MOST).sortedBy { it.page }
    }

    private fun roots(text: String) = Terms.words(text).map(Terms::root).toSet()

    private fun sentences(text: String): List<Pair<Int, String>> {
        val sentences = mutableListOf<Pair<Int, String>>()
        var start = 0
        fun add(end: Int) {
            val sentence = text.substring(start, end)
            if (sentence.isNotBlank()) sentences += start + sentence.indexOfFirst { !it.isWhitespace() } to sentence.trim()
        }
        for (match in SENTENCE_END.findAll(text)) {
            add(match.range.first)
            start = match.range.last + 1
        }
        add(text.length)
        return sentences
    }
}
