package lib.editors.gbase.ui.activities

import lib.editors.gbase.reader.AssistantAction
import lib.editors.resources.R as Resources

internal val AssistantAction.label: Int
    get() = when (this) {
        AssistantAction.IMPROVE -> Resources.string.editors_ai_improve
        AssistantAction.TONE -> Resources.string.editors_ai_tone
        AssistantAction.SUMMARIZE -> Resources.string.editors_ai_summarize
        AssistantAction.TO_SLIDES -> Resources.string.editors_ai_to_slides
        AssistantAction.FORMULA -> Resources.string.editors_ai_formula
        AssistantAction.INSIGHTS -> Resources.string.editors_ai_insights
        AssistantAction.NEW_SLIDES -> Resources.string.editors_ai_new_slides
        AssistantAction.QUESTIONS -> Resources.string.editors_ai_questions
    }

internal val AssistantAction.icon: Int
    get() = when (this) {
        AssistantAction.IMPROVE -> Resources.drawable.ic_editor_spellcheck
        AssistantAction.TONE -> Resources.drawable.ic_editor_edit_text
        AssistantAction.SUMMARIZE -> Resources.drawable.ic_editor_list
        AssistantAction.TO_SLIDES -> Resources.drawable.ic_editor_slideshow
        AssistantAction.FORMULA -> Resources.drawable.ic_editor_function
        AssistantAction.INSIGHTS -> Resources.drawable.ic_editor_chart
        AssistantAction.NEW_SLIDES -> Resources.drawable.ic_editor_slide_add
        AssistantAction.QUESTIONS -> Resources.drawable.ic_editor_comment
    }
