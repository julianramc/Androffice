package lib.editors.gbase.formula

/** The function (its name in capitals) whose arguments are being written, and which of them, from 0. */
data class FormulaCall(val name: String, val argument: Int)

/** What the [cursor] is in of [formula]; null outside of a function's brackets. */
fun formulaCall(formula: String, cursor: Int): FormulaCall? {
    if (!formula.startsWith("=")) return null
    // The open brackets: a function's name and the argument, null for others
    val open = ArrayDeque<Pair<String, Int>?>()
    var at = 1
    while (at < minOf(cursor, formula.length)) {
        when (val sign = formula[at]) {
            '"', '\'' -> at = formula.indexOf(sign, at + 1).let { if (it < 0) formula.length else it }
            '[' -> at = formula.indexOf(']', at + 1).let { if (it < 0) formula.length else it }
            '{' -> at = formula.indexOf('}', at + 1).let { if (it < 0) formula.length else it }
            '(' -> {
                var start = at
                while (start > 1 && (formula[start - 1].isLetterOrDigit() || formula[start - 1] in "._")) start--
                open.addLast(if (start < at) formula.substring(start, at).uppercase() to 0 else null)
            }
            ')' -> open.removeLastOrNull()
            ';', ',' -> open.lastOrNull()?.let { (name, argument) ->
                open.removeLast()
                open.addLast(name to argument + 1)
            }
        }
        at++
    }
    // Within a text that isn't closed before the cursor the function is still the one around it
    return open.lastOrNull { it != null }?.let { FormulaCall(it.first, it.second) }
}

/** What a function's arguments are, in brackets those that can be left out, and what it does. */
class FunctionHelp(private val names: List<String>, val text: String) {

    fun arguments(separator: String): String = names.joinToString("$separator ")

    /** Where the argument [index] is in [arguments]: the dots at the end are all the ones after. */
    fun argumentAt(index: Int, separator: String): Pair<Int, Int>? {
        val shown = if (index >= names.size && names.lastOrNull() == MORE) names.size - 1 else index
        if (shown !in names.indices) return null
        val start = names.take(shown).sumOf { it.length + separator.length + 1 }
        return start to start + names[shown].length
    }

    companion object {
        private const val MORE = "…"

        /** By the English names of the functions; [lines] are "NAME|argument; [argument]; …|what it does". */
        fun parse(lines: List<String>): Map<String, FunctionHelp> = lines.associate { line ->
            val (name, arguments, text) = line.split("|", limit = 3)
            name to FunctionHelp(arguments.split(";").map { it.trim() }.filter { it.isNotEmpty() }, text)
        }
    }
}

/** The functions' names in a language by their English ones, from "SUM=SUMA YEAR=AÑO". */
fun functionNames(text: String): Map<String, String> =
    text.split(' ').filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
