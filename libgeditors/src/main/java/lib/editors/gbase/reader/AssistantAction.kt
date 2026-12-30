package lib.editors.gbase.reader

import lib.editors.gbase.ribbon.RibbonKind

/**
 * What the AI on the device does at one touch. [task]: its name in the assistant
 * (lib.localai.text.AssistantTask); [writes]: its result is for this document, which must be
 * edited then; [isOfWhole]: about all of the document, also with something selected.
 */
internal enum class AssistantAction(val task: String, val writes: Boolean = false, val isOfWhole: Boolean = false) {
    IMPROVE("CORRECT", writes = true),
    TONE("TONE", writes = true),
    SUMMARIZE("SUMMARIZE"),
    /** Another file, a presentation about this one. */
    TO_SLIDES("OUTLINE", isOfWhole = true),
    FORMULA("FORMULA", writes = true),
    INSIGHTS("INSIGHTS"),
    /** Into this presentation, about something that is asked first. */
    NEW_SLIDES("OUTLINE", writes = true, isOfWhole = true),
    QUESTIONS("QUESTIONS", isOfWhole = true);

    companion object {

        fun of(kind: RibbonKind, editing: Boolean): List<AssistantAction> = when (kind) {
            RibbonKind.DOCUMENT -> listOf(IMPROVE, TONE, SUMMARIZE, TO_SLIDES)
            RibbonKind.SHEET -> listOf(FORMULA, INSIGHTS)
            RibbonKind.SLIDES -> listOf(NEW_SLIDES, QUESTIONS, SUMMARIZE)
        }.filter { editing || !it.writes }

        /** For selected text. */
        fun ofSelection(editing: Boolean): List<AssistantAction> = listOf(IMPROVE, TONE, SUMMARIZE).filter { editing || !it.writes }
    }
}
