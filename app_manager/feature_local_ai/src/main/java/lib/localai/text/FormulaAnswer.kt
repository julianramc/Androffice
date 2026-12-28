package lib.localai.text

/**
 * The formula in a model's answer, which may have words around it. [isWhole]: its parentheses and
 * quotes are closed. [isCircular]: it would count its own cell.
 */
data class FormulaAnswer(val formula: String, val isWhole: Boolean, val isCircular: Boolean) {

    val isUsable get() = isWhole && !isCircular

    companion object {
        // At the beginning of a line, or right before what it's made of: "x = 3" is none
        private val STARTS = Regex("(?:^[\\s`]*(=\\s*[-+(]?\\s*[\\p{L}\\d$\"({])|[\\s`\"'(:](=[-+(]?[\\p{L}\\d$\"({]))", RegexOption.MULTILINE)
        private val PLACE = Regex("(?<![\\p{L}\\d_!.])\\$?([A-Za-z]{1,3})\\$?(\\d{1,7})(?::\\$?([A-Za-z]{1,3})\\$?(\\d{1,7}))?(?![\\d\\p{L}(_])")
        private val COLUMNS = Regex("(?<![\\p{L}\\d_!.])\\$?([A-Za-z]{1,3}):\\$?([A-Za-z]{1,3})(?![\\d\\p{L}(_])")

        /** Null without any. [cell]: where it goes ("F2"). */
        fun of(answer: String, cell: String): FormulaAnswer? {
            val text = answer.replace('“', '"').replace('”', '"').replace('×', '*').replace('÷', '/')
            val start = STARTS.find(text)?.let { it.groups[1] ?: it.groups[2] }?.range?.first ?: return null
            var end = start + 1
            var isQuoted = false
            var depth = 0
            // To the end of the line, or of the code; words after it are no part of it
            while (end < text.length) {
                val char = text[end]
                if (char == '\n' || char == '`') break
                if (char == '"') isQuoted = !isQuoted
                if (!isQuoted) {
                    if (char == '(') depth++
                    if (char == ')' && --depth < 0) break
                    if (depth == 0 && char == ' ' && WORDS.matchesAt(text, end)) break
                }
                end++
            }
            var formula = text.substring(start, end).trim().trimEnd('.', ',', ';', ':').trim()
            formula = "=" + formula.drop(1).trim()
            // Small models forget the last ones
            if (!isQuoted && depth in 1..3) {
                formula += ")".repeat(depth)
                depth = 0
            }
            return FormulaAnswer(formula, isWhole = !isQuoted && depth <= 0 && formula.length > 1, isCircular = counts(formula, cell))
        }

        private val WORDS = Regex(" +\\p{L}{2,}(?![\\p{L}\\d]*[(!:])")

        private fun counts(formula: String, cell: String): Boolean {
            val own = PLACE.matchEntire(cell.trim()) ?: return false
            val column = number(own.groupValues[1])
            val row = own.groupValues[2].toInt()
            // Not what is in quotes
            val bare = formula.replace(Regex("\"[^\"]*\""), "\"\"")
            return PLACE.findAll(bare).any { place ->
                val (from, top, to, bottom) = place.destructured
                val columns = listOf(number(from), if (to.isEmpty()) number(from) else number(to)).sorted()
                val rows = listOf(top.toInt(), if (bottom.isEmpty()) top.toInt() else bottom.toInt()).sorted()
                column in columns[0]..columns[1] && row in rows[0]..rows[1]
            } || COLUMNS.findAll(bare).any { place ->
                val columns = listOf(number(place.groupValues[1]), number(place.groupValues[2])).sorted()
                column in columns[0]..columns[1]
            }
        }

        private fun number(column: String) = column.uppercase().fold(0) { sum, letter -> sum * 26 + (letter - 'A' + 1) }
    }
}
