package lib.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SnippetTest {

    @Test
    fun showsTheWordsAroundTheFirstMatchAndMarksIt() {
        val text = "Primera línea del documento. " + "relleno ".repeat(30) + "Aquí está el Contrato firmado ayer."
        val snippet = Snippet.of(text, listOf("contrato"), around = 20)
        assertTrue(snippet.text, snippet.text.startsWith("…"))
        val (start, end) = snippet.marks.single()
        assertEquals("Contrato", snippet.text.substring(start, end))
    }

    @Test
    fun marksEveryWordAndKeepsTheirAccents() {
        val snippet = Snippet.of("El canon de arrendamiento es en número", listOf("numero", "canon"), around = 100)
        assertEquals("El canon de arrendamiento es en número", snippet.text)
        assertEquals(listOf("canon", "número"), snippet.marks.map { snippet.text.substring(it.first, it.second) })
    }

    @Test
    fun aWordMatchesWhereAWordStarts() {
        val snippet = Snippet.of("recontrato y contratos", listOf("contrato"), around = 100)
        assertEquals(listOf("contrato"), snippet.marks.map { snippet.text.substring(it.first, it.second) })
    }

    @Test
    fun withoutAMatchItShowsTheStart() {
        val snippet = Snippet.of("Uno dos tres\ncuatro", listOf("zzz"), around = 12)
        assertEquals("Uno dos tres…", snippet.text)
        assertEquals(emptyList<Pair<Int, Int>>(), snippet.marks)
    }
}
