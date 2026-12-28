package lib.pdftools.clean

import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDMetadata
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationTextMarkup
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.PDSignature
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDSignatureField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PdfCleanerTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val target get() = File(folder.root, "out.pdf")

    private fun pdf(): File = folder.newFile().also { file ->
        PDDocument().use { document ->
            val page = PDPage()
            document.addPage(page)
            document.documentInformation.author = "Ana Ruiz"
            document.documentInformation.title = "Secret plan"
            document.documentCatalog.metadata = PDMetadata(document, "<x>Ana Ruiz</x>".byteInputStream())
            page.annotations = listOf(
                PDAnnotationText().apply { titlePopup = "Ana Ruiz"; contents = "Check it"; rectangle = PDRectangle(10f, 10f) },
                PDAnnotationTextMarkup(PDAnnotationTextMarkup.SUB_TYPE_HIGHLIGHT).apply { titlePopup = "Ana Ruiz"; contents = "Why?"; rectangle = PDRectangle(10f, 10f) },
                PDAnnotationLink().apply { rectangle = PDRectangle(10f, 10f) }
            )
            document.save(file)
        }
    }

    @Test
    fun `who made it and with what isn't in the copy`() {
        assertTrue(PdfCleaner.clean(pdf(), target, comments = false, temporary = folder.root))
        PDDocument.load(target).use {
            assertNull(it.documentInformation.author)
            assertNull(it.documentInformation.title)
            assertNull(it.documentCatalog.metadata)
            // Comments stay, without the name of who wrote them
            assertEquals(3, it.getPage(0).annotations.size)
            assertNull(it.getPage(0).annotations.first().cosObject.getString(COSName.T))
            assertEquals("Check it", it.getPage(0).annotations.first().contents)
        }
        assertFalse("Ana Ruiz" in target.readText(Charsets.ISO_8859_1))
    }

    @Test
    fun `comments go, and highlights stay without what was said about them`() {
        assertTrue(PdfCleaner.clean(pdf(), target, comments = true, temporary = folder.root))
        PDDocument.load(target).use {
            val left = it.getPage(0).annotations
            assertEquals(listOf("Highlight", "Link"), left.map { annotation -> annotation.subtype })
            assertNull(left.first().contents)
        }
    }

    @Test
    fun `a signed PDF is left alone, as it would lose its signature`() {
        val signed = pdf()
        // The signature is in a field of its form
        PDDocument.load(signed).use { document ->
            val form = PDAcroForm(document)
            document.documentCatalog.acroForm = form
            val field = PDSignatureField(form)
            field.cosObject.setItem(COSName.V, PDSignature().apply { name = "Ana" }.cosObject)
            form.fields = form.fields + field
            document.save(signed)
        }
        assertFalse(PdfCleaner.clean(signed, target, comments = true, temporary = folder.root))
        assertFalse(target.exists())
    }
}
