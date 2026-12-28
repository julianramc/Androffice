package lib.ocr.office

import lib.ocr.text.ScanBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanXlsxTest {

    private val table = ScanBlock.Table(listOf(listOf("Item", "Price"), listOf("Pens", "$ 1.250,50"), listOf("Paper", "20")))

    @Test
    fun `each table has its sheet`() {
        val parts = parts(ScanXlsx.write(listOf(table, table), ',') { "Table $it" })
        parts.values.forEach(::xml)
        assertTrue("xl/worksheets/sheet1.xml" in parts && "xl/worksheets/sheet2.xml" in parts)
        assertTrue(parts.getValue("xl/workbook.xml").contains("""<sheet name="Table 1" sheetId="1" r:id="rId1"/><sheet name="Table 2" sheetId="2" r:id="rId2"/>"""))
        assertTrue(parts.getValue("[Content_Types].xml").contains("/xl/worksheets/sheet2.xml"))
    }

    @Test
    fun `numbers are numbers and text is text`() {
        val parts = parts(ScanXlsx.write(listOf(table), ',') { "Table $it" })
        val sheet = parts.getValue("xl/worksheets/sheet1.xml")
        assertTrue(sheet.contains(Regex("""<c r="B2" s="\d+"><v>1250\.50</v></c>""")))
        assertTrue(sheet.contains("""<c r="B3"><v>20</v></c>"""))
        assertTrue(sheet.contains("""<c r="A2" t="s"><v>2</v></c>"""))
        // The names of the columns in bold
        assertTrue(sheet.contains("""<c r="A1" s="1" t="s"><v>0</v></c>"""))
        assertTrue(parts.getValue("xl/styles.xml").contains("&quot;$&quot;"))
    }

    @Test
    fun `columns have their letters`() {
        assertEquals(listOf("A", "Z", "AA", "AB", "BA"), listOf(0, 25, 26, 27, 52).map(ScanXlsx::column))
    }

    private fun value(text: String, decimal: Char = ',') = CellValues.of(text, decimal)

    @Test
    fun `numbers as people write them`() {
        assertEquals(CellValue("1234", null), value("1234"))
        assertEquals(CellValue("-12.5", "0.0"), value("-12,5"))
        assertEquals(CellValue("1234567.89", "#,##0.00"), value("1.234.567,89"))
        assertEquals(CellValue("1234567.89", "#,##0.00"), value("1,234,567.89"))
        assertEquals(CellValue("1200000", "#,##0"), value("1.200.000"))
        assertEquals(CellValue("0.195", "0.0%"), value("19,5%"))
        assertEquals(CellValue("0.19", "0%"), value("19 %"))
        assertEquals(CellValue("1500", "\"$\"#,##0"), value("$1.500"))
        assertEquals(CellValue("20.50", "0.00\" €\""), value("20,50 €"))
        assertEquals(CellValue("-300", "0"), value("(300)"))
    }

    @Test
    fun `three numbers after the point are read as the table does`() {
        assertEquals("1500", value("1.500")?.number)
        assertEquals("1.500", value("1.500", '.')?.number)
        assertEquals('.', CellValues.decimal(listOf("1.500", "2.75"), ','))
        assertEquals(',', CellValues.decimal(listOf("1.500", "2,75"), '.'))
        assertEquals(',', CellValues.decimal(listOf("1.500.000"), '.'))
        assertEquals(',', CellValues.decimal(listOf("1.500"), ','))
    }

    @Test
    fun `what only looks like a number is text`() {
        listOf("", "Pens", "007", "12/05/2026", "10:30", "300 123 4567", "1.2.3", "12345678901234567", "3 kg", "-", "%", "1.23.456", "$").forEach { assertNull(it, value(it)) }
        assertEquals("0", value("0")?.number)
        assertEquals("0.5", value("0,5")?.number)
    }
}
