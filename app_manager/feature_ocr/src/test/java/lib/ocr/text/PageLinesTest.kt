package lib.ocr.text

import org.junit.Assert.assertEquals
import org.junit.Test

class PageLinesTest {

    private fun letters(x: Float, count: Int, size: Float = 10f) = List(count) { PageLines.Letter(x + it * 5, 100f, 5f, size) }

    @Test
    fun `words of a line go together with their places`() {
        val page = PageLines()
        page.word("Hola", letters(10f, 4))
        page.word("mundo ", letters(35f, 5, size = 20f))
        page.endLine()
        page.word("Fin", letters(10f, 3))
        val lines = page.lines()
        assertEquals(listOf("Hola mundo", "Fin"), lines.map { it.text })
        assertEquals(Box(100, 844, 600, 1044), lines[0].box)
        assertEquals(listOf(Box(100, 922, 300, 1022), Box(350, 844, 600, 1044)), lines[0].words.map { it.box })
    }

    @Test
    fun `a page without letters has no lines`() {
        val page = PageLines()
        page.word(" ", letters(0f, 1))
        page.word("a", emptyList())
        page.endLine()
        assertEquals(emptyList<OcrLine>(), page.lines())
    }
}
