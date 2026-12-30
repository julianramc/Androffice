package lib.editors.gbase.letters

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PeopleListTest {

    @Test
    fun `the first row names the others' texts`() {
        val list = peopleOf(listOf(listOf(""), listOf(" Name ", "Belt", ""), listOf("Ana", "blue", ""), listOf("", " "), listOf("Luis")))!!
        assertEquals(listOf("Name", "Belt"), list.names)
        assertEquals(listOf(mapOf("Name" to "Ana", "Belt" to "blue"), mapOf("Name" to "Luis", "Belt" to "")), list.rows)
    }

    @Test
    fun `columns without a name or with another's still have one`() {
        val list = peopleOf(listOf(listOf("Name", "", "Name"), listOf("Ana", "blue", "Gil")))!!
        assertEquals(listOf("Name", "B", "Name 2"), list.names)
    }

    @Test
    fun `no list without someone in it`() {
        assertNull(peopleOf(listOf(listOf("Name", "Belt"))))
        assertNull(peopleOf(emptyList()))
    }

    @Test
    fun `text with commas, semicolons or tabs, as copied from a sheet`() {
        assertEquals(listOf(listOf("Name", "City"), listOf("Ana", "Bello, Antioquia")), cellsOf("Name;City\r\nAna;\"Bello, Antioquia\"\r\n"))
        assertEquals(listOf(listOf("Name", "Says"), listOf("Ana", "\"Hi\"\nthere")), cellsOf("Name,Says\nAna,\"\"\"Hi\"\"\nthere\""))
        assertEquals(listOf(listOf("Name", "Paid"), listOf("Ana", "1,5")), cellsOf("Name\tPaid\nAna\t1,5"))
        // One column has none of them
        assertEquals(listOf(listOf("Name"), listOf("Ana")), cellsOf("Name\nAna"))
    }

    @Test
    fun `files of other alphabets`() {
        assertEquals("José", textOf("José".toByteArray()))
        assertEquals("José", textOf("\uFEFFJosé".toByteArray()))
        assertEquals("José", textOf("José".toByteArray(charset("windows-1252"))))
        assertEquals("José", textOf(byteArrayOf(-1, -2) + "José".toByteArray(Charsets.UTF_16LE)))
    }

    @Test
    fun `values as the cell shows them`() {
        val spain = Locale("es", "ES")
        assertEquals("1234,5", cellText(1234.5, "General", spain))
        assertEquals("7", cellText(7.0, "", spain))
        assertEquals("$1.234.567", cellText(1234567.0, "\"$\"#,##0", spain))
        assertEquals("1.234,50", cellText(1234.5, "#,##0.00", spain))
        assertEquals("12,5%", cellText(0.125, "0.0%", spain))
        assertEquals("5/02/2027", cellText(46423.0, "d/mm/yyyy", spain))
        assertEquals("05-02-2027", cellText(46423.0, "dd\\-mm\\-yyyy;@", spain))
        assertEquals("5 de febrero de 2027", cellText(46423.0, "d \"de\" mmmm \"de\" yyyy", spain))
        assertEquals("14:30", cellText(0.6041666666666666, "hh:mm", spain))
        assertEquals("2:30 PM", cellText(0.6041666666666666, "h:mm AM/PM", Locale.US))
    }

    @Test
    fun `the first sheet of a workbook`() {
        val book = workbook(
            "xl/workbook.xml" to """<workbook xmlns:r="r"><sheets><sheet name="People" sheetId="1" r:id="rId7"/><sheet name="Other" sheetId="2" r:id="rId1"/></sheets></workbook>""",
            "xl/_rels/workbook.xml.rels" to """<Relationships><Relationship Id="rId1" Target="worksheets/sheet1.xml"/><Relationship Id="rId7" Target="/xl/worksheets/sheet2.xml"/></Relationships>""",
            "xl/styles.xml" to """<styleSheet><numFmts><numFmt numFmtId="164" formatCode="d/mm/yyyy"/></numFmts><cellStyleXfs><xf numFmtId="9"/></cellStyleXfs><cellXfs><xf numFmtId="0"/><xf numFmtId="164"/><xf numFmtId="3"/></cellXfs></styleSheet>""",
            "xl/sharedStrings.xml" to """<sst><si><t>Name</t></si><si><r><t>An</t></r><r><t>a</t></r><rPh><t>no</t></rPh></si></sst>""",
            "xl/worksheets/sheet1.xml" to """<worksheet><sheetData><row><c t="inlineStr"><is><t>wrong</t></is></c></row></sheetData></worksheet>""",
            "xl/worksheets/sheet2.xml" to """<worksheet><sheetData>
                <row r="1"><c r="A1" t="s"><v>0</v></c><c r="C1" t="inlineStr"><is><t>Born</t></is></c><c r="D1" t="str"><f>A1</f><v>Paid</v></c></row>
                <row r="3"><c r="A3" t="s"><v>1</v></c><c r="C3" s="1"><v>46423</v></c><c r="D3" s="2"><v>12500</v></c><c r="E3" t="b"><v>1</v></c></row>
                </sheetData></worksheet>"""
        )
        assertEquals(
            listOf(listOf("Name", "", "Born", "Paid"), listOf("Ana", "", "5/02/2027", "12.500", "1")),
            cellsOfWorkbook(book, Locale("es", "ES"))
        )
    }

    private fun workbook(vararg parts: Pair<String, String>): ByteArray = ByteArrayOutputStream().also { bytes ->
        ZipOutputStream(bytes).use { zip ->
            for ((name, text) in parts) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
    }.toByteArray()
}
