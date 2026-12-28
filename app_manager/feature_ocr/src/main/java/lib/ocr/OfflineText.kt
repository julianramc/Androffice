package lib.ocr

import android.content.Context
import android.graphics.Bitmap
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import lib.ocr.engine.PdfPages
import lib.ocr.engine.Pictures
import lib.ocr.engine.TextReader
import lib.ocr.text.PageLayout
import lib.ocr.text.Pages
import java.io.Closeable
import java.io.File

/**
 * The text of photos and PDFs, read on the device without the Internet, for other parts of the
 * app (the search in documents, conversions). Pages of PDFs that have their text keep it; the
 * others are read from their pictures. Close it when done: it holds ML Kit's model.
 */
class OfflineText(context: Context) : Closeable {

    init {
        PDFBoxResourceLoader.init(context.applicationContext)
    }

    private val readerHolder = lazy { TextReader() }
    private val reader by readerHolder

    /** The text of a photo; empty if it isn't one or has none. */
    suspend fun ofPicture(file: File): String {
        val bitmap = Pictures.read(file) ?: return ""
        return try {
            reader.read(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * The text of each page of a PDF. With [readScans] false, pages without text stay empty.
     * Its temporary files go to [temporary]. Throws if it has a password or can't be opened.
     */
    suspend fun ofPdf(file: File, temporary: File, readScans: Boolean = true): List<String> = PdfPages(file).use { pdf ->
        val texts = runCatching { pdf.texts(temporary) }.getOrDefault(emptyList())
        (0 until pdf.count).map { index ->
            val text = texts.getOrNull(index).orEmpty()
            if (!readScans || !Pages.needsOcr(text)) return@map text
            val picture: Bitmap = pdf.picture(index)
            try {
                reader.read(picture).ifBlank { text }
            } finally {
                picture.recycle()
            }
        }
    }

    /**
     * What each page of a PDF has, to write it in Word or Excel: its titles, paragraphs, lists and
     * tables. The pages without text are read from their pictures; [onPage] says which is being read.
     */
    suspend fun layoutOfPdf(file: File, temporary: File, onPage: (Int, Int) -> Unit = { _, _ -> }): List<PageLayout> = PdfPages(file).use { pdf ->
        val lines = runCatching { pdf.lines(temporary) }.getOrDefault(emptyList())
        (0 until pdf.count).map { index ->
            onPage(index + 1, pdf.count)
            val written = lines.getOrNull(index).orEmpty()
            if (!Pages.needsOcr(written.joinToString(" ") { it.text })) return@map PageLayout(written)
            val picture = pdf.picture(index)
            try {
                PageLayout(reader.readLines(picture).ifEmpty { written })
            } finally {
                picture.recycle()
            }
        }
    }

    override fun close() {
        // Only if it was used
        if (readerHolder.isInitialized()) reader.close()
    }
}
