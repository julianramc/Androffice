package lib.localai.text

enum class AssistantTask(private val rewrites: Boolean) {
    SUMMARIZE(false), ASK(false), CORRECT(true), TRANSLATE(true);

    /**
     * Whether its result can go into the document, where it takes the place of a selection. [isDone]:
     * it's whole, and not what was there when it was stopped.
     */
    fun canInsert(isSelection: Boolean, isDone: Boolean = true) = if (rewrites) isDone else !isSelection
}
