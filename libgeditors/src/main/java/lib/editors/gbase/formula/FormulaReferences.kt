package lib.editors.gbase.formula

/** The last column (XFD) and row a sheet has, from 0. */
const val MAX_COLUMN = 16_383
const val MAX_ROW = 1_048_575

/**
 * Cells a formula refers to: where they are written ([start] until [end]) and which they are, from
 * 0. [sheet] is null for the formula's own. The same cells have the same [color] (a number to
 * choose one by) wherever they are.
 */
data class FormulaReference(
    val start: Int, val end: Int, val sheet: String?, val c1: Int, val r1: Int, val c2: Int, val r2: Int, val color: Int
)

// Text, then a sheet's name before a reference, then the reference: a range of cells, of columns or of rows, or a
// cell. What letters, digits or a dot go on with is a name or a number, and "(" makes it a function
private const val CELL = "\\$?[A-Za-z]{1,3}\\$?[1-9][0-9]{0,6}"
private const val COLUMN = "\\$?[A-Za-z]{1,3}"
private const val ROW = "\\$?[1-9][0-9]{0,6}"
private val TOKEN = Regex(
    "\"(?:[^\"]|\"\")*(?:\"|$)" +
        "|\\[[^\\]]*\\]" +
        "|(?<![\\p{L}\\p{N}_.$])(?:('(?:[^']|'')+'|[\\p{L}_][\\p{L}\\p{N}_.]*)!)?" +
        "($CELL:$CELL|$COLUMN:$COLUMN|$ROW:$ROW|$CELL)(?![\\p{L}\\p{N}_.(\\[!$])"
)
private val PART = Regex("(\\$?)([A-Za-z]*)(\\$?)([0-9]*)")

/** The cells [formula] refers to, in the order they are written; none if it isn't one. */
fun formulaReferences(formula: String): List<FormulaReference> {
    if (!formula.startsWith("=")) return emptyList()
    val colors = mutableMapOf<List<Any?>, Int>()
    return TOKEN.findAll(formula).mapNotNull { match ->
        val cells = match.groups[2]?.value ?: return@mapNotNull null
        val ends = cells.split(":").map { place(it) ?: return@mapNotNull null }
        val columns = ends.mapNotNull { it.first }
        val rows = ends.mapNotNull { it.second }
        val sheet = match.groups[1]?.value?.let { if (it.startsWith("'")) it.substring(1, it.length - 1).replace("''", "'") else it }
        val c1 = columns.minOrNull() ?: 0
        val r1 = rows.minOrNull() ?: 0
        val c2 = columns.maxOrNull() ?: MAX_COLUMN
        val r2 = rows.maxOrNull() ?: MAX_ROW
        val color = colors.getOrPut(listOf(sheet?.lowercase(), c1, r1, c2, r2)) { colors.size }
        FormulaReference(match.range.first, match.range.last + 1, sheet, c1, r1, c2, r2, color)
    }.toList()
}

/** The reference of [formula] the [cursor] is in or right after. */
fun referenceAt(formula: String, cursor: Int): FormulaReference? = formulaReferences(formula).find { cursor in it.start..it.end }

/**
 * [formula] with the reference at the [cursor] fixed in the next way ($A$1, A$1, $A1, A1), as F4
 * does in desktop spreadsheets, and where the cursor is then; null if there is none there.
 */
fun cycleFixed(formula: String, cursor: Int): Pair<String, Int>? {
    val reference = referenceAt(formula, cursor) ?: return null
    val text = formula.substring(reference.start, reference.end)
    val cells = text.substring(text.lastIndexOf('!') + 1)
    val parts = cells.split(":").map { PART.matchEntire(it)!!.groupValues }
    val (_, columnSign, letters, rowSign) = parts.first()
    // The sign of whole rows ("$1") is before no letters
    val columnFixed = letters.isNotEmpty() && columnSign.isNotEmpty()
    val rowFixed = if (letters.isEmpty()) columnSign.isNotEmpty() else rowSign.isNotEmpty()
    val (column, row) = when {
        !columnFixed && !rowFixed -> true to true
        columnFixed && rowFixed -> false to true
        rowFixed -> true to false
        else -> false to false
    }
    val fixed = parts.joinToString(":") { (_, _, letters, _, digits) ->
        (if (letters.isEmpty()) "" else (if (column) "$" else "") + letters) + (if (digits.isEmpty()) "" else (if (row) "$" else "") + digits)
    }
    val start = reference.end - cells.length
    return formula.replaceRange(start, reference.end, fixed) to start + fixed.length
}

// The column and row of one end of a reference (either can be missing); null if a sheet doesn't have them
private fun place(text: String): Pair<Int?, Int?>? {
    val (_, _, letters, _, digits) = PART.matchEntire(text)?.groupValues ?: return null
    val column = if (letters.isEmpty()) null else letters.uppercase().fold(0) { sum, letter -> sum * 26 + (letter - 'A' + 1) } - 1
    val row = digits.toIntOrNull()?.minus(1)
    if (column != null && column > MAX_COLUMN || row != null && row !in 0..MAX_ROW) return null
    return column to row
}
