package lib.convert.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import lib.convert.Conversions
import lib.convert.R
import lib.convert.Target
import lib.convert.Way
import lib.convert.engine.PdfPictures
import lib.ocr.OfficeFiles
import lib.ocr.OfflineText
import java.io.File
import java.io.IOException

internal data class ConvertState(
    val name: String? = null,
    val targets: List<Target> = emptyList(),
    val target: Target? = null,
    val working: Boolean = false,
    /** The page being converted and how many there are. */
    val progress: Pair<Int, Int>? = null,
    val error: Int? = null,
    /** The converted file, ready to save. */
    val converted: File? = null,
    val saved: Uri? = null,
    /** How many pictures were saved. */
    val pictures: Int? = null
)

internal class ConvertViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(ConvertState())
    val state = _state.asStateFlow()

    private val folder = File(application.cacheDir, "convert").apply { deleteRecursively(); mkdirs() }
    private val resolver = application.contentResolver
    private val mutex = Mutex()

    /** The file to convert, with its own name. */
    var source: File? = null
        private set

    /** Where the editor puts the converted document. */
    val editorResult get() = File(folder, "converted").apply { mkdirs() }.let { File(it, Conversions.newName(source?.name ?: "file", _state.value.target?.format ?: "")) }

    private fun work(block: suspend () -> Unit) {
        viewModelScope.launch {
            mutex.withLock {
                _state.update { it.copy(working = true, error = null) }
                try {
                    withContext(Dispatchers.IO) { block() }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _state.update { it.copy(error = R.string.convert_error) }
                } catch (_: OutOfMemoryError) {
                    _state.update { it.copy(error = R.string.convert_error_memory) }
                }
                _state.update { it.copy(working = false, progress = null) }
            }
        }
    }

    fun choose(uri: Uri) = work {
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: uri.lastPathSegment.orEmpty()
        folder.listFiles()?.forEach { it.deleteRecursively() }
        // Only its name, never a path
        val file = File(File(folder, "source").apply { mkdirs() }, File(name).name.ifEmpty { "file" })
        resolver.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyTo(it) } } ?: throw IOException()
        source = file
        val targets = Conversions.targets(file.name)
        _state.update { ConvertState(name = file.name, targets = targets, target = targets.firstOrNull(), error = if (targets.isEmpty()) R.string.convert_unknown else null) }
    }

    fun setTarget(target: Target) = _state.update { it.copy(target = target, converted = null, saved = null, pictures = null) }

    /** Conversions on the device without the editors: PDFs to Word, Excel and text. */
    fun convertPdf() {
        val file = source ?: return
        val target = _state.value.target ?: return
        work {
            val application = getApplication<Application>()
            val result = File(File(folder, "converted").apply { mkdirs() }, Conversions.newName(file.name, target.format))
            OfflineText(application).use { reader ->
                if (target.way == Way.PDF_TO_TEXT) {
                    result.writeText(reader.ofPdf(file, folder).joinToString("\n\n") { it.trim() })
                } else {
                    val pages = reader.layoutOfPdf(file, folder) { page, count -> _state.update { it.copy(progress = page to count) } }
                    val bytes = if (target.way == Way.PDF_TO_EXCEL) OfficeFiles.workbook(application, pages) else OfficeFiles.document(pages)
                    if (bytes == null) {
                        _state.update { it.copy(error = R.string.convert_no_tables) }
                        return@work
                    }
                    result.writeBytes(bytes)
                }
            }
            _state.update { it.copy(converted = result) }
        }
    }

    fun converted(file: File?) {
        if (file?.exists() == true) _state.update { it.copy(converted = file) } else _state.update { it.copy(error = R.string.convert_error) }
    }

    fun failed(message: Int) = _state.update { it.copy(error = message) }

    fun save(target: Uri) {
        val file = _state.value.converted ?: return
        work {
            resolver.openOutputStream(target, "wt")?.use { output -> file.inputStream().use { it.copyTo(output) } } ?: throw IOException()
            _state.update { it.copy(saved = target) }
        }
    }

    /** Each page of the PDF as a JPEG in the folder [tree] the user chose. */
    fun savePictures(tree: Uri, page: String) {
        val file = source ?: return
        work {
            val destination = DocumentFile.fromTreeUri(getApplication<Application>(), tree) ?: throw IOException()
            val count = PdfPictures.pageCount(file)
            PdfPictures.write(file, output = { index ->
                destination.createFile("image/jpeg", Conversions.pictureName(file.name, index + 1, page).removeSuffix(".jpg"))
                    ?.let { resolver.openOutputStream(it.uri, "wt") }
            }, onPage = { index -> _state.update { it.copy(progress = index + 1 to count) } })
            _state.update { it.copy(pictures = count) }
        }
    }

    override fun onCleared() {
        folder.deleteRecursively()
    }
}
