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
import lib.pdftools.PageRanges
import lib.pdftools.PdfBuilder
import lib.pdftools.PdfSource
import lib.pdftools.ProtectedPdfException
import lib.pdftools.R
import java.io.File
import java.io.IOException

/** [pageCount] is null for a picture. [pages]: what the user wrote. */
internal data class PdfItem(val id: Int, val name: String, val file: File, val pageCount: Int?, val pages: String = "") {
    val chosen: Set<Int>? get() = pageCount?.let { PageRanges.parse(pages, it) }
    val isValid get() = pageCount == null || chosen != null
}

internal data class PdfToolsState(
    val items: List<PdfItem> = emptyList(),
    val working: Boolean = false,
    /** A message and the name of the file it's about. */
    val error: Pair<Int, String>? = null,
    /** Where the new PDF was saved. */
    val saved: Uri? = null
)

internal class PdfToolsViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(PdfToolsState())
    val state = _state.asStateFlow()

    private val folder = File(application.cacheDir, "pdf-tools").apply { deleteRecursively(); mkdirs() }
    private val resolver = application.contentResolver
    private var lastId = 0
    private val mutex = Mutex()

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
        } catch (_: ProtectedPdfException) {
            _state.update { it.copy(error = R.string.pdf_error_protected to name) }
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
                val item = PdfItem(id, name, file, if (isPicture) null else PdfBuilder.pageCount(file, folder))
                _state.update { it.copy(items = it.items + item) }
            }
        }
    }

    fun setPages(item: PdfItem, pages: String) =
        _state.update { state -> state.copy(items = state.items.map { if (it.id == item.id) it.copy(pages = pages) else it }) }

    fun remove(item: PdfItem) {
        item.file.delete()
        _state.update { state -> state.copy(items = state.items.filter { it.id != item.id }) }
    }

    fun moveUp(item: PdfItem) = _state.update { state ->
        val index = state.items.indexOfFirst { it.id == item.id }
        if (index <= 0) state else state.copy(items = state.items.toMutableList().apply { add(index - 1, removeAt(index)) })
    }

    fun save(target: Uri) {
        val items = _state.value.items
        work {
            attempt("", R.string.pdf_error_save) {
                val file = File(folder, "result.pdf")
                val sources = items.map { item -> item.chosen?.let { PdfSource.Pages(item.file, it) } ?: PdfSource.Picture(item.file) }
                PdfBuilder.build(sources, file, folder)
                resolver.openOutputStream(target, "wt")?.use { output -> file.inputStream().use { it.copyTo(output) } } ?: throw IOException()
                file.delete()
                _state.update { it.copy(saved = target) }
            }
        }
    }

    override fun onCleared() {
        folder.deleteRecursively()
    }
}
