package lib.ocr.engine

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import lib.ocr.text.OcrLine
import lib.ocr.text.PictureSize
import java.io.Closeable
import java.io.File
import java.io.IOException

internal class ProtectedPdfException : IOException()

/** The pages of a PDF: the text they have, and their pictures for the ones that have none. */
internal class PdfPages(private val file: File) : Closeable {

    private val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)

    // It can't open PDFs with a password
    private val renderer = try {
        PdfRenderer(descriptor)
    } catch (_: SecurityException) {
        descriptor.close()
        throw ProtectedPdfException()
    } catch (e: Exception) {
        descriptor.close()
        throw e
    }

    val count get() = renderer.pageCount

    /** The text of each page, empty where it has none. Its temporary files go to [temporary]. */
    fun texts(temporary: File): List<String> = open(temporary).use {
        val stripper = PDFTextStripper()
        (1..it.numberOfPages).map { page ->
            stripper.startPage = page
            stripper.endPage = page
            runCatching { stripper.getText(it) }.getOrDefault("")
        }
    }

    /** The lines of each page and where they are, none where it has no text. */
    fun lines(temporary: File): List<List<OcrLine>> = open(temporary).use {
        (1..it.numberOfPages).map { page -> runCatching { PdfLines.of(it, page) }.getOrDefault(emptyList()) }
    }

    private fun open(temporary: File) = try {
        PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly().setTempDir(temporary))
    } catch (_: InvalidPasswordException) {
        throw ProtectedPdfException()
    }

    /** The page [index] (from 0) on white, sharp enough to read its letters. */
    fun picture(index: Int): Bitmap = renderer.openPage(index).use { page ->
        // In points
        val size = PictureSize.ofPage(page.width.toFloat(), page.height.toFloat())
        val bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        bitmap
    }

    override fun close() {
        renderer.close()
        descriptor.close()
    }
}
