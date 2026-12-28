package lib.localai.text

/** What the assistant is asked about. */
enum class DocumentKind {
    TEXT, CELLS, SLIDES, PDF;

    companion object {
        /** By its name, which another module may not know. */
        fun of(name: String?): DocumentKind = entries.firstOrNull { it.name == name } ?: TEXT
    }
}

enum class AssistantTask(private val rewrites: Boolean = false) {
    SUMMARIZE,
    ASK,
    CORRECT(rewrites = true),
    TRANSLATE(rewrites = true),

    /** Dates, amounts, names: what one looks for in a contract or a letter. */
    FACTS,

    /** In simple words. */
    EXPLAIN,

    /** What the figures of a sheet show. */
    INSIGHTS,

    /** What the audience of a presentation may ask. */
    QUESTIONS;

    /** Whether its result is written with marks (see [Markdown]), and not the document's own text. */
    val hasMarks get() = !rewrites

    /**
     * Whether its result can go into the document, where it takes the place of a selection. [isDone]:
     * it's whole, and not what was there when it was stopped.
     */
    fun canInsert(isSelection: Boolean, isDone: Boolean = true) = if (rewrites) isDone else !isSelection

    companion object {
        /** Those to choose from for a kind of document, the most useful ones first. */
        fun of(kind: DocumentKind): List<AssistantTask> = when (kind) {
            DocumentKind.TEXT -> listOf(SUMMARIZE, CORRECT, TRANSLATE, FACTS, EXPLAIN)
            DocumentKind.PDF -> listOf(SUMMARIZE, FACTS, EXPLAIN, TRANSLATE, CORRECT)
            DocumentKind.CELLS -> listOf(INSIGHTS, EXPLAIN, SUMMARIZE, TRANSLATE, CORRECT)
            DocumentKind.SLIDES -> listOf(SUMMARIZE, QUESTIONS, CORRECT, TRANSLATE, EXPLAIN)
        }
    }
}
