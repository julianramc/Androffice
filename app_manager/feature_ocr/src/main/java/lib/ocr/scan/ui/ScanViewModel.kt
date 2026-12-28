package lib.ocr.scan.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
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
import lib.ocr.OfficeFiles
import lib.ocr.R
import lib.ocr.engine.Pictures
import lib.ocr.engine.ScanFilter
import lib.ocr.engine.ScanPdf
import lib.ocr.engine.ScanPictures
import lib.ocr.engine.TextReader
import lib.ocr.scan.Quad
import lib.ocr.text.PageLayout
import java.io.File
import java.io.IOException

/** A photographed sheet: the photo (the right way up), where the sheet is on it, and how it looks. */
internal data class ScanPage(
    val id: Int,
    val photo: File,
    val width: Int,
    val height: Int,
    val quad: Quad,
    /** The sheet straightened, small, to show it. */
    val preview: Bitmap
)

/** What the sheets are saved as. */
internal enum class ScanFormat(val extension: String, val type: String) {
    /** Their pictures. */
    PDF("pdf", "application/pdf"),
    /** Their text, with its titles, lists and tables. */
    WORD("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    /** Their tables. */
    EXCEL("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
}

internal data class ScanState(
    val pages: List<ScanPage> = emptyList(),
    val filter: ScanFilter = ScanFilter.DOCUMENT,
    /** The text is read and put under the pictures, so the PDF can be searched. */
    val readText: Boolean = true,
    val format: ScanFormat = ScanFormat.PDF,
    /** The page whose corners are being marked, and its photo small enough to show. */
    val editing: Pair<ScanPage, Bitmap>? = null,
    val working: Boolean = false,
    /** The page being saved and how many there are. */
    val progress: Pair<Int, Int>? = null,
    val error: Int? = null,
    /** Where it was saved, and as what. */
    val saved: Pair<Uri, ScanFormat>? = null
)

internal class ScanViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(ScanState())
    val state = _state.asStateFlow()

    private val folder = File(application.cacheDir, "scan").apply { deleteRecursively(); mkdirs() }
    private val resolver = application.contentResolver
    private val mutex = Mutex()
    private var lastId = 0

    /** Where the camera puts the next photo. */
    val cameraFile get() = File(folder, "camera.jpg")

    init {
        PDFBoxResourceLoader.init(application)
    }

    private fun work(block: suspend () -> Unit) {
        viewModelScope.launch {
            mutex.withLock {
                _state.update { it.copy(working = true, error = null) }
                try {
                    withContext(Dispatchers.IO) { block() }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: OutOfMemoryError) {
                    _state.update { it.copy(error = R.string.scan_error_memory) }
                } catch (_: Exception) {
                    _state.update { it.copy(error = R.string.scan_error) }
                }
                _state.update { it.copy(working = false, progress = null) }
            }
        }
    }

    /** The camera's photo: a new page, whose corners are shown to check them. */
    fun addPhoto() = work { add(cameraFile) }

    fun addPictures(uris: List<Uri>) = work {
        for (uri in uris) {
            val file = File(folder, "picked.jpg")
            resolver.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyTo(it) } } ?: throw IOException()
            add(file, edit = uris.size == 1)
        }
    }

    private fun add(source: File, edit: Boolean = true) {
        val bitmap = Pictures.read(source) ?: throw IOException("Not a picture")
        // Shown to mark the corners, if it's small enough already
        var shown: Bitmap? = null
        try {
            val id = ++lastId
            val photo = File(folder, "photo-$id.jpg")
            ScanPictures.saveJpeg(bitmap, photo)
            val quad = ScanPictures.findSheet(bitmap)
            val page = ScanPage(id, photo, bitmap.width, bitmap.height, quad, preview(bitmap, quad, _state.value.filter))
            _state.update { it.copy(pages = it.pages + page, saved = null) }
            if (edit) {
                val small = ScanPictures.shrink(bitmap, SHOWN_SIDE)
                shown = small
                _state.update { it.copy(editing = page to small) }
            }
        } finally {
            if (shown !== bitmap) bitmap.recycle()
        }
        source.delete()
    }

    private fun preview(bitmap: Bitmap, quad: Quad, filter: ScanFilter) = ScanPictures.straighten(bitmap, quad, filter, PREVIEW_SIDE)

    /** Shows the page's photo to mark the sheet's corners. */
    fun edit(page: ScanPage) = work {
        val bitmap = Pictures.read(page.photo) ?: throw IOException()
        val shown = ScanPictures.shrink(bitmap, SHOWN_SIDE)
        if (shown !== bitmap) bitmap.recycle()
        _state.update { it.copy(editing = page to shown) }
    }

    /** The corners marked on the photo shown, [shownWidth] pixels wide. */
    fun setCorners(page: ScanPage, quad: Quad, shownWidth: Int) = work {
        val corners = quad.scaled(page.width.toFloat() / shownWidth)
        val bitmap = Pictures.read(page.photo) ?: throw IOException()
        val updated = try {
            page.copy(quad = corners, preview = preview(bitmap, corners, _state.value.filter))
        } finally {
            bitmap.recycle()
        }
        replace(updated)
        closeEditor()
    }

    fun closeEditor() = _state.update { it.copy(editing = null) }

    fun turnRight(page: ScanPage) = work {
        val bitmap = Pictures.read(page.photo) ?: throw IOException()
        val turned = ScanPictures.turnRight(bitmap)
        bitmap.recycle()
        try {
            ScanPictures.saveJpeg(turned, page.photo)
            val quad = page.quad.turnedRight(page.height)
            replace(page.copy(width = turned.width, height = turned.height, quad = quad, preview = preview(turned, quad, _state.value.filter)))
        } finally {
            turned.recycle()
        }
    }

    fun remove(page: ScanPage) {
        page.photo.delete()
        _state.update { state -> state.copy(pages = state.pages.filter { it.id != page.id }, saved = null) }
    }

    fun moveUp(page: ScanPage) = _state.update { state ->
        val index = state.pages.indexOfFirst { it.id == page.id }
        if (index <= 0) state else state.copy(pages = state.pages.toMutableList().apply { add(index - 1, removeAt(index)) })
    }

    fun setFilter(filter: ScanFilter) {
        _state.update { it.copy(filter = filter) }
        work {
            for (page in _state.value.pages) {
                val bitmap = Pictures.read(page.photo) ?: continue
                try {
                    replace(page.copy(preview = preview(bitmap, page.quad, filter)))
                } finally {
                    bitmap.recycle()
                }
            }
        }
    }

    fun setReadText(read: Boolean) = _state.update { it.copy(readText = read) }

    fun setFormat(format: ScanFormat) = _state.update { it.copy(format = format, saved = null, error = null) }

    private fun replace(page: ScanPage) =
        _state.update { state -> state.copy(pages = state.pages.map { if (it.id == page.id) page else it }) }

    fun save(target: Uri) {
        val state = _state.value
        work { if (state.format == ScanFormat.PDF) savePdf(target, state) else saveOffice(target, state) }
    }

    // Each sheet straightened, for [use]
    private suspend fun <T> sheets(state: ScanState, use: suspend (ScanPage, Bitmap) -> T): List<T> = state.pages.mapIndexed { index, page ->
        _state.update { it.copy(progress = index + 1 to state.pages.size) }
        val photo = Pictures.read(page.photo) ?: throw IOException()
        val straight = try {
            ScanPictures.straighten(photo, page.quad, state.filter)
        } finally {
            photo.recycle()
        }
        try {
            use(page, straight)
        } finally {
            straight.recycle()
        }
    }

    private suspend fun saveOffice(target: Uri, state: ScanState) {
        val pages = TextReader().use { reader -> sheets(state) { _, sheet -> PageLayout(reader.readLines(sheet)) } }
        val bytes = when {
            state.format == ScanFormat.EXCEL -> OfficeFiles.workbook(getApplication(), pages)
            pages.any { it.blocks.isNotEmpty() } -> OfficeFiles.document(pages)
            else -> null
        }
        if (bytes == null) {
            // The file was made when its name was chosen
            runCatching { DocumentsContract.deleteDocument(resolver, target) }
            _state.update { it.copy(error = if (state.format == ScanFormat.EXCEL) R.string.scan_no_tables else R.string.ocr_nothing) }
            return
        }
        resolver.openOutputStream(target, "wt")?.use { it.write(bytes) } ?: throw IOException()
        _state.update { it.copy(saved = target to state.format) }
    }

    private suspend fun savePdf(target: Uri, state: ScanState) {
        val reader = if (state.readText) TextReader() else null
        try {
            val pages = sheets(state) { page, sheet ->
                val picture = File(folder, "page-${page.id}.jpg")
                ScanPictures.saveJpeg(sheet, picture)
                ScanPdf.Page(picture, sheet.width, sheet.height, reader?.readLines(sheet).orEmpty())
            }
            val file = File(folder, "scan.pdf")
            ScanPdf.write(pages, file, folder)
            resolver.openOutputStream(target, "wt")?.use { output -> file.inputStream().use { it.copyTo(output) } } ?: throw IOException()
            file.delete()
            pages.forEach { it.picture.delete() }
            _state.update { it.copy(saved = target to state.format) }
        } finally {
            reader?.close()
        }
    }

    override fun onCleared() {
        folder.deleteRecursively()
    }

    private companion object {
        const val PREVIEW_SIDE = 600
        const val SHOWN_SIDE = 1600
    }
}
