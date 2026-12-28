package lib.ocr.engine

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import lib.ocr.text.OcrLine
import lib.ocr.text.PageLines

/** The lines of text a PDF's page has and where they are, as if they were read from its picture. */
internal object PdfLines {

    /** [page]: from 1. */
    fun of(document: PDDocument, page: Int): List<OcrLine> = Stripper().run {
        startPage = page
        endPage = page
        getText(document)
        found.lines()
    }

    private class Stripper : PDFTextStripper() {

        val found = PageLines()

        override fun writeString(text: String, textPositions: List<TextPosition>) {
            val letters = textPositions.filter { it.unicode.isNotBlank() }
            found.word(text, letters.map { PageLines.Letter(it.xDirAdj, it.yDirAdj, it.widthDirAdj, it.fontSizeInPt) })
            super.writeString(text, textPositions)
        }

        override fun writeLineSeparator() {
            found.endLine()
            super.writeLineSeparator()
        }
    }
}
