package lib.editors.gbase.keyboard

/**
 * Accents of physical keyboards that have a key of their own (´ then a: á). [combine] gives the
 * letter with the accent, 0 when there is none.
 */
class DeadKeys(private val combine: (accent: Int, char: Int) -> Int) {

    private var accent = 0

    /** What a key writes ([char] as Android's KeyEvent gives it): nothing yet for an accent. */
    fun type(char: Int): String {
        val waiting = accent
        accent = 0
        if (char and DEAD != 0) {
            val typed = char and DEAD.inv()
            // Twice the same: the accent itself
            if (waiting == typed) return text(typed)
            accent = typed
            return if (waiting != 0) text(waiting) else ""
        }
        if (waiting == 0) return text(char)
        if (char == ' '.code) return text(waiting)
        val combined = combine(waiting, char)
        return if (combined != 0) text(combined) else text(waiting) + text(char)
    }

    fun forget() {
        accent = 0
    }

    private fun text(char: Int) = String(Character.toChars(char))

    companion object {
        /** KeyCharacterMap.COMBINING_ACCENT */
        const val DEAD = Int.MIN_VALUE
    }
}
