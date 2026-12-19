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

/** A signature on a page (from 0). */
data class SignedPage(val page: Int, val box: SignatureBox)

/**
 * Puts a picture of the user's signature on pages of a PDF. It's a drawn signature, as on paper:
 * not a digital signature with a certificate.
 */
internal object PdfSigner {

    fun frames(file: File, temporary: File): List<PageFrame> = open(file, temporary).use { document ->
        document.pages.map { page ->
            val crop = page.cropBox
            PageFrame(crop.lowerLeftX, crop.lowerLeftY, crop.width, crop.height, page.rotation)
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
