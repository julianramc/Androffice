package lib.ocr.text

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingOrderTest {

    // A line of text 20 high whose top is at [top]
    private fun line(text: String, left: Int, top: Int, right: Int = left + text.length * 10) =
        OcrLine(text, Box(left, top, right, top + 20))

    @Test
    fun `nothing is no text`() {
        assertEquals("", ReadingOrder.text(emptyList()))
        assertEquals("", ReadingOrder.text(listOf(line(" ", 0, 0), OcrLine("a", Box(5, 5, 5, 5)))))
    }

    @Test
    fun `lines are read from the top, and the parts of a line from the left`() {
        val lines = listOf(line("mundo", 70, 0), line("adiós", 0, 30), line("Hola", 0, 2))
        assertEquals("Hola mundo\nadiós", ReadingOrder.text(lines))
    }

    @Test
    fun `a wide space between lines starts a paragraph`() {
        val lines = listOf(line("uno", 0, 0), line("dos", 0, 25), line("tres", 0, 80))
        assertEquals("uno\ndos\n\ntres", ReadingOrder.text(lines))
    }

    @Test
    fun `columns are read one after the other, below their title`() {
        val lines = listOf(
            line("Título de la página", 0, 0, 1000),
            line("izquierda uno", 0, 50, 480), line("derecha uno", 520, 50, 1000),
            line("izquierda dos", 0, 75, 480), line("derecha dos", 520, 75, 1000),
            line("izquierda tres", 0, 100, 480), line("derecha tres", 520, 100, 1000)
        )
        assertEquals(
            "Título de la página\n\nizquierda uno\nizquierda dos\nizquierda tres\n\nderecha uno\nderecha dos\nderecha tres",
            ReadingOrder.text(lines)
        )
    }

    @Test
    fun `a price far to the right stays on its row`() {
        val lines = listOf(
            line("Café con leche", 0, 0, 200), line("5.000", 600, 1, 660),
            line("Pan", 0, 25, 60), line("2.000", 600, 26, 660),
            line("Total", 0, 50, 80), line("7.000", 600, 51, 660)
        )
        assertEquals("Café con leche 5.000\nPan 2.000\nTotal 7.000", ReadingOrder.text(lines))
    }

    @Test
    fun `a word cut at the end of a line is joined`() {
        val lines = listOf(line("la infor-", 0, 0), line("mación del día", 0, 25))
        assertEquals("la información del día", ReadingOrder.text(lines))
    }

    @Test
    fun `a hyphen before a capital stays`() {
        val lines = listOf(line("Coca-", 0, 0), line("Cola", 0, 25), line("y 12-", 0, 50), line("15", 0, 75))
        assertEquals("Coca-\nCola\ny 12-\n15", ReadingOrder.text(lines))
    }

    @Test
    fun `lines of a slightly turned photo that touch stay apart`() {
        val lines = listOf(
            OcrLine("primera", Box(0, 0, 300, 22)),
            OcrLine("segunda", Box(0, 18, 300, 40)),
            OcrLine("tercera", Box(0, 36, 300, 58))
        )
        assertEquals("primera\nsegunda\ntercera", ReadingOrder.text(lines))
    }
}
