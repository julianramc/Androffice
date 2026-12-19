package lib.pdftools

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PdfBuilderTest {

    @get:Rule
    val folder = TemporaryFolder()

    // Its pages are told apart by their widths
    private fun pdf(vararg widths: Int, change: (PDDocument) -> Unit = {}): File = folder.newFile().also { file ->
        PDDocument().use { document ->
            widths.forEach { document.addPage(PDPage(PDRectangle(it.toFloat(), 100f))) }
            change(document)
            document.save(file)
        }
    }

    private fun widths(file: File) = PDDocument.load(file).use { document -> document.pages.map { it.mediaBox.width.toInt() } }

    @Test
    fun `files are joined in order`() {
        val target = File(folder.root, "out.pdf")
        PdfBuilder.build(listOf(PdfSource.Pages(pdf(30, 40), setOf(1, 2)), PdfSource.Pages(pdf(10), setOf(1))), target, folder.root)
        assertEquals(listOf(30, 40, 10), widths(target))
    }

    @Test
    fun `only the chosen pages are taken`() {
        val target = File(folder.root, "out.pdf")
        PdfBuilder.build(listOf(PdfSource.Pages(pdf(10, 20, 30, 40), setOf(2, 4))), target, folder.root)
        assertEquals(listOf(20, 40), widths(target))
    }

    @Test
    fun `pages are counted`() = assertEquals(3, PdfBuilder.pageCount(pdf(10, 20, 30), folder.root))

    @Test
    fun `a PDF with a password can't be used`() {
        val file = pdf(10) { it.protect(StandardProtectionPolicy("owner", "user", AccessPermission())) }
        assertThrows(ProtectedPdfException::class.java) { PdfBuilder.pageCount(file, folder.root) }
    }
}
