package lib.ocr.engine

import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.util.Matrix
import lib.ocr.scan.TextLayer
import lib.ocr.scan.WinAnsi
import lib.ocr.text.OcrLine
import java.io.File

/**
 * A PDF of scanned pages: each page is its picture, with the text read from it written
 * invisibly over its words, so the PDF can be searched and its text copied.
 */
internal object ScanPdf {

    /** A page: its picture (JPEG, [width] x [height] pixels) and the lines read from it. */
    class Page(val picture: File, val width: Int, val height: Int, val lines: List<OcrLine>)

    fun write(pages: List<Page>, target: File, temporary: File) {
        PDDocument(MemoryUsageSetting.setupTempFileOnly().setTempDir(temporary)).use { document ->
            val font = PDType1Font.HELVETICA
            for (page in pages) {
                val (width, height) = TextLayer.pageSize(page.width, page.height)
                val pdfPage = PDPage(PDRectangle(width, height))
                document.addPage(pdfPage)
                val picture = page.picture.inputStream().use { JPEGFactory.createFromStream(document, it) }
                PDPageContentStream(document, pdfPage).use { content ->
                    content.drawImage(picture, 0f, 0f, width, height)
                    if (page.lines.isNotEmpty()) {
                        content.beginText()
                        content.setRenderingMode(RenderingMode.NEITHER)
                        for (line in page.lines) {
                            val place = TextLayer.place(line.box, page.width, page.height, width, height) ?: continue
                            val text = WinAnsi.clean(line.text).trim()
                            if (text.isEmpty()) continue
                            val textWidth = font.getStringWidth(text) / 1000f * place.fontSize
                            content.setFont(font, place.fontSize)
                            content.setHorizontalScaling(TextLayer.stretch(textWidth, place.width))
                            content.setTextMatrix(Matrix.getTranslateInstance(place.x, place.baseline))
                            content.showText(text)
                        }
                        content.endText()
                    }
                }
            }
            document.save(target)
        }
    }
}
