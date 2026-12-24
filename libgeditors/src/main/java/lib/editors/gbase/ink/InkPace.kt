package lib.editors.gbase.ink

/**
 * What waits for the pen, and what the pen waits for.
 *
 * The pages' pictures aren't made while a stroke is written nor a moment after it, as the next
 * one follows: strokes show on their own. What is erased has to go from the pictures, so they
 * don't wait for the eraser. Leaving waits until the document has all that was written.
 *
 * Times are in milliseconds.
 */
class InkPace {

    private var writing = false
    private var lastStroke = NEVER
    private var onTheirWay = 0
    private var afterwards: (() -> Unit)? = null

    fun begin(erasing: Boolean) {
        writing = !erasing
    }

    fun end(time: Long) {
        if (writing) lastStroke = time
        writing = false
    }

    fun cancel() {
        writing = false
    }

    /** The pen writes, or paused only for a moment. */
    fun isWriting(time: Long) = writing || time - lastStroke < PAUSE_MS

    /** A stroke, or the eraser's way, goes to the document. */
    fun given() {
        onTheirWay++
    }

    /** The document answered it. */
    fun taken() {
        if (onTheirWay == 0) return
        onTheirWay--
        if (onTheirWay > 0) return
        val action = afterwards
        afterwards = null
        action?.invoke()
    }

    /** Something written isn't in the document yet. */
    val isDelivering get() = onTheirWay > 0

    /** Does it once the document has all that was written; only the last one asked for. */
    fun whenTaken(action: () -> Unit) {
        if (isDelivering) afterwards = action else action()
    }

    /** The document was opened again. */
    fun clear() {
        writing = false
        lastStroke = NEVER
        onTheirWay = 0
        afterwards = null
    }

    companion object {
        private const val NEVER = Long.MIN_VALUE / 2

        /** Between two strokes of a word less time passes. */
        const val PAUSE_MS = 450L
    }
}
