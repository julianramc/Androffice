package lib.pdftools

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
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
        val first = pdf(30, 40)
        PdfBuilder.build(listOf(PageSource(first, 1), PageSource(first, 2), PageSource(pdf(10), 1)), target, folder.root)
        assertEquals(listOf(30, 40, 10), widths(target))
    }

    @Test
    fun `only the chosen pages are taken`() {
        val target = File(folder.root, "out.pdf")
        val source = pdf(10, 20, 30, 40)
        PdfBuilder.build(listOf(PageSource(source, 2), PageSource(source, 4)), target, folder.root)
        assertEquals(listOf(20, 40), widths(target))
    }

    @Test
    fun `pages of several files go in any order`() {
        val target = File(folder.root, "out.pdf")
        val (first, second) = pdf(10, 20, 30) to pdf(40, 50)
        val pages = listOf(first to 3, second to 2, first to 1, second to 1, first to 2).map { (file, page) -> PageSource(file, page) }
        PdfBuilder.build(pages, target, folder.root)
        assertEquals(listOf(30, 50, 10, 40, 20), widths(target))
    }

    @Test
    fun `a link still goes to its page after they change places`() {
        val source = pdf(10, 20, 30) { document ->
            val link = PDAnnotationLink().apply { destination = PDPageFitDestination().also { it.page = document.getPage(2) } }
            document.getPage(0).annotations = listOf(link)
        }
        val target = File(folder.root, "out.pdf")
        PdfBuilder.build(listOf(3, 2, 1).map { PageSource(source, it) }, target, folder.root)
        PDDocument.load(target).use { document ->
            val link = document.getPage(2).annotations.single() as PDAnnotationLink
            assertEquals(0, (link.destination as PDPageFitDestination).retrievePageNumber())
        }
    }

    @Test
    fun `a blank page is as large as the one before it`() {
        val target = File(folder.root, "out.pdf")
        val source = pdf(10, 20)
        PdfBuilder.build(listOf(PageSource(null, 0), PageSource(source, 1), PageSource(source, 2, turn = 90), PageSource(null, 0)), target, folder.root)
        // The last one lies as the page before it
        assertEquals(listOf(10, 10, 20, 100), widths(target))
    }

    @Test
    fun `the new one opens with its password only`() {
        val target = File(folder.root, "out.pdf")
        PdfBuilder.build(listOf(PageSource(pdf(10), 1)), target, folder.root, password = "clave ñ 9")
        assertThrows(InvalidPasswordException::class.java) { PDDocument.load(target) }
        PDDocument.load(target, "clave ñ 9").use { document ->
            assertEquals(256, document.encryption.length)
            assertEquals(5, document.encryption.version)
            assertEquals(1, document.numberOfPages)
        }
    }

    @Test
    fun `pages are counted`() = assertEquals(3, PdfBuilder.pageCount(pdf(10, 20, 30), folder.root))

    @Test
    fun `a PDF with a password can't be used`() {
        val file = pdf(10) { it.protect(StandardProtectionPolicy("owner", "user", AccessPermission())) }
        assertThrows(ProtectedPdfException::class.java) { PdfBuilder.pageCount(file, folder.root) }
    }

    private fun turns(file: File) = PDDocument.load(file).use { document -> document.pages.map { it.rotation } }

    @Test
    fun `pages are turned, on top of how they were`() {
        val source = pdf(10, 20, 30) { it.getPage(1).rotation = 270 }
        val target = File(folder.root, "out.pdf")
        PdfBuilder.build(listOf(PageSource(source, 1, 90), PageSource(source, 2, 180), PageSource(source, 3)), target, folder.root)
        assertEquals(listOf(90, 90, 0), turns(target))
    }

    // The smallest JPEG there is for a reader that only looks at its marks: 40 wide, 20 high, gray
    private val jpeg = intArrayOf(
        0xFF, 0xD8, 0xFF, 0xE1, 0, 6, 1, 2, 3, 4, 0xFF, 0xC0, 0, 11, 8, 0, 20, 0, 40, 1, 1, 0x11, 0, 0xFF, 0xDA, 0, 8, 1, 1, 0, 0, 63, 0, 5, 0xFF, 0xD9
    ).map { it.toByte() }.toByteArray()

    @Test
    fun `a photo goes in as it is, without its data`() {
        val target = File(folder.root, "out.pdf")
        val photo = folder.newFile().apply { writeBytes(jpeg) }
        PdfBuilder.build(listOf(PageSource(photo, 1, 90, isPicture = true)), target, folder.root, Quality.ORIGINAL)
        PDDocument.load(target).use { document ->
            val page = document.getPage(0)
            // Turned, it stands
            assertEquals(true, page.mediaBox.height > page.mediaBox.width)
            val image = page.resources.getXObject(page.resources.xObjectNames.first()) as PDImageXObject
            assertEquals(40 to 20, image.width to image.height)
            assertEquals("DeviceGray", image.colorSpace.name)
            assertEquals(jpeg.size - 8, image.cosObject.createRawInputStream().use { it.readBytes().size })
        }
    }

    // With a password

    private fun locked(assemble: Boolean = true) = pdf(10, 20) {
        val limits = AccessPermission().apply { setCanAssembleDocument(assemble); setCanModify(assemble) }
        it.protect(StandardProtectionPolicy("author", "abc", limits).apply { encryptionKeyLength = 128 })
    }

    @Test
    fun `it tells which password is missing`() {
        assertEquals(Lock.PASSWORD, PdfBuilder.lock(locked(), folder.root))
        val limited = pdf(10) {
            val limits = AccessPermission().apply { setCanAssembleDocument(false); setCanModify(false) }
            it.protect(StandardProtectionPolicy("author", "", limits).apply { encryptionKeyLength = 128 })
        }
        assertEquals(Lock.AUTHOR, PdfBuilder.lock(limited, folder.root))
    }

    @Test
    fun `with its password it's used as any other`() {
        val file = locked()
        assertEquals(Lock.WRONG, PdfBuilder.unlock(file, "zzz", folder.root))
        assertEquals(null, PdfBuilder.unlock(file, "abc", folder.root))
        assertEquals(2, PdfBuilder.pageCount(file, folder.root))
        val target = File(folder.root, "out.pdf")
        PdfBuilder.build(listOf(PageSource(file, 2)), target, folder.root)
        assertEquals(listOf(20), widths(target))
    }

    @Test
    fun `what its author doesn't allow needs the author's password`() {
        val file = locked(assemble = false)
        val apart = File(folder.root, "apart.pdf")
        assertEquals(Lock.AUTHOR, PdfBuilder.unlock(file, "abc", folder.root, apart))
        // The file is still the one of before, and the copy opens without a password
        assertEquals(Lock.PASSWORD, PdfBuilder.lock(file, folder.root))
        assertEquals(Lock.AUTHOR, PdfBuilder.lock(apart, folder.root))
        assertEquals(null, PdfBuilder.unlock(file, "author", folder.root))
        assertEquals(2, PdfBuilder.pageCount(file, folder.root))
    }
}
