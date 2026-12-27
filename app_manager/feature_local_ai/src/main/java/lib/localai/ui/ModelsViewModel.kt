package lib.localai.ui

import android.app.Application
import android.net.Uri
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
import lib.localai.model.GpuCheck
import lib.localai.model.ImportResult
import lib.localai.model.InstalledModel
import lib.localai.model.ModelStore

/**
 * [installed]: null until they are read. [check]: how [active] did on the GPU, [isTrying]: that's
 * being found out. [importing]: a file is being copied, [progress] of it (null if nobody knows).
 */
internal data class ModelsState(
    val installed: List<InstalledModel>? = null,
    val active: InstalledModel? = null,
    val gpu: Boolean = false,
    val check: GpuCheck? = null,
    val isTrying: Boolean = false,
    val importing: Boolean = false,
    val progress: Float? = null,
    val importError: Int? = null
)

/** The models on the device, which of them is used, and on what. */
internal class ModelsViewModel(application: Application) : AndroidViewModel(application) {

    val store = ModelStore(application)

    private val _state = MutableStateFlow(ModelsState())
    val state = _state.asStateFlow()

    private var trial: Job? = null
    private var copy: Job? = null

    init {
        refresh()
    }

    /** Reads again what is there, after something changed. */
    fun refresh() {
        viewModelScope.launch { read() }
    }

    private suspend fun read() {
        val installed = store.installed()
        val settings = withContext(Dispatchers.IO) {
            val active = InstalledModel.active(installed, store.settings.chosen)
            Triple(active, store.settings.gpu, active?.let { store.settings.check(it.id) })
        }
        _state.update { it.copy(installed = installed, active = settings.first, gpu = settings.second, check = settings.third) }
        tryGpu()
    }

    fun choose(model: InstalledModel) = change { store.settings.chosen = model.id }

    fun useGpu(isOn: Boolean) = change { store.settings.gpu = isOn }

    fun delete(model: InstalledModel) = change { store.delete(model) }

    private fun change(edit: suspend () -> Unit) {
        viewModelScope.launch {
            trial?.cancelAndJoin()
            withContext(Dispatchers.IO) { edit() }
            read()
        }
    }

    /** Before the GPU is used with a model, it's tried; or [again], if it failed. */
    fun tryGpu(again: Boolean = false) {
        val current = _state.value
        val model = current.active ?: return
        if (!current.gpu || current.check != null && !again || trial?.isActive == true) return
        trial = viewModelScope.launch {
            _state.update { it.copy(isTrying = true, check = null) }
            try {
                val check = store.checkGpu(model, again)
                _state.update { it.copy(check = check) }
            } finally {
                _state.update { it.copy(isTrying = false) }
            }
        }
    }

    fun import(uri: Uri) {
        copy?.cancel()
        copy = viewModelScope.launch {
            _state.update { it.copy(importing = true, progress = null, importError = null) }
            val result = try {
                store.import(uri) { progress -> _state.update { it.copy(progress = progress) } }
            } catch (e: CancellationException) {
                _state.update { it.copy(importing = false) }
                throw e
            }
            val error = when (result) {
                ImportResult.DONE -> null
                ImportResult.NOT_A_MODEL -> R.string.ai_import_not_a_model
                ImportResult.NO_ROOM -> R.string.ai_no_room
                ImportResult.FAILED -> R.string.ai_import_failed
            }
            read()
            _state.update { it.copy(importing = false, importError = error) }
        }
    }

    fun cancelImport() {
        copy?.cancel()
    }
}
