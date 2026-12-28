package lib.pdftools

import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.util.Matrix
import lib.pdftools.unlock.PdfUnlocker
import lib.pdftools.unlock.UnlockResult
import java.io.File
import java.io.IOException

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

    /** The [pages] in their order; with a [password], the new PDF only opens with it (AES-256). */
    fun build(pages: List<PageSource>, target: File, temporary: File, quality: Quality = Quality.BALANCED, password: String = "") {
        // Parts of them are only read when the new one is saved
        val opened = mutableListOf<PDDocument>()
        try {
            PDDocument(memory(temporary)).use { document ->
                // Each file once, for its fonts and pictures to be there once, and then their pages in order
                val made = HashMap<PageSource, PDPage>()
                pages.filter { it.file != null && !it.isPicture }.groupBy { it.file!! }.forEach { (file, ofFile) ->
                    val other = open(file, temporary).also { opened += it }
                    val inFile = ofFile.sortedBy { it.page }
                    inFile.forEach { source -> other.getPage(source.page - 1).let { it.rotation = (it.rotation + source.turn) % 360 } }
                    val used = ofFile.mapTo(mutableSetOf()) { it.page }
                    for (index in other.numberOfPages - 1 downTo 0) if (index + 1 !in used) other.removePage(index)
                    PdfPictures.shrink(other, quality)
                    val before = document.numberOfPages
                    // Keeps forms, links and bookmarks too
                    PDFMergerUtility().appendDocument(document, other)
                    inFile.forEachIndexed { index, source -> made[source] = document.getPage(before + index) }
                }
                pages.filter { it.isPicture }.forEach { made[it] = addPicture(document, it, quality) }
                pages.forEachIndexed { index, source ->
                    if (source.file == null) made[source] = blank(made, pages, index).also(document::addPage)
                }
                order(document, pages.map(made::getValue))
                if (password.isNotEmpty()) document.protect(
                    StandardProtectionPolicy(password, password, AccessPermission()).apply {
                        encryptionKeyLength = 256
                        isPreferAES = true
                    }
                )
                document.save(target)
            }
        } finally {
            opened.forEach { runCatching { it.close() } }
        }
    }

    // As large as the page before it, or the one after
    private fun blank(made: Map<PageSource, PDPage>, pages: List<PageSource>, index: Int): PDPage {
        val near = pages.take(index).asReversed().firstNotNullOfOrNull { made[it] } ?: pages.drop(index).firstNotNullOfOrNull { made[it] }
        val size = near?.cropBox ?: PDRectangle.A4
        val lies = near != null && near.rotation % 180 != 0
        return PDPage(if (lies) PDRectangle(size.height, size.width) else PDRectangle(size.width, size.height))
    }

    // The same pages, so what links to them still does
    private fun order(document: PDDocument, wanted: List<PDPage>) {
        if (document.pages.toList() == wanted) return
        wanted.forEach(document.pages::remove)
        wanted.forEach(document.pages::add)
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

    private fun addPicture(document: PDDocument, source: PageSource, quality: Quality): PDPage {
        val file = source.file!!
        val image = PdfPictures.of(document, file, quality)
        val place = PicturePlacement.of(image.width, image.height, PdfPictures.degrees(file) + source.turn)
        val page = PDPage(PDRectangle(place.paperWidth, place.paperHeight))
        document.addPage(page)
        PDPageContentStream(document, page).use {
            it.drawImage(image, Matrix(place.a, place.b, place.c, place.d, place.e, place.f))
        }
        return page
    }
}
