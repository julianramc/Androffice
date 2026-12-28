package lib.ocr.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanLayoutTest {

    // Letters as wide as half their height, as ML Kit gives them: words apart, and a line around them
    private fun line(text: String, left: Int, top: Int, height: Int = 20): OcrLine {
        val letter = height / 2
        val words = mutableListOf<OcrWord>()
        Regex("\\S+").findAll(text).forEach { word ->
            words += OcrWord(word.value, Box(left + word.range.first * letter, top, left + (word.range.last + 1) * letter, top + height))
        }
        return OcrLine(text.trim().replace(Regex(" +"), " "), Box(words.first().box.left, top, words.last().box.right, top + height), words)
    }

    private fun paragraph(text: String, level: Int = 0) = ScanBlock.Paragraph(text, level)

    @Test
    fun `lines of a paragraph go together and a space starts another`() {
        val blocks = ScanLayout.of(listOf(
            line("The first paragraph has a couple of", 100, 100),
            line("lines that go to-", 100, 130),
            line("Another one is lower down the page.", 100, 200)
        ))
        assertEquals(listOf(paragraph("The first paragraph has a couple of lines that go to-"), paragraph("Another one is lower down the page.")), blocks)
    }

    @Test
    fun `a short line ends its paragraph`() {
        val blocks = ScanLayout.of(listOf(
            line("A letter that has long lines and then", 100, 100),
            line("a short one.", 100, 126),
            line("The next one starts right under it, so", 100, 152),
            line("there is no space.", 100, 178)
        ))
        assertEquals(listOf(
            paragraph("A letter that has long lines and then a short one."),
            paragraph("The next one starts right under it, so there is no space.")
        ), blocks)
    }

    @Test
    fun `a word cut at the end of a line is whole again`() {
        val blocks = ScanLayout.of(listOf(line("The meeting starts with an introduc-", 100, 100), line("tion of all.", 100, 126)))
        assertEquals(listOf(paragraph("The meeting starts with an introduction of all.")), blocks)
    }

    @Test
    fun `big lines are titles`() {
        val blocks = ScanLayout.of(listOf(
            line("Annual report", 100, 60, height = 40),
            line("Summary", 100, 150, height = 28),
            line("The year went well for everyone in it.", 100, 200),
            line("We grew.", 100, 226),
            line("And we were more than the year before.", 100, 280)
        ))
        assertEquals(listOf(
            paragraph("Annual report", 1), paragraph("Summary", 2), paragraph("The year went well for everyone in it. We grew."),
            paragraph("And we were more than the year before.")
        ), blocks)
    }

    @Test
    fun `lines with a mark are a list`() {
        val blocks = ScanLayout.of(listOf(line("• Milk and a lot of other things too", 100, 100), line("from the shop", 120, 126), line("• Bread", 100, 152), line("- Eggs", 100, 178)))
        assertEquals(listOf(ScanBlock.Item("Milk and a lot of other things too from the shop"), ScanBlock.Item("Bread"), ScanBlock.Item("Eggs")), blocks)
    }

    @Test
    fun `cells apart, one under the other, are a table`() {
        val blocks = ScanLayout.of(listOf(
            line("Invoice of the month of May", 100, 40),
            line("Item", 100, 120), line("Amount", 400, 121), line("Price", 600, 119),
            line("Pens", 100, 150), line("12", 440, 152), line("3.50", 610, 150),
            line("Notebooks", 100, 180), line("4", 450, 181), line("12.00", 600, 180),
            line("Thank you for coming to the shop.", 100, 300)
        ))
        assertEquals(listOf(
            paragraph("Invoice of the month of May"),
            ScanBlock.Table(listOf(listOf("Item", "Amount", "Price"), listOf("Pens", "12", "3.50"), listOf("Notebooks", "4", "12.00"))),
            paragraph("Thank you for coming to the shop.")
        ), blocks)
    }

    @Test
    fun `a row read as one line has its cells by the space between words`() {
        val blocks = ScanLayout.of(listOf(line("Total weight     120     kg", 100, 100), line("Total height      80     cm", 100, 130)))
        assertEquals(listOf(ScanBlock.Table(listOf(listOf("Total weight", "120", "kg"), listOf("Total height", "80", "cm")))), blocks)
    }

    @Test
    fun `an empty cell stays empty`() {
        val blocks = ScanLayout.of(listOf(
            line("Name", 100, 100), line("Phone", 300, 100), line("City", 500, 100),
            line("Ana", 100, 130), line("Cali", 500, 130),
            line("Luis", 100, 160), line("555", 300, 160), line("Bello", 500, 160)
        ))
        assertEquals(listOf(ScanBlock.Table(listOf(listOf("Name", "Phone", "City"), listOf("Ana", "", "Cali"), listOf("Luis", "555", "Bello")))), blocks)
    }

    @Test
    fun `a cell of two lines is one`() {
        val blocks = ScanLayout.of(listOf(
            line("Item", 100, 100), line("Price", 500, 100),
            line("A very long", 100, 140), line("10", 500, 140),
            line("name", 100, 164),
            line("Short", 100, 210), line("20", 500, 210)
        ))
        assertEquals(listOf(ScanBlock.Table(listOf(listOf("Item", "Price"), listOf("A very long name", "10"), listOf("Short", "20")))), blocks)
    }

    @Test
    fun `text in two columns isn't a table`() {
        val left = listOf("The first column of the", "newsletter tells what", "happened in the town.")
        val right = listOf("The second one is about", "the weather that comes", "in the next few days.")
        val lines = left.mapIndexed { index, text -> line(text, 100, 100 + index * 26) } + right.mapIndexed { index, text -> line(text, 400, 100 + index * 26) }
        assertEquals(
            listOf(paragraph("The first column of the newsletter tells what happened in the town."), paragraph("The second one is about the weather that comes in the next few days.")),
            ScanLayout.of(lines)
        )
        // Unless it's said to be one
        assertTrue(ScanLayout.of(lines, mayBeColumns = false).single() is ScanBlock.Table)
    }

    @Test
    fun `one row with cells apart is text`() {
        assertEquals(
            listOf(paragraph("Medellín 3 May"), paragraph("Dear all of you, this is the letter.")),
            ScanLayout.of(listOf(line("Medellín", 100, 100), line("3 May", 500, 100), line("Dear all of you, this is the letter.", 100, 180)))
        )
    }

    @Test
    fun `nothing read is nothing`() {
        assertEquals(emptyList<ScanBlock>(), ScanLayout.of(emptyList()))
        assertEquals(emptyList<ScanBlock>(), ScanLayout.of(listOf(OcrLine(" ", Box(0, 0, 10, 10)))))
    }

    @Test
    fun `text of the file has its paragraphs`() {
        assertEquals(
            listOf(paragraph("One paragraph of two lines."), ScanBlock.Item("One"), ScanBlock.Item("Two"), paragraph("The end.")),
            ScanLayout.ofText("One paragraph\nof two lines.\n\n• One\n• Two\n \nThe end.\n")
        )
    }
}
