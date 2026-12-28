package lib.pdftools.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import lib.pdftools.PdfBuilder
import lib.pdftools.PdfItem
import lib.pdftools.Quality
import lib.pdftools.R
import lib.pdftools.moved
import java.io.File
import java.io.IOException

/**
 * [error]: a message and the name of the file it's about. [saved]: where the new PDF is, and
 * [savedSize] its bytes. [asking]: the id of the PDF whose password is asked for.
 */
internal data class PdfToolsState(
    val items: List<PdfItem> = emptyList(),
    val quality: Quality = Quality.BALANCED,
    val working: Boolean = false,
    val error: Pair<Int, String>? = null,
    val saved: Uri? = null,
    val savedSize: Long = 0,
    val asking: Int? = null
)

internal class PdfToolsViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(PdfToolsState())
    val state = _state.asStateFlow()

    private val folder = File(application.cacheDir, "pdf-tools").apply { deleteRecursively(); mkdirs() }
    private val resolver = application.contentResolver
    private var lastId = 0
    private val mutex = Mutex()

    val thumbnails = Thumbnails()

    init {
        PDFBoxResourceLoader.init(application)
    }

    private fun work(block: suspend () -> Unit) {
        viewModelScope.launch {
            mutex.withLock {
                _state.update { it.copy(working = true, error = null) }
                withContext(Dispatchers.IO) { block() }
                _state.update { it.copy(working = false) }
            }
        }
    }

    private suspend fun attempt(name: String, message: Int, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _state.update { it.copy(error = message to name) }
        } catch (_: OutOfMemoryError) {
            _state.update { it.copy(error = R.string.pdf_error_memory to name) }
        }
    }

    fun add(uris: List<Uri>) = work {
        for (uri in uris) {
            val id = ++lastId
            val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "PDF $id"
            attempt(name, R.string.pdf_error_open) {
                val file = File(folder, id.toString())
                resolver.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyTo(it) } } ?: throw IOException()
                val isPicture = resolver.getType(uri)?.startsWith("image/") == true
                val lock = if (isPicture) null else PdfBuilder.lock(file, folder)
                val pageCount = if (isPicture) 1 else if (lock != null) 0 else PdfBuilder.pageCount(file, folder)
                val item = PdfItem(id, name, file, pageCount, isPicture, lock = lock)
                _state.update { it.copy(items = it.items + item, asking = it.asking ?: item.id.takeIf { lock != null }) }
            }
        }
    }

    fun askPassword(item: PdfItem) = _state.update { it.copy(asking = item.id) }

    fun dismissPassword() = _state.update { it.copy(asking = null) }

    /** The [password] isn't kept: from here on a copy that opens without it is used. */
    fun unlock(item: PdfItem, password: String) = work {
        attempt(item.name, R.string.pdf_error_open) {
            val lock = PdfBuilder.unlock(item.file, password, folder)
            val pageCount = if (lock == null) PdfBuilder.pageCount(item.file, folder) else 0
            edit(item) { it.copy(lock = lock, pageCount = pageCount) }
            if (lock == null) _state.update { state -> state.copy(asking = state.items.firstOrNull { it.lock != null }?.id) }
        }
    }

    private fun edit(item: PdfItem, change: (PdfItem) -> PdfItem) =
        _state.update { state -> state.copy(items = state.items.map { if (it.id == item.id) change(it) else it }) }

    fun setPages(item: PdfItem, pages: String) = edit(item) { it.copy(pages = pages) }

    fun toggle(item: PdfItem, page: Int) = edit(item) { it.toggled(page) }

    /** The [page], or all of them. */
    fun turn(item: PdfItem, page: Int? = null) = edit(item) { it.turned(page) }

    fun move(item: PdfItem, by: Int) = _state.update { it.copy(items = it.items.moved(item.id, by)) }

    fun setQuality(quality: Quality) = _state.update { it.copy(quality = quality) }

    fun remove(item: PdfItem) {
        item.file.delete()
        _state.update { state -> state.copy(items = state.items.filter { it.id != item.id }) }
    }

    fun save(target: Uri) {
        val (items, quality) = _state.value
        work {
            attempt("", R.string.pdf_error_save) {
                val file = File(folder, "result.pdf")
                PdfBuilder.build(items.mapNotNull { it.source() }, file, folder, quality)
                val size = file.length()
                resolver.openOutputStream(target, "wt")?.use { output -> file.inputStream().use { it.copyTo(output) } } ?: throw IOException()
                file.delete()
                _state.update { it.copy(saved = target, savedSize = size) }
            }
        }
    }

    override fun onCleared() {
        folder.deleteRecursively()
    }
}
