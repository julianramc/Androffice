package lib.pdftools.ui

import android.app.Application
import android.graphics.BitmapFactory
import android.net.Uri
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
import lib.pdftools.Lock
import lib.pdftools.PdfBuilder
import lib.pdftools.PdfItem
import lib.pdftools.Quality
import lib.pdftools.R
import lib.pdftools.SharedFiles
import lib.pdftools.WorkFolder
import lib.pdftools.delivery
import lib.pdftools.isPdf
import lib.pdftools.moved
import java.io.File
import java.io.IOException

/**
 * [error]: a message and the name of the file it's about. [saved]: where the new PDF is, and
 * [savedSize] its bytes. [asking]: the id of the PDF whose password is asked for. [toShare]: what is
 * ready to go to another app.
 */
internal data class PdfToolsState(
    val items: List<PdfItem> = emptyList(),
    val quality: Quality = Quality.BALANCED,
    val working: Boolean = false,
    val error: Pair<Int, String>? = null,
    val saved: Uri? = null,
    val savedSize: Long = 0,
    val asking: Int? = null,
    val toShare: List<File>? = null
)

internal class PdfToolsViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(PdfToolsState())
    val state = _state.asStateFlow()

    private val work = WorkFolder(application.cacheDir, "pdf-tools")
    private val folder = work.folder
    private val resolver = application.contentResolver
    private var lastId = 0
    private val mutex = Mutex()

    val thumbnails = Thumbnails()

    /** No file was added yet, since it was opened. */
    val isNew get() = lastId == 0

    init {
        PDFBoxResourceLoader.init(application)
        SharedFiles.forget(application.cacheDir)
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
            val name = resolver.nameOf(uri) ?: "PDF $id"
            attempt(name, R.string.pdf_error_open) {
                val file = File(folder, id.toString())
                resolver.copy(uri, file)
                val isPicture = !file.isPdf()
                if (isPicture && !isReadable(file)) throw IOException()
                val lock = if (isPicture) null else PdfBuilder.lock(file, folder)
                val pageCount = if (isPicture) 1 else if (lock != null) 0 else PdfBuilder.pageCount(file, folder)
                // With its author's limits, but it opens
                val apart = file.takeIf { lock == Lock.AUTHOR }
                val item = PdfItem(id, name, file, pageCount, isPicture, lock = lock, apart = apart)
                _state.update { it.copy(items = it.items + item, asking = it.asking ?: id.takeIf { lock == Lock.PASSWORD }) }
            }
        }
    }

    private fun isReadable(picture: File): Boolean {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(picture.path, options)
        return options.outWidth > 0
    }

    fun askPassword(item: PdfItem) = _state.update { it.copy(asking = item.id) }

    fun dismissPassword() = _state.update { it.copy(asking = null) }

    /**
     * The [password] isn't kept: from here on a copy that opens without it is used. It asks again
     * if it's wrong; the author's isn't asked for unless the user wants to write it.
     */
    fun unlock(item: PdfItem, password: String) = work {
        attempt(item.name, R.string.pdf_error_open) {
            val apart = item.apart ?: File(folder, "${item.id}-apart")
            val lock = PdfBuilder.unlock(item.file, password, folder, apart)
            val pageCount = if (lock == null) PdfBuilder.pageCount(item.file, folder) else 0
            val after = item.tried(lock).let { it.copy(pageCount = pageCount, apart = apart.takeIf { _ -> it.lock?.isAuthors == true }) }
            edit(item) { after }
            if (after.lock?.isWrong != true) _state.update { state -> state.copy(asking = state.items.firstOrNull { it.lock == Lock.PASSWORD }?.id) }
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
        item.apart?.delete()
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

    /** Without keeping it: the new PDF, and the ones that can't be in it on their own. */
    fun share() {
        val (items, quality) = _state.value
        val delivery = items.delivery() ?: return
        work {
            attempt("", R.string.pdf_error_save) {
                val file = File(folder, "result.pdf")
                if (delivery.together.isNotEmpty()) PdfBuilder.build(delivery.together.mapNotNull { it.source() }, file, folder, quality)
                val made = if (delivery.together.isEmpty()) emptyList() else listOf(file to delivery.name)
                val files = SharedFiles.put(getApplication<Application>().cacheDir, made + delivery.apart.map { it.apart!! to it.name })
                file.delete()
                _state.update { it.copy(toShare = files) }
            }
        }
    }

    fun shared() = _state.update { it.copy(toShare = null) }

    override fun onCleared() = work.close()
}
