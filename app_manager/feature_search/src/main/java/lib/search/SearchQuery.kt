package lib.search

/** What the user looks for: each of its words, at the start of a word of the document. */
class SearchQuery private constructor(val words: List<String>) {

    /** For SQLite's full-text index (FTS4): all the words, each maybe going on ("contrat" finds "contratos"). */
    val match: String get() = words.joinToString(" ") { "$it*" }

    companion object {
        fun of(text: String): SearchQuery? = Folding.words(text).distinct().takeIf { it.isNotEmpty() }?.let(::SearchQuery)
    }
}
