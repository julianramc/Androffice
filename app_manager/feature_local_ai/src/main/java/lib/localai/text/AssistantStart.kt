package lib.localai.text

/**
 * How the assistant begins when it was opened for something: what it does at once ([run], with its
 * [argument]), the task whose choices open first ([choose]), and what its field has ([question]),
 * which is what a formula should calculate if it [writesFormula].
 */
internal data class AssistantStart(
    val run: AssistantTask? = null, val argument: String = "", val choose: AssistantTask? = null,
    val question: String = "", val writesFormula: Boolean = false
) {
    companion object {
        /** [name]: the task's, if one was asked for; [tasks]: those there is something for; [isFree]: without a document. */
        fun of(name: String?, prompt: String, tasks: List<AssistantTask>, isFree: Boolean): AssistantStart {
            val task = AssistantTask.entries.firstOrNull { it.name == name }?.takeIf { it in tasks }
            val needsMore = prompt.isBlank()
            return when {
                task == AssistantTask.FORMULA && needsMore -> AssistantStart(writesFormula = true)
                task == AssistantTask.FORMULA -> AssistantStart(task, prompt, question = prompt, writesFormula = true)
                (task == AssistantTask.TONE || task == AssistantTask.TRANSLATE) && needsMore -> AssistantStart(choose = task)
                task != null -> AssistantStart(task, prompt)
                isFree && !needsMore -> AssistantStart(AssistantTask.ASK, prompt, question = prompt)
                else -> AssistantStart(question = prompt)
            }
        }
    }
}
