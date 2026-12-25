package lib.editors.gbase.speech

import lib.editors.base.engine.PageText
import org.junit.Assert.assertEquals
import org.junit.Test

class PageParagraphsTest {

    /** A page with a line for each (left, top, height, text), characters half as wide as high. */
    private fun page(vararg lines: Line): PageText {
        val text = lines.joinToString("\n") { it.text }
        val boxes = lines.flatMap { line ->
            line.text.flatMapIndexed { i, _ ->
                val left = line.left + i * line.height / 2
                listOf(left, line.top, left + line.height / 2, line.top + line.height)
            } + listOf(0f, 0f, 0f, 0f)
        }
        return PageText(text, boxes.toFloatArray())
    }

    private class Line(val left: Float, val top: Float, val height: Float, val text: String)

    private fun read(page: PageText, height: Double = 297.0) = PageParagraphs.of(page, height).map { it.text }

    @Test
    fun `the lines of a paragraph are one text`() = assertEquals(
        listOf("Este texto sigue en la línea que viene después."),
        read(page(Line(20f, 20f, 4f, "Este texto sigue en la línea"), Line(20f, 25f, 4f, "que viene después.")))
    )

    @Test
    fun `a word cut at the end of a line is whole again`() {
        val cut = page(Line(20f, 20f, 4f, "La informa-"), Line(20f, 25f, 4f, "ción de Coca-"), Line(20f, 30f, 4f, "Cola"))
        assertEquals(listOf("La información de Coca-Cola"), read(cut))
    }

    @Test
    fun `each character knows its place on the page`() {
        val cut = page(Line(20f, 20f, 4f, "ab-"), Line(20f, 25f, 4f, "cd ef"))
        val paragraph = PageParagraphs.of(cut, 297.0).single()
        assertEquals("abcd ef", paragraph.text)
        assertEquals(listOf(0, 1, 4, 5, 6, 7, 8), paragraph.places.toList())
        assertEquals(20.0, paragraph.top, 0.01)
        assertEquals(29.0, paragraph.bottom, 0.01)
    }

    @Test
    fun `titles, gaps and lists are paragraphs of their own`() = assertEquals(
        listOf("Un título", "El texto de abajo sigue aquí", "Otro párrafo más abajo", "1. uno", "2. dos", "• tres"),
        read(
            page(
                Line(20f, 20f, 8f, "Un título"),
                Line(20f, 30f, 4f, "El texto de abajo"), Line(20f, 35f, 4f, "sigue aquí"),
                Line(20f, 48f, 4f, "Otro párrafo más abajo"),
                Line(20f, 53f, 4f, "1. uno"), Line(20f, 58f, 4f, "2. dos"), Line(20f, 63f, 4f, "• tres")
            )
        )
    )

    @Test
    fun `a line that ends a paragraph early`() = assertEquals(
        listOf("Un renglón que llega hasta el final de la línea y termina.", "Otro que empieza después de ese."),
        read(
            page(
                Line(20f, 20f, 4f, "Un renglón que llega hasta el final"), Line(20f, 25f, 4f, "de la línea y termina."),
                Line(20f, 30f, 4f, "Otro que empieza después de ese.")
            )
        )
    )

    @Test
    fun `a sentence goes on in the next column`() = assertEquals(
        listOf("primera columna que sigue en la segunda"),
        read(page(Line(20f, 200f, 4f, "primera columna que"), Line(110f, 20f, 4f, "sigue en la segunda")))
    )

    @Test
    fun `page numbers aren't read`() = assertEquals(
        listOf("Texto", "7"),
        read(page(Line(20f, 5f, 4f, "Página 3 de 10"), Line(20f, 40f, 4f, "Texto"), Line(20f, 80f, 4f, "7"), Line(100f, 285f, 4f, "- 12 -")))
    )

    @Test
    fun `a heading that all pages have is read once`() {
        fun block(text: String) = SpokenBlock("", text)
        val first = listOf(block("Informe anual"), block("Uno"), block("Empresa 1"))
        val second = listOf(block("Informe anual"), block("Dos"), block("Empresa 2"))
        assertEquals(listOf("Dos"), PageParagraphs.withoutRunning(second, first).map { it.text })
        assertEquals(first, PageParagraphs.withoutRunning(first, null))
        // A page with only that keeps it
        assertEquals(listOf("Uno"), PageParagraphs.withoutRunning(listOf(block("Uno")), listOf(block("Uno"))).map { it.text })
    }

    @Test
    fun `a place on the page is one in a paragraph`() {
        val paragraphs = PageParagraphs.of(page(Line(20f, 20f, 8f, "Uno"), Line(20f, 40f, 4f, "dos-"), Line(20f, 45f, 4f, "tres")), 297.0)
        assertEquals(listOf("Uno", "dostres"), paragraphs.map { it.text })
        assertEquals("1" to 0, PageParagraphs.at(paragraphs, 4))
        assertEquals("1" to 3, PageParagraphs.at(paragraphs, 7))
        assertEquals("1" to 4, PageParagraphs.at(paragraphs, 10))
        assertEquals("0" to 2, PageParagraphs.at(paragraphs, 2))
        assertEquals(null, PageParagraphs.at(emptyList(), 2))
    }

    @Test
    fun `an empty page`() = assertEquals(emptyList<String>(), read(PageText("", FloatArray(0))))
}
