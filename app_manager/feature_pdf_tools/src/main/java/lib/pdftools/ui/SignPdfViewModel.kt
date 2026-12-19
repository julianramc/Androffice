package lib.pdftools.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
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
import lib.pdftools.ProtectedPdfException
import lib.pdftools.R
import lib.pdftools.sign.Ink
import lib.pdftools.sign.PageFrame
import lib.pdftools.sign.PdfSigner
import lib.pdftools.sign.SignatureBox
import lib.pdftools.sign.SignedPage
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

internal data class SignState(
    val name: String? = null,
    val pages: List<PageFrame> = emptyList(),
    val page: Int = 0,
    /** The page shown. */
    val picture: Bitmap? = null,
    /** The user's signature, saved in the app; null until they draw it. */
    val signature: Bitmap? = null,
    val drawing: Boolean = false,
    /** Where the signature goes on the page shown. */
    val box: SignatureBox? = null,
    val signed: List<SignedPage> = emptyList(),
    val working: Boolean = false,
    val error: Int? = null,
    val saved: Uri? = null
)

internal class SignPdfViewModel(application: Application) : AndroidViewModel(application) {

    private val folder = File(application.cacheDir, "pdf-sign").apply { deleteRecursively(); mkdirs() }
    private val source = File(folder, "source.pdf")
    // Only in the app's private storage
    private val signatureFile = File(application.filesDir, "signature.png")
    private val resolver = application.contentResolver
    private val mutex = Mutex()

    private val _state = MutableStateFlow(SignState())
    val state = _state.asStateFlow()

    init {
        PDFBoxResourceLoader.init(application)
        val saved = runCatching { BitmapFactory.decodeFile(signatureFile.path) }.getOrNull()
        _state.update { it.copy(signature = saved, drawing = saved == null) }
    }

    private fun work(block: suspend () -> Unit) {
        viewModelScope.launch {
            mutex.withLock {
                _state.update { it.copy(working = true, error = null) }
                try {
                    withContext(Dispatchers.IO) { block() }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: ProtectedPdfException) {
                    _state.update { it.copy(error = R.string.pdf_sign_protected) }
                } catch (_: Exception) {
                    _state.update { it.copy(error = R.string.pdf_error_open_any) }
                } catch (_: OutOfMemoryError) {
                    _state.update { it.copy(error = R.string.pdf_error_memory_any) }
                }
                _state.update { it.copy(working = false) }
            }
        }
    }

    fun choose(uri: Uri) = work {
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "PDF"
        _state.update { it.copy(name = name, pages = emptyList(), picture = null, signed = emptyList(), saved = null, box = null) }
        resolver.openInputStream(uri)?.use { input -> source.outputStream().use { input.copyTo(it) } } ?: throw IOException()
        val pages = PdfSigner.frames(source, folder)
        if (pages.isEmpty()) throw IOException()
        _state.update { it.copy(pages = pages) }
        show(0)
    }

    fun go(page: Int) = work { show(page) }

    private fun show(page: Int) {
        val pages = _state.value.pages
        val index = page.coerceIn(0, pages.lastIndex)
        val picture = ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                renderer.openPage(index).use { shown ->
                    // As shown, turned; sharp enough on a phone
                    val scale = SHOWN_WIDTH.toFloat() / maxOf(shown.width, shown.height)
                    val bitmap = Bitmap.createBitmap(
                        maxOf(1, (shown.width * scale).roundToInt()), maxOf(1, (shown.height * scale).roundToInt()), Bitmap.Config.ARGB_8888
                    )
                    bitmap.eraseColor(Color.WHITE)
                    shown.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                }
            }
        }
        _state.update { state ->
            val (width, height) = pages[index].shownSize
            val box = state.box ?: state.signature?.let { SignatureBox.initial(it.width.toFloat() / it.height, width, height) }
            state.copy(page = index, picture = picture, box = box)
        }
    }

    fun move(box: SignatureBox) = _state.update { it.copy(box = box) }

    fun redraw() = _state.update { it.copy(drawing = true) }

    fun cancelDrawing() = _state.update { it.copy(drawing = it.signature == null) }

    /** The signature drawn on a [width] x [height] pad, as [strokes] of points: kept for next time. */
    fun saveSignature(strokes: List<List<Pair<Float, Float>>>, width: Int, height: Int, ink: Int) = work {
        val bounds = Ink.bounds(strokes, PADDING, width, height) ?: return@work
        val pad = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            style = Paint.Style.STROKE
            strokeWidth = STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val canvas = Canvas(pad)
        strokes.filter { it.isNotEmpty() }.forEach { stroke ->
            val path = Path().apply {
                moveTo(stroke[0].first, stroke[0].second)
                // A dot is drawn too
                if (stroke.size == 1) lineTo(stroke[0].first + 0.1f, stroke[0].second)
                stroke.drop(1).forEach { lineTo(it.first, it.second) }
            }
            canvas.drawPath(path, paint)
        }
        val signature = Bitmap.createBitmap(
            pad, bounds.left.toInt(), bounds.top.toInt(),
            maxOf(1, (bounds.right - bounds.left).toInt()), maxOf(1, (bounds.bottom - bounds.top).toInt())
        )
        if (signature !== pad) pad.recycle()
        signatureFile.outputStream().use { signature.compress(Bitmap.CompressFormat.PNG, 100, it) }
        _state.update { state ->
            val frame = state.pages.getOrNull(state.page)
            val box = frame?.shownSize?.let { (pageWidth, pageHeight) -> SignatureBox.initial(signature.width.toFloat() / signature.height, pageWidth, pageHeight) }
            state.copy(signature = signature, drawing = false, box = box)
        }
    }

    /** The signature where the box is, on the page shown. */
    fun place() = _state.update { state ->
        val box = state.box ?: return@update state
        state.copy(signed = state.signed + SignedPage(state.page, box), saved = null)
    }

    fun removeLast() = _state.update { it.copy(signed = it.signed.dropLast(1), saved = null) }

    fun save(target: Uri) {
        val state = _state.value
        val signature = state.signature ?: return
        work {
            val file = File(folder, "signed.pdf")
            PdfSigner.sign(source, file, signature, state.signed, folder)
            resolver.openOutputStream(target, "wt")?.use { output -> file.inputStream().use { it.copyTo(output) } } ?: throw IOException()
            file.delete()
            _state.update { it.copy(saved = target) }
        }
    }

    override fun onCleared() {
        folder.deleteRecursively()
    }

    private companion object {
        const val SHOWN_WIDTH = 1400
        const val PADDING = 8f
        const val STROKE = 8f
    }
}
