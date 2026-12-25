package lib.editors.gbase.tools

/** The text of an equation being written, with what is selected. */
internal data class EquationText(val text: String, val start: Int, val end: Int)

/** Writes [text] into an equation: [Equations.SLOT] marks the places to go on typing at. */
internal class EquationPiece(val label: String, val text: String)

/** A ready-made equation: its [name] (a string resource) and text. */
internal class EquationTemplate(val name: Int, val text: String)

/**
 * Equations as they are typed on a line ("(a+b)/2", "x^2", "√(x)": UnicodeMath, which Word
 * takes too) or in LaTeX, and the keys that write their parts.
 */
internal object Equations {

    /** A place still to be filled in. */
    const val SLOT = '□'

    /** LaTeX has commands ("\frac") and braces; without any, the text is as typed on a line. */
    fun isLinear(text: String): Boolean = '\\' !in text && "^{" !in text && "_{" !in text

    /** The equation as the engine takes it: the places left stay empty boxes in it, LaTeX has no marks around it. */
    fun clean(text: String): String {
        val equation = text.filter { it != SLOT && it != '\n' && it != '\r' }.trim()
        for ((start, end) in MARKS) {
            if (equation.length > start.length + end.length && equation.startsWith(start) && equation.endsWith(end)) {
                return equation.removePrefix(start).removeSuffix(end).trim()
            }
        }
        return equation
    }

    private val MARKS = listOf("$$" to "$$", "$" to "$", "\\(" to "\\)", "\\[" to "\\]")

    /**
     * [piece] in the place of the selection, which goes into its first slot; then the next slot
     * is selected, to type over, or the cursor is after the piece.
     */
    fun insert(equation: EquationText, piece: String): EquationText {
        val from = minOf(equation.start, equation.end).coerceIn(0, equation.text.length)
        val to = maxOf(equation.start, equation.end).coerceIn(0, equation.text.length)
        val selected = equation.text.substring(from, to).takeIf { it != SLOT.toString() }.orEmpty()
        val filled = if (selected.isEmpty()) piece else piece.replaceFirst(SLOT.toString(), selected)
        val text = equation.text.substring(0, from) + filled + equation.text.substring(to)
        val slot = text.indexOf(SLOT, from).takeIf { it in from until from + filled.length }
        return if (slot != null) EquationText(text, slot, slot + 1) else EquationText(text, from + filled.length, from + filled.length)
    }

    /** The next slot after the selection selected, from the start again after the last; without any, the cursor at the end. */
    fun nextSlot(equation: EquationText): EquationText {
        val after = equation.text.indexOf(SLOT, maxOf(equation.start, equation.end))
        val slot = if (after >= 0) after else equation.text.indexOf(SLOT)
        return if (slot >= 0) equation.copy(start = slot, end = slot + 1) else equation.copy(start = equation.text.length, end = equation.text.length)
    }

    /** The keys above the keyboard, on a line and in LaTeX. */
    val KEYS = listOf(
        "a/b" to Pair("(□)/(□)", "\\frac{□}{□}"),
        "xⁿ" to Pair("^(□)", "^{□}"),
        "xₙ" to Pair("_(□)", "_{□}"),
        "√" to Pair("√(□)", "\\sqrt{□}"),
        "( )" to Pair("(□)", "\\left(□\\right)"),
        "∑" to Pair("∑_(□)^(□) □", "\\sum_{□}^{□}□"),
        "∫" to Pair("∫_(□)^(□) □", "\\int_{□}^{□}□"),
        "lim" to Pair("lim┬(□→□) □", "\\lim_{□\\to □}□"),
        "[ ]" to Pair("[■(□&□@□&□)]", "\\left[\\begin{matrix}□&□\\\\□&□\\end{matrix}\\right]")
    )

    /** Signs of equations, the same in both. */
    val SIGNS = listOf("⋅", "×", "÷", "±", "=", "≈", "≠", "≤", "≥", "∞", "°", "π", "φ", "θ", "ω", "ρ", "Ω", "Δ", "α", "β", "η", "λ", "μ", "∠", "∂", "∇", "→")

    /** A key's text for the equation written so far. */
    fun keyText(key: Pair<String, String>, equation: String): String = if (isLinear(equation)) key.first else key.second
}
