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
import lib.pdftools.sign.FoundSignature
import lib.pdftools.sign.Ink
import lib.pdftools.sign.NoCertificateException
import lib.pdftools.sign.PageFrame
import lib.pdftools.sign.PdfSigner
import lib.pdftools.sign.SignatureBox
import lib.pdftools.sign.SignedPage
import lib.pdftools.sign.SigningCertificate
import lib.pdftools.sign.WrongPasswordException
import java.io.File
import java.io.IOException
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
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
    /** The signatures with certificates that the PDF already has. */
    val found: List<FoundSignature> = emptyList(),
    /** They let nothing be added. */
    val isLocked: Boolean = false,
    /** The one to sign with; its file is asked for each time, and nothing of it is kept. */
    val certificate: SigningCertificate? = null,
    /** The file of a certificate waits for its password; [wrongPassword]: the one given wasn't it. */
    val asksPassword: Boolean = false,
    val wrongPassword: Boolean = false,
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
        _state.update { it.copy(name = name, pages = emptyList(), picture = null, signed = emptyList(), found = emptyList(), isLocked = false, saved = null, box = null) }
        resolver.openInputStream(uri)?.use { input -> source.outputStream().use { input.copyTo(it) } } ?: throw IOException()
        val pdf = PdfSigner.read(source, folder)
        if (pdf.frames.isEmpty()) throw IOException()
        _state.update { it.copy(pages = pdf.frames, found = pdf.signatures, isLocked = pdf.isLocked) }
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
            val box = state.box ?: SignatureBox.initial(aspect(state), width, height)
            state.copy(page = index, picture = picture, box = box)
        }
    }

    fun move(box: SignatureBox) = _state.update { it.copy(box = box) }

    fun redraw() = _state.update { it.copy(drawing = true) }

    fun cancelDrawing() = _state.update { it.copy(drawing = false) }

    // ---------------------------------------------------------------------------------
    // The certificate

    private var certificateFile: ByteArray? = null

    fun chooseCertificate(uri: Uri) = work {
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException()
        certificateFile = bytes
        // Some have none
        if (!openCertificate("")) _state.update { it.copy(asksPassword = true, wrongPassword = false) }
    }

    fun givePassword(password: String) = work {
        if (!openCertificate(password)) _state.update { it.copy(wrongPassword = true) }
    }

    private fun openCertificate(password: String): Boolean {
        val bytes = certificateFile ?: return true
        val letters = password.toCharArray()
        val certificate = try {
            SigningCertificate.open(bytes.inputStream(), letters)
        } catch (_: WrongPasswordException) {
            return false
        } catch (_: NoCertificateException) {
            forgetCertificate()
            _state.update { it.copy(error = R.string.pdf_certificate_none) }
            return true
        } finally {
            letters.fill(' ')
        }
        forgetCertificate()
        _state.update { state ->
            // Without a drawing it's as wide as its lines need
            state.copy(certificate = certificate, saved = null, error = if (certificate.isValidOn(Date())) null else R.string.pdf_certificate_expired)
        }
        return true
    }

    fun forgetCertificate() {
        certificateFile?.fill(0)
        certificateFile = null
        _state.update { it.copy(asksPassword = false, wrongPassword = false, certificate = null, saved = null) }
    }

    /** What is read below the signature. */
    fun lines(certificate: SigningCertificate, date: Date = Date()): List<String> = listOf(
        getApplication<Application>().getString(R.string.pdf_certificate_signed_by, certificate.name),
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(date)
    )

    private fun aspect(state: SignState) = state.signature?.let { it.width.toFloat() / it.height } ?: LINES_ASPECT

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
        // On paper as often as wanted; beside other certificates' signatures only the own one, which leaves them valid
        val others = if (state.found.isEmpty() || state.certificate == null) state.signed else emptyList()
        state.copy(signed = others + SignedPage(state.page, box), saved = null)
    }

    fun removeLast() = _state.update { it.copy(signed = it.signed.dropLast(1), saved = null) }

    fun save(target: Uri) {
        val state = _state.value
        val signature = state.signature
        val certificate = state.certificate
        if (signature == null && certificate == null) return
        work {
            val file = File(folder, "signed.pdf")
            if (certificate == null) PdfSigner.sign(source, file, signature!!, state.signed, folder)
            else {
                val now = Calendar.getInstance()
                val pages = if (state.found.isEmpty() && signature != null) state.signed else state.signed.takeLast(1)
                PdfSigner.certify(source, file, signature, pages, certificate, lines(certificate, now.time), now, folder)
            }
            resolver.openOutputStream(target, "wt")?.use { output -> file.inputStream().use { it.copyTo(output) } } ?: throw IOException()
            file.delete()
            _state.update { it.copy(saved = target) }
        }
    }

    override fun onCleared() {
        certificateFile?.fill(0)
        folder.deleteRecursively()
    }

    private companion object {
        const val SHOWN_WIDTH = 1400
        const val PADDING = 8f
        const val STROKE = 8f
        // Two lines of text
        const val LINES_ASPECT = 5f
    }
}
