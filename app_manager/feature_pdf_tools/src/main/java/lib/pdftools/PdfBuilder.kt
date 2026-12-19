package lib.pdftools

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import java.io.File
import java.io.IOException

internal sealed interface PdfSource {
    /** The [pages] (from 1) of the PDF [file]. */
    class Pages(val file: File, val pages: Set<Int>) : PdfSource
    /** A picture on a page of its own. */
    class Picture(val file: File) : PdfSource
}

internal class ProtectedPdfException : IOException()

/** Makes a PDF of others, some of their pages, and pictures. Its temporary files go to a folder. */
internal object PdfBuilder {

    // A4 at 200 dpi: sharp in print
    private const val MAX_PICTURE_PIXELS = 2340
    private const val PICTURE_QUALITY = 0.85f
    private const val MARGIN = 24f

    fun pageCount(file: File, temporary: File): Int = open(file, temporary).use { it.numberOfPages }

    fun build(sources: List<PdfSource>, target: File, temporary: File) {
        // Parts of them are only read when the new one is saved
        val opened = mutableListOf<PDDocument>()
        try {
            PDDocument(memory(temporary)).use { document ->
                for (source in sources) {
                    when (source) {
                        is PdfSource.Pages -> {
                            val other = open(source.file, temporary).also { opened += it }
                            for (index in other.numberOfPages - 1 downTo 0) {
                                if (index + 1 !in source.pages) other.removePage(index)
                            }
                            // Keeps forms, links and bookmarks too
                            PDFMergerUtility().appendDocument(document, other)
                        }
                        is PdfSource.Picture -> addPicture(document, source.file)
                    }
                }
                document.save(target)
            }
        } finally {
            opened.forEach { runCatching { it.close() } }
        }
    }

    // In files where they're large, rather than in memory
    private fun memory(temporary: File) = MemoryUsageSetting.setupTempFileOnly().setTempDir(temporary)

    private fun open(file: File, temporary: File): PDDocument {
        val document = try {
            PDDocument.load(file, memory(temporary))
        } catch (_: InvalidPasswordException) {
            throw ProtectedPdfException()
        }
        // Opens without a password, but its author doesn't let it be taken apart
        if (document.isEncrypted && !document.currentAccessPermission.canAssembleDocument()) {
            document.close()
            throw ProtectedPdfException()
        }
        document.isAllSecurityToBeRemoved = true
        return document
    }

    private fun addPicture(document: PDDocument, file: File) {
        val bitmap = readPicture(file) ?: throw IOException("Not a picture")
        try {
            val portrait = bitmap.height >= bitmap.width
            val paper = PDRectangle.A4.let { if (portrait) it else PDRectangle(it.height, it.width) }
            val page = PDPage(paper)
            document.addPage(page)
            val scale = minOf((paper.width - 2 * MARGIN) / bitmap.width, (paper.height - 2 * MARGIN) / bitmap.height)
            val width = bitmap.width * scale
            val height = bitmap.height * scale
            PDPageContentStream(document, page).use {
                it.drawImage(JPEGFactory.createFromImage(document, bitmap, PICTURE_QUALITY), (paper.width - width) / 2, (paper.height - height) / 2, width, height)
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun readPicture(file: File): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        val longest = maxOf(options.outWidth, options.outHeight)
        if (longest <= 0) return null
        options.inJustDecodeBounds = false
        options.inSampleSize = Integer.highestOneBit(maxOf(1, longest / MAX_PICTURE_PIXELS))
        val bitmap = BitmapFactory.decodeFile(file.path, options) ?: return null
        // Cameras save how the phone was held
        val degrees = runCatching {
            when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        if (degrees == 0f) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true)
            .also { bitmap.recycle() }
    }
}
