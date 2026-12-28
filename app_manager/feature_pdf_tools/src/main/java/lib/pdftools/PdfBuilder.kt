package lib.pdftools

import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.util.Matrix
import lib.pdftools.unlock.PdfUnlocker
import lib.pdftools.unlock.UnlockResult
import java.io.File
import java.io.IOException

internal sealed interface PdfSource {
    /** The [pages] (from 1) of the PDF [file], each turned to the right by its degrees in [turns]. */
    class Pages(val file: File, val pages: Set<Int>, val turns: Map<Int, Int> = emptyMap()) : PdfSource
    /** A picture on a page of its own, turned to the right by [turn] degrees. */
    class Picture(val file: File, val turn: Int = 0) : PdfSource
}

internal class ProtectedPdfException : IOException()

/** Makes a PDF of others, some of their pages, and pictures. Its temporary files go to a folder. */
internal object PdfBuilder {

    fun pageCount(file: File, temporary: File): Int = open(file, temporary).use { it.numberOfPages }

    /** What keeps the pages of the PDF from being used, if anything does. */
    fun lock(file: File, temporary: File): Lock? = try {
        open(file, temporary).close()
        null
    } catch (_: ProtectedPdfException) {
        if (PdfUnlocker.opensWithoutPassword(file, temporary)) Lock.AUTHOR else Lock.PASSWORD
    }

    /**
     * Leaves in the [file] a copy that opens without the [password] the user knows, or tells why it
     * can't. The limits its author set still count (see [PdfUnlocker]): if they don't let its pages be
     * used, that copy is left in [apart] and the file stays as it is, for the author's password.
     */
    fun unlock(file: File, password: String, temporary: File, apart: File? = null): Lock? {
        val copy = File(temporary, file.name + ".open")
        try {
            return when (PdfUnlocker.unlock(file, password, copy, temporary)) {
                UnlockResult.NOT_PROTECTED -> null
                UnlockResult.NEEDS_PASSWORD, UnlockResult.WRONG_PASSWORD -> Lock.WRONG
                UnlockResult.NEEDS_OWNER_PASSWORD -> Lock.AUTHOR
                UnlockResult.UNLOCKED, UnlockResult.UNLOCKED_KEEPING_RESTRICTIONS -> lock(copy, temporary).also {
                    if (it == null) copy.copyTo(file, overwrite = true) else apart?.let { target -> copy.copyTo(target, overwrite = true) }
                }
            }
        } finally {
            copy.delete()
        }
    }

    fun build(sources: List<PdfSource>, target: File, temporary: File, quality: Quality = Quality.BALANCED) {
        // Parts of them are only read when the new one is saved
        val opened = mutableListOf<PDDocument>()
        try {
            PDDocument(memory(temporary)).use { document ->
                for (source in sources) {
                    when (source) {
                        is PdfSource.Pages -> {
                            val other = open(source.file, temporary).also { opened += it }
                            other.pages.forEachIndexed { index, page -> source.turns[index + 1]?.let { page.rotation = (page.rotation + it) % 360 } }
                            for (index in other.numberOfPages - 1 downTo 0) {
                                if (index + 1 !in source.pages) other.removePage(index)
                            }
                            PdfPictures.shrink(other, quality)
                            // Keeps forms, links and bookmarks too
                            PDFMergerUtility().appendDocument(document, other)
                        }
                        is PdfSource.Picture -> addPicture(document, source, quality)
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

    private fun addPicture(document: PDDocument, source: PdfSource.Picture, quality: Quality) {
        val image = PdfPictures.of(document, source.file, quality)
        val place = PicturePlacement.of(image.width, image.height, PdfPictures.degrees(source.file) + source.turn)
        val page = PDPage(PDRectangle(place.paperWidth, place.paperHeight))
        document.addPage(page)
        PDPageContentStream(document, page).use {
            it.drawImage(image, Matrix(place.a, place.b, place.c, place.d, place.e, place.f))
        }
    }
}
