package lib.localai.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.localai.R
import lib.localai.model.LocalModel
import lib.localai.model.ModelStore
import lib.localai.text.Assistant
import lib.localai.text.AssistantTask
import java.util.Locale
import java.util.concurrent.Executors

internal data class AssistantState(
    val task: AssistantTask? = null,
    val text: String = "",
    val part: Int = 0,
    val parts: Int = 0,
    val running: Boolean = false,
    val error: Int? = null
)

internal class AssistantViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(AssistantState())
    val state = _state.asStateFlow()

    val store = ModelStore(application)

    private val thread = Executors.newSingleThreadExecutor()
    private val dispatcher = thread.asCoroutineDispatcher()
    private var model: LocalModel? = null
    private var job: Job? = null

    /** [argument]: the question, or the language to translate into (its code). */
    fun run(task: AssistantTask, document: String, argument: String = "") {
        val previous = job
        _state.value = AssistantState(task, running = true)
        job = viewModelScope.launch {
            previous?.cancelAndJoin()
            val error = try {
                withContext(dispatcher) { work(task, document, argument) }
                null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                R.string.ai_error
            }
            _state.update { it.copy(running = false, error = error) }
        }
    }

    private suspend fun work(task: AssistantTask, document: String, argument: String) {
        val model = model ?: checkNotNull(store.ready()).let { LocalModel(getApplication(), store.file(it), it.maxTokens) }.also { model = it }
        val assistant = Assistant(model, english(Locale.getDefault()))
        val onProgress = { text: String, part: Int, parts: Int ->
            _state.update { it.copy(text = text, part = part, parts = parts) }
        }
        val result = when (task) {
            AssistantTask.SUMMARIZE -> assistant.summarize(document, onProgress)
            AssistantTask.ASK -> assistant.answer(document, argument, onProgress)
            AssistantTask.CORRECT -> assistant.correct(document, onProgress)
            AssistantTask.TRANSLATE -> assistant.translate(document, english(Locale.forLanguageTag(argument)), onProgress)
        }
        _state.update { it.copy(text = result) }
    }

    private fun english(locale: Locale) = locale.getDisplayLanguage(Locale.ENGLISH)

    /** What is there so far stays. */
    fun stop() {
        job?.cancel()
        _state.update { it.copy(running = false) }
    }

    override fun onCleared() {
        // After what is running: the thread does one thing after the other
        thread.execute { runCatching { model?.close() } }
        thread.shutdown()
    }
}
