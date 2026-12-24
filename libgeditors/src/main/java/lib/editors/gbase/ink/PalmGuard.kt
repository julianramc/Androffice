package lib.editors.gbase.ink

/**
 * Tells the hand resting on the screen from the fingers that mean something, while a pen writes.
 *
 * What touches with fingers is ignored while the pen is near (it touches or hovers) and a moment
 * after it left, from its first touch until all fingers are up. A hand that rested before the pen
 * came is taken back when the pen touches ([penDown] tells so). After a pen was used, a large
 * contact is a hand too, also with the pen away.
 *
 * Times are in milliseconds, sizes in millimeters.
 */
class PalmGuard {

    private var penTouching = false
    private var penHovering = false
    private var penLastNear = NEVER
    private var penLastTouch = NEVER
    private var fingersDown = false
    private var ignoring = false

    /** The pen touches the screen now. */
    val isPenDown get() = penTouching

    /** A pen was used in this session: fingers no longer need to draw. */
    var penSeen = false
        private set

    fun isPenNear(time: Long) =
        penTouching || time - penLastNear < if (penHovering) HOVER_TIMEOUT_MS else LINGER_MS

    /** The pen comes near or moves above the screen. */
    fun penHover(time: Long) {
        penSeen = true
        penHovering = true
        penLastNear = time
    }

    fun penHoverEnd(time: Long) {
        penHovering = false
        penLastNear = time
    }

    /**
     * The pen touches: true if fingers were down and what they did so far has to be cancelled
     * (they are ignored from now on).
     */
    fun penDown(time: Long): Boolean {
        penSeen = true
        penTouching = true
        // It is reported as hovering again when it is lifted
        penHovering = false
        penLastNear = time
        penLastTouch = time
        val cancel = fingersDown && !ignoring
        if (fingersDown) ignoring = true
        return cancel
    }

    fun penUp(time: Long) {
        penTouching = false
        penLastNear = time
        penLastTouch = time
    }

    /**
     * The first finger touches: true if it counts. On the document ([onDocument]) nothing does
     * while the pen is near. On the tools around it a finger does while the pen only hovers: the
     * other hand picks a color.
     */
    fun fingersDown(time: Long, sizeMm: Float, onDocument: Boolean): Boolean {
        fingersDown = true
        ignoring = when {
            penTouching || time - penLastTouch < TOOLS_LINGER_MS -> true
            isPalm(sizeMm) -> true
            else -> onDocument && isPenNear(time)
        }
        return !ignoring
    }

    /**
     * More of the hand touches, or it lies down (its contact grows): true if the gesture has to
     * be cancelled now and ignored from here on.
     */
    fun fingersMove(sizeMm: Float): Boolean {
        if (!fingersDown || ignoring || !isPalm(sizeMm)) return false
        ignoring = true
        return true
    }

    /** All fingers are up: whether the gesture that ends was ignored. */
    fun fingersUp(): Boolean {
        val wasIgnoring = ignoring
        fingersDown = false
        ignoring = false
        return wasIgnoring
    }

    val isIgnoringFingers get() = ignoring

    private fun isPalm(sizeMm: Float) = penSeen && sizeMm >= PALM_MM

    companion object {
        private const val NEVER = Long.MIN_VALUE / 2

        /** The pen counts as near this long after it left: between two words the hand stays. */
        const val LINGER_MS = 700L

        /** A pen heard of no more for this long left, without the system telling: fingers must work again. */
        const val HOVER_TIMEOUT_MS = 4000L

        /** The tools take no fingers this long after the pen wrote: the hand rests on them. */
        const val TOOLS_LINGER_MS = 250L

        /** A fingertip's contact is up to some 12 mm wide, a hand's side more. */
        const val PALM_MM = 17f

        /** Shorter, a pen's touch that was cancelled wrote nothing. */
        private const val WRITTEN_MM = 1.5

        /**
         * Whether a stroke stays though the system cancelled its gesture. What a pen wrote does:
         * a hand that comes down can take the touch from it. A finger was going to do something else.
         */
        fun keepsCancelled(byPen: Boolean, lengthMm: Double) = byPen && lengthMm >= WRITTEN_MM
    }
}
