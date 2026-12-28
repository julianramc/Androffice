package lib.ocr.office

import lib.ocr.text.ScanBlock

/** An Excel workbook (xlsx) of the tables read from pages, each on a sheet, with their numbers as numbers. */
object ScanXlsx {

    private const val MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val FIRST_FORMAT = 164
    private const val BOLD = 1
    private const val LEAST_WIDTH = 8
    private const val MOST_WIDTH = 60

    /** [decimal]: the character for decimals in the user's language, where a table doesn't tell its own. */
    fun write(tables: List<ScanBlock.Table>, decimal: Char, sheetName: (Int) -> String): ByteArray {
        val texts = LinkedHashMap<String, Int>()
        val formats = LinkedHashMap<String, Int>()
        val sheets = tables.map { sheet(it.rows, decimal, texts, formats) }
        val names = sheets.indices.map { "xl/worksheets/sheet${it + 1}.xml" }
        return Parts.zip(
            listOf(
                "[Content_Types].xml" to Parts.contentTypes(
                    listOf("xl/workbook.xml" to "spreadsheetml.sheet.main") + names.map { it to "spreadsheetml.worksheet" } +
                        listOf("xl/styles.xml" to "spreadsheetml.styles", "xl/sharedStrings.xml" to "spreadsheetml.sharedStrings")
                ),
                "_rels/.rels" to Parts.relationships(listOf("officeDocument" to "xl/workbook.xml")),
                "xl/workbook.xml" to """<workbook xmlns="$MAIN" xmlns:r="${Parts.RELATIONSHIPS}"><sheets>""" + sheets.indices.joinToString("") {
                    """<sheet name="${Parts.escape(sheetName(it + 1))}" sheetId="${it + 1}" r:id="rId${it + 1}"/>"""
                } + "</sheets></workbook>",
                "xl/_rels/workbook.xml.rels" to Parts.relationships(names.map { "worksheet" to it.removePrefix("xl/") } + listOf("styles" to "styles.xml", "sharedStrings" to "sharedStrings.xml")),
                "xl/styles.xml" to styles(formats.keys.toList()),
                "xl/sharedStrings.xml" to """<sst xmlns="$MAIN" uniqueCount="${texts.size}">""" + texts.keys.joinToString("") { """<si><t xml:space="preserve">${Parts.escape(it)}</t></si>""" } + "</sst>"
            ) + names.zip(sheets)
        )
    }

    /** "A" for 0, "AA" for 26. */
    internal fun column(index: Int): String = (if (index >= 26) column(index / 26 - 1) else "") + ('A' + index % 26)

    private fun sheet(rows: List<List<String>>, usual: Char, texts: MutableMap<String, Int>, formats: MutableMap<String, Int>): String {
        val decimal = CellValues.decimal(rows.flatten(), usual)
        val hasNames = Parts.hasNames(rows)
        val widths = List(rows.maxOf { it.size }) { column -> (rows.maxOf { it.getOrElse(column) { "" }.length } + 2).coerceIn(LEAST_WIDTH, MOST_WIDTH) }
        return """<worksheet xmlns="$MAIN"><cols>""" + widths.mapIndexed { index, width -> """<col min="${index + 1}" max="${index + 1}" width="$width" customWidth="1"/>""" }.joinToString("") +
            "</cols><sheetData>" + rows.mapIndexed { row, cells ->
                """<row r="${row + 1}">""" + cells.mapIndexedNotNull { index, text ->
                    val name = column(index) + (row + 1)
                    val value = CellValues.of(text, decimal)
                    when {
                        text.isBlank() -> null
                        value == null -> """<c r="$name"${if (hasNames && row == 0) " s=\"$BOLD\"" else ""} t="s"><v>${texts.getOrPut(text) { texts.size }}</v></c>"""
                        value.format == null -> """<c r="$name"><v>${value.number}</v></c>"""
                        else -> """<c r="$name" s="${formats.getOrPut(value.format) { formats.size } + BOLD + 1}"><v>${value.number}</v></c>"""
                    }
                }.joinToString("") + "</row>"
            }.joinToString("") + "</sheetData></worksheet>"
    }

    // The usual look, the names of the columns in bold and then one for each way of showing numbers
    private fun styles(formats: List<String>) = """<styleSheet xmlns="$MAIN">""" +
        (if (formats.isEmpty()) "" else """<numFmts count="${formats.size}">""" + formats.mapIndexed { index, format -> """<numFmt numFmtId="${FIRST_FORMAT + index}" formatCode="${Parts.escape(format)}"/>""" }.joinToString("") + "</numFmts>") +
        """<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>""" +
        """<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>""" +
        """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
        """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
        """<cellXfs count="${formats.size + 2}"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>""" +
        formats.indices.joinToString("") { """<xf numFmtId="${FIRST_FORMAT + it}" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" } +
        """</cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""
}
