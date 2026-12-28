package lib.ocr.office

/** A cell's number, as Excel writes it, and how it's shown (null: as it comes). */
internal data class CellValue(val number: String, val format: String?)

/** Tells the numbers of a table from its text, as people write them in Spanish or English. */
internal object CellValues {

    // Excel keeps 15 figures of a number
    private const val MOST_DIGITS = 15
    private const val MONEY = "$€£¥"
    private val NUMBER = Regex("\\d{1,3}(?:([.,'\\u00A0 ])\\d{3})(?:\\1\\d{3})*(?:[.,]\\d+)?|\\d+(?:[.,]\\d+)?")

    /** The character for decimals in [cells]; [usual] where they don't tell. */
    fun decimal(cells: List<String>, usual: Char): Char {
        cells.forEach { cell ->
            val marks = cell.filter { it == '.' || it == ',' }
            if (marks.isEmpty() || cell.any { it.isLetter() }) return@forEach
            val last = marks.last()
            when {
                marks.any { it != last } -> return last
                // Twice the same: they're for thousands
                marks.length > 1 -> return other(last)
                cell.substringAfter(last).takeWhile { it.isDigit() }.length != 3 -> return last
            }
        }
        return usual
    }

    private fun other(mark: Char) = if (mark == '.') ',' else '.'

    /** The number [text] is, with [decimal] before its decimals, or null if it's text. */
    fun of(text: String, decimal: Char): CellValue? {
        var rest = text.trim()
        val isLess = (rest.startsWith("(") && rest.endsWith(")")) || rest.startsWith("-") || rest.startsWith("−")
        val inBrackets = rest.startsWith("(")
        rest = rest.removeSurrounding("(", ")").removePrefix("-").removePrefix("−").trim()
        val percent = rest.endsWith("%")
        rest = rest.removeSuffix("%").trim()
        val before = rest.firstOrNull()?.takeIf { it in MONEY && !percent }
        if (before != null) rest = rest.drop(1).trim()
        val after = rest.lastOrNull()?.takeIf { it in MONEY && before == null && !percent }
        if (after != null) rest = rest.dropLast(1).trim()

        val match = NUMBER.matchEntire(rest) ?: return null
        // Spaces for thousands are only sure with money: "300 123 456" may be a phone
        if (match.groupValues[1].firstOrNull()?.isWhitespace() == true && before == null && after == null) return null
        val marks = rest.filter { it == '.' || it == ',' }
        val point = when {
            marks.isEmpty() -> -1
            marks.toSet().size == 2 -> rest.lastIndexOf(marks.last())
            marks.length > 1 -> -1
            rest.length - rest.indexOf(marks[0]) - 1 != 3 -> rest.indexOf(marks[0])
            // One mark with three figures after it: as the rest of the table
            else -> if (marks[0] == decimal) rest.indexOf(decimal) else -1
        }
        val whole = (if (point < 0) rest else rest.take(point)).filter { it.isDigit() }
        val decimals = if (point < 0) "" else rest.drop(point + 1)
        if (whole.length + decimals.length > MOST_DIGITS || (whole.length > 1 && whole.startsWith('0'))) return null

        val hasThousands = (if (point < 0) rest else rest.take(point)).any { !it.isDigit() }
        val shown = (if (hasThousands) "#,##0" else "0") + if (decimals.isEmpty()) "" else "." + "0".repeat(decimals.length)
        val number = (if (isLess) "-" else "") + if (percent) moved(whole, decimals) else whole + if (decimals.isEmpty()) "" else ".$decimals"
        val format = when {
            percent -> "$shown%"
            before != null -> "\"$before\"$shown"
            after != null -> "$shown\" $after\""
            decimals.isEmpty() && !hasThousands && !inBrackets -> null
            else -> shown
        }
        return CellValue(number, format)
    }

    // A percentage as the part of one it is: 19.5 is 0.195
    private fun moved(whole: String, decimals: String): String {
        val figures = whole.padStart(3, '0')
        return (figures.dropLast(2) + "." + figures.takeLast(2) + decimals).trimEnd('0').trimEnd('.')
    }
}
