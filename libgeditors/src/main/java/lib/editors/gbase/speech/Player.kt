package lib.editors.gbase.speech

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Reads [reading] with a [voice], sentence after sentence, and shows on [screen] where it is. The
 * next sentence waits in the voice's queue, so that there is no gap between them. Everything runs
 * on one thread; what the voice tells ([onStart], [onWord]...) names what was said by its id.
 */
internal class Player(
    private val scope: CoroutineScope,
    private val reading: Reading,
    private val voice: Voice,
    private val screen: Screen,
    /** The language to read a text in; null for the voice's own. */
    private val languageOf: (SpokenBlock) -> String?
) {

    interface Voice {
        /** Says [text] now ([flush]) or after what it is saying; false when it can't. */
        fun speak(id: String, text: String, language: String?, flush: Boolean): Boolean
        fun stop()
    }

    interface Screen {
        /** What is read, or its [word]; [jumped]: the person went there, it didn't just go on. */
        fun show(sentence: Sentence, word: IntRange?, jumped: Boolean)
        fun onPlaying(isPlaying: Boolean)
        fun onEnd()
        fun onFailure()
    }

    private class Said(val id: String, val sentence: Sentence, val spoken: Spoken)

    var isPlaying = false
        private set
    /** What is read, or would be next. */
    var sentence: Sentence? = null
        private set
    // Where in the block's text it is: it goes on from there
    private var place = 0
    private var current: Said? = null
    private var next: Said? = null
    // The document ends after the current sentence; the voice is done with it
    private var isLast = false
    private var isDone = false
    private var said = 0
    private var job: Job? = null

    fun play(sentence: Sentence, jumped: Boolean = true) {
        this.sentence = sentence
        place = sentence.start
        say(jumped)
    }

    /** Goes on from the word where it was paused. */
    fun resume() {
        if (sentence != null && !isPlaying) say(jumped = true)
    }

    fun pause() {
        if (!isPlaying) return
        silence()
        playing(false)
    }

    fun next() = go { reading.after(it) }

    fun previous() = go { reading.before(it) }

    /** Says the rest of the sentence again: with another voice or speed. */
    fun again() {
        if (isPlaying) say(jumped = false)
    }

    fun stop() {
        silence()
        isPlaying = false
        sentence = null
    }

    fun onStart(id: String) {
        val waiting = next
        if (waiting != null && waiting.id == id) {
            current = waiting
            next = null
            sentence = waiting.sentence
            place = waiting.sentence.start
            isDone = false
            screen.show(waiting.sentence, null, jumped = false)
        } else if (current?.id != id) {
            return
        }
        prepareNext()
    }

    fun onWord(id: String, start: Int, end: Int) {
        val saying = current?.takeIf { it.id == id } ?: return
        val word = saying.spoken.range(start, end) ?: return
        if (word.isEmpty()) return
        place = word.first
        screen.show(saying.sentence, word, jumped = false)
    }

    fun onDone(id: String) {
        if (current?.id != id) return
        isDone = true
        endIfOver()
    }

    fun onError(id: String) {
        if (current?.id != id && next?.id != id) return
        fail()
    }

    private fun go(where: suspend (Sentence) -> Sentence?) {
        val from = sentence ?: return
        job?.cancel()
        job = scope.launch {
            val to = where(from) ?: return@launch
            if (isPlaying) {
                play(to)
            } else {
                sentence = to
                place = to.start
                screen.show(to, null, jumped = true)
            }
        }
    }

    private fun say(jumped: Boolean) {
        val sentence = sentence ?: return
        job?.cancel()
        next = null
        isLast = false
        isDone = false
        val saying = Said("${++said}", sentence, Spoken.of(sentence, place))
        current = saying
        playing(true)
        if (jumped) screen.show(sentence, null, jumped = true)
        if (!voice.speak(saying.id, saying.spoken.text, languageOf(sentence.block), flush = true)) fail()
    }

    private fun prepareNext() {
        val saying = current ?: return
        job?.cancel()
        job = scope.launch {
            val following = reading.after(saying.sentence)
            if (current !== saying) return@launch
            if (following == null) {
                isLast = true
                endIfOver()
                return@launch
            }
            val waiting = Said("${++said}", following, Spoken.of(following))
            next = waiting
            if (!voice.speak(waiting.id, waiting.spoken.text, languageOf(following.block), flush = false)) fail()
        }
    }

    private fun endIfOver() {
        if (!isLast || !isDone) return
        silence()
        playing(false)
        screen.onEnd()
    }

    private fun fail() {
        silence()
        playing(false)
        screen.onFailure()
    }

    private fun silence() {
        job?.cancel()
        current = null
        next = null
        voice.stop()
    }

    private fun playing(value: Boolean) {
        isPlaying = value
        screen.onPlaying(value)
    }
}
