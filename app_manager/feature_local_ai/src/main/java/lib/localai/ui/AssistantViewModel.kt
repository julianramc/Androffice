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
import lib.localai.text.Revision
import java.util.Locale

/** What takes time before there is any text. */
internal enum class Phase { TRYING_GPU, LOADING, WRITING }

/** [question]: what was asked, if something was. [revision]: what a correction changes, once it's done. */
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

    /** [argument]: the question, or the language to translate into (its code). */
    fun run(task: AssistantTask, document: String, argument: String = "") {
        val previous = job
        _state.value = AssistantState(task, argument.takeIf { task == AssistantTask.ASK }, running = true)
        job = viewModelScope.launch {
            previous?.cancelAndJoin()
            val error = AssistantError.ofText(document) ?: attempt(task, document, argument)
            _state.update { it.copy(running = false, error = error) }
        }
    }

    private suspend fun attempt(task: AssistantTask, document: String, argument: String): AssistantError? {
        val model = store.active() ?: return AssistantError.MODEL_MISSING
        return try {
            val done = withProcessor(engine(model), onGpuDied = { failed(model) }) { engine -> work(model, engine, task, document, argument) }
            val result = _state.value.text
            val revision = if (task == AssistantTask.CORRECT) withContext(Dispatchers.Default) { Revision.of(document, result) } else null
            _state.update { it.copy(revision = revision, done = done) }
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
        val asked = if (task == AssistantTask.TRANSLATE) english(Locale.forLanguageTag(argument)) else argument
        val work = Work(model, engine, task, asked, english(Locale.getDefault()))
        return link.run(work, document) { progress ->
            val (text, part, parts) = progress ?: Progress()
            _state.update { it.copy(phase = if (progress == null) Phase.LOADING else Phase.WRITING, text = text, part = part, parts = parts) }
        }
    }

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
