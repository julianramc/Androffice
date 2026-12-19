package lib.localai.text

enum class AssistantTask(private val rewrites: Boolean) {
    SUMMARIZE(false), ASK(false), CORRECT(true), TRANSLATE(true);

    /** Whether its result can go into the document, where it takes the place of a selection. */
    fun canInsert(isSelection: Boolean) = rewrites || !isSelection
}
