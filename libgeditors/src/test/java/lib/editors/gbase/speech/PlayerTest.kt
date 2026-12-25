package lib.editors.gbase.speech

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerTest {

    private val source = object : Reading.Source {
        var pages = listOf(listOf(SpokenBlock("a", "One two. Three."), SpokenBlock("b", "Four.")))
        override suspend fun pageCount() = pages.size
        override suspend fun blocks(page: Int) = pages[page]
    }

    private class Voice : Player.Voice {
        val said = mutableListOf<String>()
        val ids = mutableListOf<String>()
        var stops = 0
        var works = true
        override fun speak(id: String, text: String, language: String?, flush: Boolean): Boolean {
            said += (if (flush) "!" else "") + text
            ids += id
            return works
        }
        override fun stop() { stops++ }
    }

    private class Screen : Player.Screen {
        val shown = mutableListOf<String>()
        var playing: Boolean? = null
        var ended = 0
        var failed = 0
        override fun show(sentence: Sentence, word: IntRange?, jumped: Boolean) {
            shown += (if (jumped) ">" else "") + (word?.let { sentence.block.text.substring(it.first, it.last + 1) } ?: sentence.block.text.substring(sentence.start, sentence.end))
        }
        override fun onPlaying(isPlaying: Boolean) { playing = isPlaying }
        override fun onEnd() { ended++ }
        override fun onFailure() { failed++ }
    }

    private val voice = Voice()
    private val screen = Screen()
    private val reading = Reading(source)
    private val player = Player(CoroutineScope(Dispatchers.Unconfined), reading, voice, screen) { "es" }
    private fun first() = runBlocking { reading.first(Reading.Start())!! }

    @Test
    fun `sentences follow each other without a gap`() {
        player.play(first())
        assertEquals(listOf("!One two."), voice.said)
        player.onStart(voice.ids[0])
        // The next one waits in the voice's queue
        assertEquals(listOf("!One two.", "Three."), voice.said)
        player.onDone(voice.ids[0])
        player.onStart(voice.ids[1])
        player.onDone(voice.ids[1])
        player.onStart(voice.ids[2])
        assertEquals(0, screen.ended)
        player.onDone(voice.ids[2])
        assertEquals(listOf("!One two.", "Three.", "Four."), voice.said)
        assertEquals(listOf(">One two.", "Three.", "Four."), screen.shown)
        assertEquals(1, screen.ended)
        assertFalse(player.isPlaying)
    }

    @Test
    fun `words are marked, and it goes on from the last one`() {
        player.play(first())
        player.onStart(voice.ids[0])
        player.onWord(voice.ids[0], 0, 3)
        player.onWord(voice.ids[0], 4, 7)
        assertEquals("two", screen.shown.last())
        player.pause()
        assertEquals(1, voice.stops)
        assertEquals(false, screen.playing)
        player.resume()
        assertEquals("!two.", voice.said.last())
        player.onStart(voice.ids.last())
        player.onWord(voice.ids[voice.ids.size - 2], 0, 3)
        assertEquals("two", screen.shown.last())
    }

    @Test
    fun `what the voice still tells about before is over`() {
        player.play(first())
        player.onStart(voice.ids[0])
        val old = voice.ids.toList()
        player.next()
        assertEquals("!Three.", voice.said.last())
        assertEquals(">Three.", screen.shown.last())
        val shown = screen.shown.size
        player.onWord(old[0], 0, 3)
        player.onDone(old[0])
        player.onStart(old[1])
        assertEquals(shown, screen.shown.size)
        assertTrue(player.isPlaying)
    }

    @Test
    fun `back and forth while it is paused`() {
        player.play(first())
        player.pause()
        player.next()
        player.next()
        player.next()
        assertEquals(1, voice.said.size)
        assertEquals(">Four.", screen.shown.last())
        player.previous()
        assertEquals(">Three.", screen.shown.last())
        player.resume()
        assertEquals("!Three.", voice.said.last())
        player.previous()
        player.previous()
        assertEquals("!One two.", voice.said.last())
    }

    @Test
    fun `the last sentence is done before the end is known`() {
        source.pages = listOf(listOf(SpokenBlock("a", "One.")))
        player.play(first())
        player.onDone(voice.ids[0])
        assertEquals(0, screen.ended)
        player.onStart(voice.ids[0])
        assertEquals(1, screen.ended)
    }

    @Test
    fun `another speed or voice goes on from the word`() {
        player.play(first())
        player.onStart(voice.ids[0])
        player.onWord(voice.ids[0], 4, 7)
        player.again()
        assertEquals("!two.", voice.said.last())
        player.pause()
        player.again()
        assertEquals("!two.", voice.said.last())
        assertFalse(player.isPlaying)
    }

    @Test
    fun `a voice that fails`() {
        voice.works = false
        player.play(first())
        assertEquals(1, screen.failed)
        assertFalse(player.isPlaying)
        voice.works = true
        player.resume()
        player.onStart(voice.ids.last())
        player.onError(voice.ids.last())
        assertEquals(2, screen.failed)
        assertFalse(player.isPlaying)
    }

    @Test
    fun `stopped, nothing is said any more`() {
        player.play(first())
        player.stop()
        player.onStart(voice.ids[0])
        player.resume()
        player.next()
        assertEquals(1, voice.said.size)
    }
}
