package lib.ocr.office

import lib.ocr.text.ScanBlock

/** A Word document (docx) of what pages have: titles, paragraphs, lists and tables, each page on a new one. */
object ScanDocx {

    private const val MAIN = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private const val PAGE_BREAK = "<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>"

    // A letter sheet with an inch around, in twentieths of a point
    private const val SECTION = """<w:sectPr><w:pgSz w:w="12240" w:h="15840"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440" w:header="708" w:footer="708" w:gutter="0"/></w:sectPr>"""
    private const val TEXT_WIDTH = 9360
    // A column is as wide as its longest text asks for, from and to these letters
    private const val LEAST_LETTERS = 5
    private const val MOST_LETTERS = 40

    private val STYLES = """<w:styles xmlns:w="$MAIN"><w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:eastAsia="Calibri" w:cs="Calibri"/><w:sz w:val="22"/><w:szCs w:val="22"/></w:rPr></w:rPrDefault>""" +
        """<w:pPrDefault><w:pPr><w:spacing w:after="120" w:line="264" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults>""" +
        """<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/></w:style>""" +
        heading(1, 36) + heading(2, 28) +
        """<w:style w:type="paragraph" w:styleId="ListParagraph"><w:name w:val="List Paragraph"/><w:basedOn w:val="Normal"/><w:qFormat/><w:pPr><w:ind w:left="720"/><w:contextualSpacing/></w:pPr></w:style>""" +
        """<w:style w:type="table" w:default="1" w:styleId="TableNormal"><w:name w:val="Normal Table"/><w:tblPr><w:tblInd w:w="0" w:type="dxa"/><w:tblCellMar><w:top w:w="0" w:type="dxa"/><w:left w:w="108" w:type="dxa"/><w:bottom w:w="0" w:type="dxa"/><w:right w:w="108" w:type="dxa"/></w:tblCellMar></w:tblPr></w:style>""" +
        "</w:styles>"

    private const val NUMBERING = """<w:numbering xmlns:w="$MAIN"><w:abstractNum w:abstractNumId="0"><w:multiLevelType w:val="hybridMultilevel"/><w:lvl w:ilvl="0"><w:start w:val="1"/><w:numFmt w:val="bullet"/><w:lvlText w:val="•"/><w:lvlJc w:val="left"/>""" +
        """<w:pPr><w:ind w:left="720" w:hanging="360"/></w:pPr></w:lvl></w:abstractNum><w:num w:numId="1"><w:abstractNumId w:val="0"/></w:num></w:numbering>"""

    private val BORDERS = listOf("top", "left", "bottom", "right", "insideH", "insideV").joinToString("") { """<w:$it w:val="single" w:sz="4" w:space="0" w:color="auto"/>""" }

    private fun heading(level: Int, size: Int) = """<w:style w:type="paragraph" w:styleId="Heading$level"><w:name w:val="heading $level"/><w:basedOn w:val="Normal"/><w:next w:val="Normal"/><w:qFormat/>""" +
        """<w:pPr><w:keepNext/><w:spacing w:before="240" w:after="120"/><w:outlineLvl w:val="${level - 1}"/></w:pPr><w:rPr><w:b/><w:sz w:val="$size"/><w:szCs w:val="$size"/></w:rPr></w:style>"""

    fun write(pages: List<List<ScanBlock>>): ByteArray {
        val body = StringBuilder()
        pages.filter { it.isNotEmpty() }.forEachIndexed { index, blocks ->
            blocks.forEachIndexed { place, block ->
                val startsPage = index > 0 && place == 0
                when (block) {
                    is ScanBlock.Paragraph -> body.append(paragraph(block.text, if (block.level > 0) "<w:pStyle w:val=\"Heading${block.level}\"/>" else "", startsPage))
                    is ScanBlock.Item -> body.append(paragraph(block.text, "<w:pStyle w:val=\"ListParagraph\"/>", startsPage, "<w:numPr><w:ilvl w:val=\"0\"/><w:numId w:val=\"1\"/></w:numPr>"))
                    is ScanBlock.Table -> {
                        if (startsPage) body.append(PAGE_BREAK)
                        body.append(table(block.rows)).append("<w:p/>")
                    }
                }
            }
        }
        if (body.isEmpty()) body.append("<w:p/>")
        return Parts.zip(listOf(
            "[Content_Types].xml" to Parts.contentTypes(listOf(
                "word/document.xml" to "wordprocessingml.document.main", "word/styles.xml" to "wordprocessingml.styles", "word/numbering.xml" to "wordprocessingml.numbering"
            )),
            "_rels/.rels" to Parts.relationships(listOf("officeDocument" to "word/document.xml")),
            "word/document.xml" to """<w:document xmlns:w="$MAIN"><w:body>$body$SECTION</w:body></w:document>""",
            "word/styles.xml" to STYLES,
            "word/numbering.xml" to NUMBERING,
            "word/_rels/document.xml.rels" to Parts.relationships(listOf("styles" to "styles.xml", "numbering" to "numbering.xml"))
        ))
    }

    private fun paragraph(text: String, style: String = "", startsPage: Boolean = false, list: String = "", bold: Boolean = false): String {
        val look = style + (if (startsPage) "<w:pageBreakBefore/>" else "") + list
        return "<w:p>${if (look.isEmpty()) "" else "<w:pPr>$look</w:pPr>"}${run(text, bold)}</w:p>"
    }

    // Tabs as Word's
    private fun run(text: String, bold: Boolean): String {
        if (text.isEmpty()) return ""
        val parts = text.split('\t').joinToString("<w:tab/>") { part -> if (part.isEmpty()) "" else "<w:t xml:space=\"preserve\">${Parts.escape(part)}</w:t>" }
        return "<w:r>${if (bold) "<w:rPr><w:b/></w:rPr>" else ""}$parts</w:r>"
    }

    private fun table(rows: List<List<String>>): String {
        val letters = List(rows.maxOf { it.size }) { column -> rows.maxOf { it.getOrElse(column) { "" }.length }.coerceIn(LEAST_LETTERS, MOST_LETTERS) }
        val widths = letters.map { TEXT_WIDTH * it / letters.sum() }
        val hasNames = Parts.hasNames(rows)
        val cells = rows.mapIndexed { index, row ->
            "<w:tr>" + widths.mapIndexed { column, width ->
                """<w:tc><w:tcPr><w:tcW w:w="$width" w:type="dxa"/></w:tcPr>${paragraph(row.getOrElse(column) { "" }, bold = hasNames && index == 0)}</w:tc>"""
            }.joinToString("") + "</w:tr>"
        }.joinToString("")
        return """<w:tbl><w:tblPr><w:tblW w:w="$TEXT_WIDTH" w:type="dxa"/><w:tblBorders>$BORDERS</w:tblBorders></w:tblPr><w:tblGrid>""" +
            widths.joinToString("") { """<w:gridCol w:w="$it"/>""" } + "</w:tblGrid>$cells</w:tbl>"
    }
}
