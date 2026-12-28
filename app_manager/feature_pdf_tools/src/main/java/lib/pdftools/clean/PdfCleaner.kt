package lib.pdftools.clean

import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation
import java.io.File

/**
 * Saves a copy of a PDF without what tells who made it, when and with what, nor older versions of
 * it, which PDFs changed by other apps can keep; and without its comments if that's asked for.
 */
internal object PdfCleaner {

    // Annotations that are only what someone said, with their boxes
    private val COMMENTS = setOf("Text", "Popup", "Caret", "FileAttachment", "Sound")

    // Of an annotation: its author, dates and names. And of what others say to it
    private val OF_AUTHORS = listOf("T", "M", "CreationDate", "NM").map(COSName::getPDFName)
    private val OF_COMMENTS = listOf("Contents", "RC", "Popup", "IRT", "Subj").map(COSName::getPDFName)
    private val OF_APPS = listOf("PieceInfo", "LastModified", "Metadata").map(COSName::getPDFName)

    /** False for a signed PDF, whose signature wouldn't be valid any more. */
    fun clean(source: File, target: File, comments: Boolean, temporary: File): Boolean =
        PDDocument.load(source, MemoryUsageSetting.setupTempFileOnly().setTempDir(temporary)).use { document ->
            if (document.signatureDictionaries.isNotEmpty()) return false
            document.documentInformation = PDDocumentInformation()
            forget(document.documentCatalog.cosObject, OF_APPS)
            for (page in document.pages) {
                forget(page.cosObject, OF_APPS)
                val annotations = page.annotations
                if (annotations.isEmpty()) continue
                val left = if (comments) annotations.filterNot(::isComment) else annotations
                left.forEach { annotation ->
                    // A field's name is also T
                    if (annotation.subtype != "Widget") {
                        forget(annotation.cosObject, OF_AUTHORS)
                        // A text box shows what it says
                        if (comments && annotation.subtype != "FreeText") forget(annotation.cosObject, OF_COMMENTS)
                    }
                }
                page.annotations = left
            }
            // The whole file is written again: what was only in it for older versions stays out
            document.save(target)
            true
        }

    /**
     * Writes the PDF of [file] again with only what its pages use now. Saving after a change adds
     * to a PDF, so the file still has what was there before: text that was redacted, for example.
     * As the file is another one then, earlier signatures aren't valid any more.
     */
    fun forget(file: File, password: String, temporary: File) {
        val written = File.createTempFile("forget", ".pdf", temporary)
        try {
            PDDocument.load(file, password, MemoryUsageSetting.setupTempFileOnly().setTempDir(temporary)).use { document ->
                // With its password again
                if (document.isEncrypted) document.protect(
                    StandardProtectionPolicy(password, password, document.currentAccessPermission).apply {
                        encryptionKeyLength = 256
                        isPreferAES = true
                    }
                )
                document.save(written)
            }
            written.inputStream().use { input -> file.outputStream().use { input.copyTo(it) } }
        } finally {
            written.delete()
        }
    }

    private fun isComment(annotation: PDAnnotation) = annotation.subtype in COMMENTS || annotation.cosObject.containsKey(COSName.getPDFName("IRT"))

    private fun forget(dictionary: COSDictionary, names: List<COSName>) = names.forEach(dictionary::removeItem)
}
