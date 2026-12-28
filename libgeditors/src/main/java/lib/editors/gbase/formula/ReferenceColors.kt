package lib.editors.gbase.formula

/** The colours that tell a formula's references apart, in the formula bar and around their cells. */
object ReferenceColors {

    // On white: the sheet, and the bar by day
    private val DARK = intArrayOf(0xFF1D5FBF.toInt(), 0xFFC2410C.toInt(), 0xFF7E22CE.toInt(), 0xFF0B7A4B.toInt(), 0xFFBE185D.toInt(), 0xFF0E7490.toInt(), 0xFF854D0E.toInt())

    // The same ones on black
    private val LIGHT = intArrayOf(0xFF8AB8FF.toInt(), 0xFFFF9E70.toInt(), 0xFFD8A8FF.toInt(), 0xFF5BD6A2.toInt(), 0xFFFF93C0.toInt(), 0xFF67D4EC.toInt(), 0xFFE6BC62.toInt())

    val count get() = DARK.size

    /** ARGB. [index] goes on from the first one after the last; [night]: on a dark background. */
    fun of(index: Int, night: Boolean = false): Int = (if (night) LIGHT else DARK).let { it[index.mod(it.size)] }
}
