package lib.localai.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.localai.R
import lib.localai.model.AssistantError
import lib.localai.model.Done
import lib.localai.model.Engine
import lib.localai.model.GpuCheck
import lib.localai.model.InstalledModel
import lib.localai.model.ModelFailure
import lib.localai.model.ModelLink
import lib.localai.model.ModelStore
import lib.localai.model.ProcessDied
import lib.localai.model.Progress
import lib.localai.model.Work
import lib.localai.model.withProcessor
import lib.localai.text.AssistantTask
import lib.localai.text.Citation
import lib.localai.text.Citations
import lib.localai.text.DataKind
import lib.localai.text.DocumentKind
import lib.localai.text.FormulaAnswer
import lib.localai.text.FoundData
import lib.localai.text.FoundFact
import lib.localai.text.Markdown
import lib.localai.text.PagedText
import lib.localai.text.Revision
import lib.localai.text.SlideOutline
import java.util.Locale

/** What takes time before there is any text. */
internal enum class Phase { TRYING_GPU, LOADING, WRITING }

/**
 * What the editor handed over: a [document], or its selection. Of a spreadsheet also its active
 * [cell], and in words what the [cells] around it have, for formulas.
 */
internal data class Handed(
    val document: PagedText,
    val kind: DocumentKind,
    val isSelection: Boolean,
    val isEditable: Boolean,
    val cell: String = "",
    val cells: String = "",
    val hasFormula: Boolean = false,
    val initialTask: String? = null,
    val initialPrompt: String = ""
) {
    val data = if (isSelection || kind == DocumentKind.CELLS || kind == DocumentKind.SLIDES) DataKind.OTHER else DataKind.of(document.text)

    /** Those that there is something for. */
    val tasks: List<AssistantTask> = AssistantTask.of(kind, data).filter { task ->
        when (task) {
            AssistantTask.FORMULA -> cells.isNotEmpty()
            AssistantTask.EXPLAIN_FORMULA -> hasFormula
            // Without a document, about what was asked for
            AssistantTask.OUTLINE -> document.text.isNotBlank() || initialPrompt.isNotBlank()
            else -> document.text.isNotBlank()
        }
    }
}

/** What a result is besides its text, once it's done. */
internal sealed interface Outcome {
    /** Null: the answer has none. */
    data class Formula(val answer: FormulaAnswer?) : Outcome
    data class Facts(val facts: List<FoundFact>) : Outcome
    data class Slides(val outline: SlideOutline?) : Outcome
}

/**
 * [question]: what was asked, if something was. [revision]: what a correction changes, [sources]:
 * where the document tells an answer, and [outcome], once it's done.
 */
internal data class AssistantState(
    val task: AssistantTask? = null,
    val question: String? = null,
    val text: String = "",
    val part: Int = 0,
    val parts: Int = 0,
    val running: Boolean = false,
    val phase: Phase = Phase.LOADING,
    val error: AssistantError? = null,
    val revision: Revision? = null,
    val outcome: Outcome? = null,
    val sources: List<Citation> = emptyList(),
    val done: Done? = null
) {
    /** A rewritten text only takes the place of the one before if it's whole. */
    fun canInsert(isSelection: Boolean) = task?.canInsert(isSelection, isDone = done != null) == true
}

internal class AssistantViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(AssistantState())
    val state = _state.asStateFlow()

    private val store = ModelStore(application)
    private val settings get() = store.settings
    private val link = ModelLink(application)

    private var job: Job? = null

    /** [argument]: the question, what a formula is for, the language to translate into (its code) or the [lib.localai.text.Tone]'s name. */
    fun run(task: AssistantTask, handed: Handed, argument: String = "") {
        val previous = job
        _state.value = AssistantState(task, argument.takeIf { task == AssistantTask.ASK || task == AssistantTask.FORMULA }, running = true)
        job = viewModelScope.launch {
            previous?.cancelAndJoin()
            val isFree = handed.document.text.isBlank() && (task == AssistantTask.ASK || task == AssistantTask.OUTLINE)
            val checked = if (isFree) argument else textFor(task, handed)
            val error = AssistantError.ofText(checked) ?: attempt(task, handed, argument)
            _state.update { it.copy(running = false, error = error) }
        }
    }

    private fun textFor(task: AssistantTask, handed: Handed) =
        if (task == AssistantTask.FORMULA || task == AssistantTask.EXPLAIN_FORMULA) handed.cells else handed.document.text

    private suspend fun attempt(task: AssistantTask, handed: Handed, argument: String): AssistantError? {
        val document = textFor(task, handed)
        val model = store.active() ?: return AssistantError.MODEL_MISSING
        return try {
            val done = withProcessor(engine(model), onGpuDied = { failed(model) }) { engine -> work(model, engine, task, document, argument) }
            val result = _state.value.text
            val revision = if (task == AssistantTask.CORRECT) withContext(Dispatchers.Default) { Revision.of(document, result) } else null
            val (outcome, sources) = withContext(Dispatchers.Default) { outcome(task, handed, result) to sources(task, handed, result) }
            _state.update { it.copy(revision = revision, outcome = outcome, sources = sources, done = done) }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: ModelFailure) {
            e.error
        } catch (_: ProcessDied) {
            link.causeOfDeath()
        } catch (e: Exception) {
            Log.e(TAG, "$task", e)
            AssistantError.OTHER
        }
    }

    private suspend fun work(model: InstalledModel, engine: Engine, task: AssistantTask, document: String, argument: String): Done {
        val asked = when (task) {
            AssistantTask.TRANSLATE -> english(Locale.forLanguageTag(argument))
            AssistantTask.DATA -> names(DataKind.of(document)).joinToString("\n")
            else -> argument
        }
        val work = Work(model, engine, task, asked, english(Locale.getDefault()))
        return link.run(work, document) { progress ->
            val (text, part, parts) = progress ?: Progress()
            _state.update { it.copy(phase = if (progress == null) Phase.LOADING else Phase.WRITING, text = text, part = part, parts = parts) }
        }
    }

    private fun names(kind: DataKind): List<String> = getApplication<Application>().resources.getStringArray(
        if (kind == DataKind.CONTRACT) R.array.ai_data_contract else R.array.ai_data_invoice
    ).toList()

    private fun outcome(task: AssistantTask, handed: Handed, result: String): Outcome? = when (task) {
        AssistantTask.FORMULA -> Outcome.Formula(FormulaAnswer.of(result, handed.cell))
        AssistantTask.OUTLINE -> Outcome.Slides(SlideOutline.of(result))
        AssistantTask.DATA -> names(handed.data).let { names -> Outcome.Facts(FoundData.located(FoundData.values(result, names), names, handed.document)) }
        else -> null
    }

    private fun sources(task: AssistantTask, handed: Handed, result: String) =
        if (task.hasSources && !handed.isSelection) Citations.of(Markdown.withoutMarks(result), handed.document) else emptyList()

    // What the model runs on. The first time it's found out if the GPU is worth it
    private suspend fun engine(model: InstalledModel): Engine {
        val (isOn, known) = withContext(Dispatchers.IO) { settings.gpu to settings.check(model.id) }
        if (!isOn) return Engine.CPU
        val check = known ?: run {
            _state.update { it.copy(phase = Phase.TRYING_GPU) }
            link.close()
            store.checkGpu(model)
        }
        return if (check.isWorthIt) Engine.GPU else Engine.CPU
    }

    private suspend fun failed(model: InstalledModel) {
        Log.w(TAG, "The GPU ended the process, so ${model.id} works on the processor")
        withContext(Dispatchers.IO) { settings.save(model.id, GpuCheck.Failed) }
    }

    private fun english(locale: Locale) = locale.getDisplayLanguage(Locale.ENGLISH)

    /** What is there so far stays. */
    fun stop() {
        job?.cancel()
        _state.update { it.copy(running = false) }
    }

    /** Frees the memory of the model, for another one to be tried. */
    fun release() {
        stop()
        link.close()
    }

    override fun onCleared() = link.close()

    private companion object {
        const val TAG = "Assistant"
    }
}
