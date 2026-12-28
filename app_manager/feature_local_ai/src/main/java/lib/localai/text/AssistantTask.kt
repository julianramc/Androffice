package lib.localai.text

/** What the assistant is asked about. */
enum class DocumentKind {
    TEXT, CELLS, SLIDES, PDF;

    companion object {
        /** By its name, which another module may not know. */
        fun of(name: String?): DocumentKind = entries.firstOrNull { it.name == name } ?: TEXT
    }
}

/** How a text is written again. [request]: what the model is told. */
enum class Tone(internal val request: String) {
    FORMAL("in a formal and polite tone, as for a letter to a company"),
    FRIENDLY("in a warm and friendly tone, as to someone you know"),
    SHORT("much shorter, with only what matters"),
    LONG("with more detail and complete sentences, without adding new facts"),
    CLEAR("in simple words and short sentences, so that anyone understands it");

    companion object {
        fun of(name: String): Tone = entries.firstOrNull { it.name == name } ?: FORMAL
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
    QUESTIONS,

    /** In another [Tone]. */
    TONE(rewrites = true),

    /** The usual facts of an invoice or a contract (see [FoundData]), as a table. */
    DATA,

    /** The slides of a presentation about the text (see [SlideOutline]). */
    OUTLINE,

    /** A formula for what is described (see [FormulaAnswer]). */
    FORMULA,

    /** What the active cell's formula does. */
    EXPLAIN_FORMULA;

    /** Whether its result is written with marks (see [Markdown]), and not the document's own text. */
    val hasMarks get() = !rewrites && this != FORMULA && this != DATA

    /** Whether it can be told where in the document its result comes from. */
    val hasSources get() = this == ASK || this == FACTS || this == SUMMARIZE

    /**
     * Whether its result can go into the document, where it takes the place of a selection. [isDone]:
     * it's whole, and not what was there when it was stopped.
     */
    fun canInsert(isSelection: Boolean, isDone: Boolean = true) = when {
        this == FORMULA || this == OUTLINE || rewrites -> isDone
        this == EXPLAIN_FORMULA -> false
        else -> !isSelection
    }

    companion object {
        /** Those to choose from for a kind of document, the most useful ones first. [data]: what the document is. */
        fun of(kind: DocumentKind, data: DataKind = DataKind.OTHER): List<AssistantTask> {
            // An invoice or a contract is mostly opened for its facts
            val facts = if (data == DataKind.OTHER) FACTS else DATA
            val first = if (data == DataKind.OTHER) listOf(SUMMARIZE) else listOf(DATA, SUMMARIZE)
            return when (kind) {
                DocumentKind.TEXT -> first + listOf(CORRECT, TONE, TRANSLATE, facts, EXPLAIN, OUTLINE)
                DocumentKind.PDF -> first + listOf(facts, EXPLAIN, TRANSLATE, OUTLINE, CORRECT)
                DocumentKind.CELLS -> listOf(FORMULA, EXPLAIN_FORMULA, INSIGHTS, EXPLAIN, SUMMARIZE, TRANSLATE, CORRECT)
                DocumentKind.SLIDES -> listOf(SUMMARIZE, QUESTIONS, OUTLINE, CORRECT, TONE, TRANSLATE, EXPLAIN)
            }.distinct()
        }
    }
}
