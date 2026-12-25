package lib.editors.gbase.speech

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadingTest {

    private class Source(var pages: List<List<SpokenBlock>>) : Reading.Source {
        var reads = 0
        override suspend fun pageCount() = pages.size
        override suspend fun blocks(page: Int) = pages[page].also { reads++ }
        override suspend fun pageOf(id: String) = pages.indexOfFirst { page -> page.any { it.id == id } }.takeIf { it >= 0 }
    }

    private fun block(id: String, text: String, top: Double = 0.0) = SpokenBlock(id, text, "", top, top + 5)
    private val source = Source(
        listOf(
            listOf(block("a", "One. Two.", 10.0), block("b", "Three.", 50.0)),
            listOf(block("e", " . ")),
            emptyList(),
            listOf(block("c", "Four. Five."))
        )
    )
    private val reading = Reading(source)
    private val Sentence?.said get() = this?.let { block.text.substring(start, end) }

    @Test
    fun `from the start to the end and back`() = runBlocking {
        val said = generateSequence(reading.first(Reading.Start())) { runBlocking { reading.after(it) } }.toList()
        assertEquals(listOf("One.", "Two.", "Three.", "Four.", "Five."), said.map { it.said })
        assertEquals(listOf(0, 0, 0, 3, 3), said.map { it.page })
        val back = generateSequence(said.last()) { runBlocking { reading.before(it) } }.toList()
        assertEquals(said.map { it.said }.reversed(), back.map { it.said })
    }

    @Test
    fun `from the cursor`() = runBlocking {
        assertEquals("Two.", reading.first(Reading.Start(0, "a", 6)).said)
        assertEquals("Two.", reading.first(Reading.Start(0, "a", 5)).said)
        assertEquals("One.", reading.first(Reading.Start(0, "a", 3)).said)
        // At a paragraph's end: the next one
        assertEquals("Three.", reading.first(Reading.Start(0, "a", 9)).said)
        assertEquals("Four.", reading.first(Reading.Start(0, "b", 6)).said)
        // A paragraph without text isn't among the blocks
        assertEquals("One.", reading.first(Reading.Start(0, "?", 0)).said)
    }

    @Test
    fun `from what is seen`() = runBlocking {
        assertEquals("One.", reading.first(Reading.Start(0, top = 12.0)).said)
        assertEquals("Three.", reading.first(Reading.Start(0, top = 40.0)).said)
        assertEquals("Four.", reading.first(Reading.Start(0, top = 90.0)).said)
        assertEquals("Four.", reading.first(Reading.Start(1)).said)
    }

    @Test
    fun `from the end there is nothing more, so it starts again`() = runBlocking {
        assertEquals("One.", reading.first(Reading.Start(3, "c", 11)).said)
        assertNull(Reading(Source(listOf(emptyList()))).first(Reading.Start()))
        assertNull(Reading(Source(emptyList())).first(Reading.Start()))
    }

    @Test
    fun `some text to know its language`() = runBlocking {
        assertEquals("Three.\n . \nFour. Five.", reading.sample(reading.first(Reading.Start(0, "b", 0))!!, 100))
        assertEquals("One. Two.", reading.sample(reading.first(Reading.Start())!!, 5))
    }

    @Test
    fun `pages are read once until something changes`() = runBlocking {
        val first = reading.first(Reading.Start())!!
        reading.after(first)
        assertEquals(1, source.reads)
        // A paragraph typed before the one that is read
        source.pages = listOf(listOf(block("n", "New."), block("a", "One. Two."), block("b", "Three.")))
        reading.changed()
        assertEquals("Two.", reading.after(first).said)
        assertEquals("New.", reading.before(first).said)
    }

    @Test
    fun `the paragraph that is read is deleted`() = runBlocking {
        val first = reading.first(Reading.Start())!!
        source.pages = listOf(listOf(block("b", "Three.")))
        reading.changed()
        assertEquals("Three.", reading.after(first).said)
    }

    @Test
    fun `laid out for another width it is on another page`() = runBlocking {
        val last = reading.first(Reading.Start(3))!!
        source.pages = listOf(listOf(block("a", "One. Two.")), listOf(block("b", "Three."), block("c", "Four. Five.")))
        reading.changed()
        assertEquals("Five.", reading.after(last).said)
        assertEquals("Three.", reading.before(last).said)
        assertEquals(1, reading.before(last)?.page)
    }

    @Test
    fun `the last pages are deleted`() = runBlocking {
        val last = reading.first(Reading.Start(3))!!
        source.pages = source.pages.take(1)
        reading.changed()
        assertNull(reading.after(last))
        assertEquals("Three.", reading.before(last).said)
    }
}
