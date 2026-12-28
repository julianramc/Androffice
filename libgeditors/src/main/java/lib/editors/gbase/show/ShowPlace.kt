package lib.editors.gbase.show

/**
 * Where a slide show is: the slide shown and what of its animations has played. [slides]: the ones
 * shown, of the presentation, in order; how many steps each has is known once it is shown ([steps]).
 */
class ShowPlace(val slides: List<Int>, start: Int) {

    enum class Move {
        /** Another slide comes, from its beginning. */
        SLIDE,

        /** Another slide comes as it was at its end. */
        SLIDE_AT_END,

        /** The slide's next step plays. */
        STEP,

        /** The slide is as it was before its last step. */
        STEP_BACK,
        END, NOTHING
    }

    /** In [slides]. */
    var position = slides.indexOfFirst { it >= start }.coerceAtLeast(0)
        private set
    var step = 0
        private set
    var steps = 1
        private set

    val slide get() = slides.getOrNull(position) ?: 0
    val next get() = slides.getOrNull(position + 1)
    val previous get() = slides.getOrNull(position - 1)

    /** The slide shown has [count] steps, the one it comes with among them; [atEnd]: all have played. */
    fun hasSteps(count: Int, atEnd: Boolean = false) {
        steps = count.coerceAtLeast(1)
        step = if (atEnd) steps - 1 else 0
    }

    fun forward(): Move = when {
        step + 1 < steps -> Move.STEP.also { step++ }
        position < slides.lastIndex -> Move.SLIDE.also { goTo(position + 1) }
        else -> Move.END
    }

    fun back(): Move = when {
        step > 0 -> Move.STEP_BACK.also { step-- }
        position > 0 -> Move.SLIDE_AT_END.also { goTo(position - 1) }
        else -> Move.NOTHING
    }

    /** Straight to a slide, by its place in [slides]. */
    fun goTo(place: Int) {
        position = place.coerceIn(0, slides.lastIndex.coerceAtLeast(0))
        step = 0
        steps = 1
    }
}

/** The tap each animation plays with, from 1; 0 for those before the first. [starts]: whether each waits for one. */
fun clicksOf(starts: List<Boolean>): List<Int> {
    var clicks = 0
    return starts.map { if (it) ++clicks else clicks }
}
