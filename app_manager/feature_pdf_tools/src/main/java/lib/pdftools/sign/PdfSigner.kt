package lib.pdftools.sign

import android.graphics.Bitmap
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.util.Matrix
import lib.pdftools.ProtectedPdfException
import java.io.File
import java.util.Calendar

/** A signature on a page (from 0). */
data class SignedPage(val page: Int, val box: SignatureBox)

/** What a PDF has before it's signed: its pages, its signatures with certificates, and whether they let it be signed again. */
internal class SignablePdf(val frames: List<PageFrame>, val signatures: List<FoundSignature>, val isLocked: Boolean)

/**
 * Signs a PDF: with a picture of the user's signature on its pages, as on paper, and with a
 * certificate if they have one ([CertificateSigner]).
 */
internal object PdfSigner {

    fun read(file: File, temporary: File): SignablePdf = open(file, temporary).use { document ->
        val frames = document.pages.map { page ->
            val crop = page.cropBox
            PageFrame(crop.lowerLeftX, crop.lowerLeftY, crop.width, crop.height, page.rotation)
        }
        SignablePdf(frames, SignatureCheck.of(document, file), CertificateSigner.isLocked(document))
    }

    /**
     * With the [certificate], which is seen in the last of the [pages] (nowhere, if there are none)
     * as the drawn [signature], if there is one, and the [lines]. The others are only drawn.
     */
    fun certify(
        source: File, target: File, signature: Bitmap?, pages: List<SignedPage>, certificate: SigningCertificate, lines: List<String>, date: Calendar, temporary: File
    ) {
        val drawn = pages.dropLast(1)
        val start = if (drawn.isEmpty() || signature == null) source else File(temporary, "drawn.pdf").also { sign(source, it, signature, drawn, temporary) }
        try {
            open(start, temporary).use { document ->
                val look = pages.lastOrNull()?.let { CertificateSigner.Look(it.page, it.box, signature, lines) }
                CertificateSigner.sign(document, target, certificate, look, reason = null, date)
            }
        } finally {
            if (start !== source) start.delete()
        }
    }

    fun sign(source: File, target: File, signature: Bitmap, pages: List<SignedPage>, temporary: File) {
        open(source, temporary).use { document ->
            // Transparent where there's no ink
            val picture = LosslessFactory.createFromImage(document, signature)
            for ((index, box) in pages) {
                val page = document.getPage(index)
                val crop = page.cropBox
                val place = box.placement(PageFrame(crop.lowerLeftX, crop.lowerLeftY, crop.width, crop.height, page.rotation))
                PDPageContentStream(document, page, PDPageContentStream.AppendMode.APPEND, true, true).use {
                    it.drawImage(picture, Matrix(place.a, place.b, place.c, place.d, place.e, place.f))
                }
            }
            document.save(target)
        }
    }

    // A PDF with a password is unlocked first, with "Remove password"
    private fun open(file: File, temporary: File): PDDocument {
        val document = try {
            PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly().setTempDir(temporary))
        } catch (_: InvalidPasswordException) {
            throw ProtectedPdfException()
        }
        if (document.isEncrypted) {
            document.close()
            throw ProtectedPdfException()
        }
        return document
    }
}
