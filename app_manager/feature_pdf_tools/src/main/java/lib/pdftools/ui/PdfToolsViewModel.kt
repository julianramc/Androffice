package lib.pdftools.ui

import android.app.Application
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import lib.pdftools.LightTable
import lib.pdftools.Lock
import lib.pdftools.PdfBuilder
import lib.pdftools.PdfItem
import lib.pdftools.Quality
import lib.pdftools.R
import lib.pdftools.SharedFiles
import lib.pdftools.WorkFolder
import lib.pdftools.isPdf
import lib.pdftools.sources
import java.io.File
import java.io.IOException

/** Where a new PDF is, or the first of [count], its bytes and those of the files its pages are of. */
internal class Saved(val uri: Uri, val size: Long, val before: Long, val count: Int)

/**
 * [table]: the pages of the [items], as they'll be. [sizes]: what the new PDF takes with each quality,
 * as far as it was tried. [isProtected]: it will have a password. [error]: a message and the name of
 * the file it's about. [asking]: the id of the PDF whose password is asked for. [toShare]: what is
 * ready to go to another app.
 */
internal data class PdfToolsState(
    val items: List<PdfItem> = emptyList(),
    val table: LightTable = LightTable(),
    val canUndo: Boolean = false,
    val quality: Quality = Quality.BALANCED,
    val sizes: Map<Quality, Long> = emptyMap(),
    val isProtected: Boolean = false,
    val working: Boolean = false,
    val error: Pair<Int, String>? = null,
    val saved: Saved? = null,
    val asking: Int? = null,
    val toShare: List<File>? = null
) {
    /** Every file can be used: none waits for its password. */
    val isReady get() = table.sheets.isNotEmpty() && items.all { it.lock == null }
}

internal class PdfToolsViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(PdfToolsState())
    val state = _state.asStateFlow()

    private val work = WorkFolder(application.cacheDir, "pdf-tools")
    private val folder = work.folder
    private val resolver = application.contentResolver
    private var lastId = 0
    private val mutex = Mutex()

    // The table before each change, and before what is dragged now
    private val past = ArrayDeque<LightTable>()
    private var beforeDrag: LightTable? = null
    // Not in the state, which can be written down with the screen's
    private var password = ""
    private var measuring: Job? = null

    val thumbnails = Thumbnails()

    /** No file was added yet, since it was opened. */
    val isNew get() = lastId == 0

    init {
        PDFBoxResourceLoader.init(application)
        SharedFiles.forget(application.cacheDir)
    }

    private fun work(block: suspend () -> Unit) {
        measuring?.cancel()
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
                _state.update {
                    it.copy(
                        items = it.items + item, table = it.table.added(id, pageCount), sizes = emptyMap(),
                        asking = it.asking ?: id.takeIf { lock == Lock.PASSWORD }
                    )
                }
                withContext(Dispatchers.Main) { forgetPast() }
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
            _state.update { state ->
                state.copy(
                    items = state.items.map { if (it.id == item.id) after else it },
                    table = state.table.added(item.id, pageCount, after = state.items.dropWhile { it.id != item.id }.drop(1).mapTo(mutableSetOf()) { it.id }),
                    sizes = emptyMap()
                )
            }
            withContext(Dispatchers.Main) { forgetPast() }
            if (after.lock?.isWrong != true) _state.update { state -> state.copy(asking = state.items.firstOrNull { it.lock == Lock.PASSWORD }?.id) }
        }
    }

    /** Changes the pages on the table, or which of them are chosen. */
    fun change(edit: (LightTable) -> LightTable) = replace(_state.value.table, edit(_state.value.table))

    private fun replace(before: LightTable, after: LightTable) {
        val isOther = after.parts() != before.parts()
        if (isOther) {
            measuring?.cancel()
            past.addLast(before)
            if (past.size > MOST_PAST) past.removeFirst()
        }
        _state.update { it.copy(table = after, canUndo = past.isNotEmpty(), sizes = if (isOther) emptyMap() else it.sizes, saved = it.saved.takeIf { !isOther }) }
    }

    fun undo() {
        val before = past.removeLastOrNull() ?: return
        _state.update { it.copy(table = before.noneChosen(), canUndo = past.isNotEmpty(), sizes = emptyMap()) }
    }

    // Before this there were other files
    private fun forgetPast() {
        past.clear()
        _state.update { it.copy(canUndo = false) }
    }

    /** The page is dragged over the place [to]; [drop] ends it. */
    fun drag(id: Int, to: Int) {
        if (beforeDrag == null) beforeDrag = _state.value.table
        _state.update { it.copy(table = it.table.moved(id, to)) }
    }

    fun drop(id: Int) {
        val before = beforeDrag ?: return
        beforeDrag = null
        replace(before, _state.value.table.gathered(id, before))
    }

    /** The new PDF will only open with the [password]; with any if it's "". */
    fun protect(password: String) {
        this.password = password
        _state.update { it.copy(isProtected = password.isNotEmpty()) }
    }

    /** Tries how much the new PDF takes with each quality. */
    fun measure() {
        val (items, table) = _state.value
        if (!_state.value.isReady || measuring?.isActive == true) return
        measuring = viewModelScope.launch {
            mutex.withLock {
                for (quality in Quality.entries.filter { it !in _state.value.sizes }) {
                    val size = withContext(Dispatchers.IO) { runCatching { build(table, items, quality).sumOf { file -> file.length().also { file.delete() } } }.getOrNull() }
                    _state.update { if (size == null || it.table.parts() != table.parts()) it else it.copy(sizes = it.sizes + (quality to size)) }
                }
            }
        }
    }

    // A file of each part of the table
    private fun build(table: LightTable, items: List<PdfItem>, quality: Quality): List<File> = table.parts().mapIndexed { index, part ->
        File(folder, "result-$index.pdf").also { PdfBuilder.build(part.sources(items), it, folder, quality, password) }
    }

    fun setQuality(quality: Quality) = _state.update { it.copy(quality = quality) }

    fun remove(item: PdfItem) {
        item.file.delete()
        item.apart?.delete()
        measuring?.cancel()
        _state.update { state -> state.copy(items = state.items.filter { it.id != item.id }, table = state.table.without(item.id), sizes = emptyMap()) }
        forgetPast()
    }

    /** Into the file [target], or into a new one of each PDF there will be in the folder [target]. */
    fun save(target: Uri) {
        val state = _state.value
        work {
            attempt("", R.string.pdf_error_save) {
                val names = state.table.delivery(state.items)?.names ?: throw IOException()
                val files = build(state.table, state.items, state.quality)
                val targets = if (files.size == 1) listOf(target) else {
                    val parent = DocumentsContract.buildDocumentUriUsingTree(target, DocumentsContract.getTreeDocumentId(target))
                    names.map { DocumentsContract.createDocument(resolver, parent, PDF, it) ?: throw IOException() }
                }
                val size = files.sumOf { it.length() }
                files.zip(targets) { file, uri ->
                    resolver.openOutputStream(uri, "wt")?.use { output -> file.inputStream().use { it.copyTo(output) } } ?: throw IOException()
                    file.delete()
                }
                val used = state.table.sheets.mapTo(mutableSetOf()) { it.item }
                val before = state.items.filter { it.id in used }.sumOf { it.file.length() }
                _state.update { it.copy(saved = Saved(targets.first(), size, before, files.size)) }
            }
        }
    }

    /** Without keeping them: the new PDF, or those the table is split in, and the files that can't be in it. */
    fun share() {
        val state = _state.value
        val delivery = state.table.delivery(state.items) ?: return
        work {
            attempt("", R.string.pdf_error_save) {
                val made = build(state.table, state.items, state.quality)
                val files = SharedFiles.put(getApplication<Application>().cacheDir, made.zip(delivery.names) + delivery.apart.map { it.apart!! to it.name })
                made.forEach { it.delete() }
                _state.update { it.copy(toShare = files) }
            }
        }
    }

    fun shared() = _state.update { it.copy(toShare = null) }

    override fun onCleared() = work.close()

    private companion object {
        const val MOST_PAST = 50
    }
}
