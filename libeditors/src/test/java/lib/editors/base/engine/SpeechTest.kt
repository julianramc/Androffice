package lib.editors.base.engine

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechTest {

    @Test
    fun `paragraphs with their numbers and places`() {
        val json = """[{"id":"1_5","label":"1.","text":"red","top":20.5,"bottom":26},{"id":"1_6","text":"x","top":30,"bottom":36}]"""
        assertEquals(
            listOf(SpeechBlock("1_5", "1.", "red", 20.5, 26.0), SpeechBlock("1_6", "", "x", 30.0, 36.0)),
            SpeechBlock.parseAll(json)
        )
        assertEquals(emptyList<SpeechBlock>(), SpeechBlock.parseAll(""))
    }

    @Test
    fun `where to start`() {
        assertEquals(SpeechStart(2, "1_5", 11), SpeechStart.parse("""{"page":2,"id":"1_5","offset":11}"""))
        assertEquals(SpeechRange(0, 1, 3, 9, 4), SpeechRange.parse("""{"c1":0,"r1":1,"c2":3,"r2":9,"row":4}"""))
    }

    @Test
    fun `rows of cells`() = assertEquals(
        listOf(SpeechRow(3, listOf(0 to "Milk", 2 to "5"))),
        SpeechRow.parseAll("""[{"row":3,"cells":[{"col":0,"text":"Milk"},{"col":2,"text":"5"}]}]""")
    )

    @Test
    fun `areas`() {
        val area = SelectionArea.parseAll("""[{"page":1,"points":[1,2,3,2,3,4,1,4]}]""").single()
        assertEquals(1, area.page)
        assertArrayEquals(doubleArrayOf(1.0, 2.0, 3.0, 2.0, 3.0, 4.0, 1.0, 4.0), area.points, 0.0)
        assertEquals(0, SelectionArea.parseAll("").size)
    }
}
