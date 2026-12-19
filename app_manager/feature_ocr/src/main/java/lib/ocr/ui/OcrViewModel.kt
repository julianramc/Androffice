package lib.ocr.ui

import android.app.Application
import android.graphics.Bitmap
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
import lib.ocr.R
import lib.ocr.engine.PdfPages
import lib.ocr.engine.Pictures
import lib.ocr.engine.ProtectedPdfException
import lib.ocr.engine.TextReader
import lib.ocr.text.Pages
import java.io.File
import java.io.IOException

internal data class OcrState(
    val working: Boolean = false,
    /** The page being read and how many the PDF has, while reading one. */
    val page: Pair<Int, Int>? = null,
    /** What was read; null before anything was. */
    val text: String? = null,
    /** A message and the name of the file it's about. */
    val error: Pair<Int, String>? = null,
    val saved: Boolean = false
)

internal class OcrViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(OcrState())
    val state = _state.asStateFlow()

    private val folder = File(application.cacheDir, "ocr").apply { deleteRecursively(); mkdirs() }
    private val resolver = application.contentResolver
    private val mutex = Mutex()

    init {
        PDFBoxResourceLoader.init(application)
    }

    private fun work(block: suspend () -> Unit) {
        viewModelScope.launch {
            mutex.withLock {
                _state.update { it.copy(working = true, error = null, saved = false) }
                withContext(Dispatchers.IO) { block() }
                _state.update { it.copy(working = false, page = null) }
            }
        }
    }

    /** Reads photos and PDFs, in this order, into one text. */
    fun read(uris: List<Uri>) = work {
        val texts = mutableListOf<String>()
        TextReader().use { reader ->
            for (uri in uris) {
                val name = name(uri)
                try {
                    val file = File(folder, "source")
                    resolver.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyTo(it) } } ?: throw IOException()
                    texts += if (isPdf(file)) readPdf(file, reader) else readPicture(file, reader)
                    file.delete()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: ProtectedPdfException) {
                    _state.update { it.copy(error = R.string.ocr_error_protected to name) }
                } catch (_: Exception) {
                    _state.update { it.copy(error = R.string.ocr_error_open to name) }
                } catch (_: OutOfMemoryError) {
                    _state.update { it.copy(error = R.string.ocr_error_memory to name) }
                }
            }
        }
        _state.update { it.copy(text = Pages.join(texts)) }
    }

    private fun name(uri: Uri) = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment ?: ""

    private fun isPdf(file: File): Boolean {
        val start = ByteArray(1024)
        val read = file.inputStream().use { it.read(start) }
        return read > 0 && Pages.isPdf(start.copyOf(read))
    }

    private suspend fun readPicture(file: File, reader: TextReader): String {
        val bitmap = Pictures.read(file) ?: throw IOException("Not a picture")
        return bitmap.readWith(reader)
    }

    // The pages that have their text keep it; the others are read from their pictures
    private suspend fun readPdf(file: File, reader: TextReader): String = PdfPages(file).use { pdf ->
        val texts = try {
            pdf.texts(folder)
        } catch (e: ProtectedPdfException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        val pages = (0 until pdf.count).map { index ->
            val text = texts.getOrNull(index).orEmpty()
            if (!Pages.needsOcr(text)) return@map text
            _state.update { it.copy(page = index + 1 to pdf.count) }
            pdf.picture(index).readWith(reader).ifBlank { text }
        }
        Pages.join(pages)
    }

    private suspend fun Bitmap.readWith(reader: TextReader): String = try {
        reader.read(this)
    } finally {
        recycle()
    }

    fun save(target: Uri, text: String) = work {
        try {
            resolver.openOutputStream(target, "wt")?.use { it.write(text.toByteArray()) } ?: throw IOException()
            _state.update { it.copy(saved = true) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _state.update { it.copy(error = R.string.ocr_error_save to "") }
        }
    }

    /** A file in the cache with [text], to share it or hand it to the AI. */
    fun textFile(name: String, text: String): File = File(folder, name).apply { writeText(text) }

    override fun onCleared() {
        folder.deleteRecursively()
    }
}
