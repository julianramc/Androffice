package lib.localai.text

import kotlin.math.ln

/**
 * How well texts match a question (Okapi BM25): rare words count more than common ones, repeating
 * one counts less each time, and a long text has to say it more often than a short one.
 */
internal object Bm25 {

    private const val K = 1.2
    private const val B = 0.75

    /** A score for each of [texts]: 0 for those with no word of the [question]. */
    fun scores(question: String, texts: List<String>): List<Double> {
        val asked = terms(question).toSet()
        val found = texts.map { terms(it) }
        val average = found.sumOf { it.size }.toDouble().div(texts.size).coerceAtLeast(1.0)
        val counts = found.map { own -> own.filter { it in asked }.groupingBy { it }.eachCount() }
        val rarity = asked.associateWith { term ->
            val having = counts.count { term in it }
            ln(1 + (texts.size - having + 0.5) / (having + 0.5))
        }
        return found.indices.map { index ->
            val length = K * (1 - B + B * found[index].size / average)
            counts[index].entries.sumOf { (term, count) -> rarity.getValue(term) * count * (K + 1) / (count + length) }
        }
    }

    // Each word as it is and its root: the same form counts twice, another one of its family once
    private fun terms(text: String): List<String> = Terms.words(text).flatMap { listOf(it, "~" + Terms.root(it)) }
}
