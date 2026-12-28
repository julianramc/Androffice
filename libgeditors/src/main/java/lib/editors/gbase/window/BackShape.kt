package lib.editors.gbase.window

/** How the document looks while the gesture back goes on: smaller, aside with the finger and with round corners. */
data class BackShape(val scale: Float, val shiftDp: Float, val cornerDp: Float) {

    companion object {
        private const val SMALLER = 0.1f
        private const val SHIFT_DP = 16f
        private const val CORNER_DP = 28f

        /** At a [progress] of 0 to 1 of the gesture, from the [left][fromLeft] edge or the right one. */
        fun at(progress: Float, fromLeft: Boolean): BackShape {
            val left = 1 - progress.coerceIn(0f, 1f)
            // Quick at first and slower then
            val done = 1 - left * left
            return BackShape(1 - SMALLER * done, SHIFT_DP * done * (if (fromLeft || done == 0f) 1 else -1), CORNER_DP * done)
        }
    }
}
