package lib.editors.gbase.speech

/** A row of a sheet, read cell by cell: [cells] are the columns with text and what they show. */
internal class SpokenRow private constructor(val row: Int, text: String, private val starts: List<Pair<Int, Int>>) : SpokenBlock("$row", text) {

    /** The columns read. */
    val columns get() = starts.map { it.second }

    /** The column read at a place of [text]. */
    fun columnAt(place: Int): Int = (starts.lastOrNull { it.first <= place } ?: starts.first()).second

    companion object {
        operator fun invoke(row: Int, cells: List<Pair<Int, String>>): SpokenRow {
            val text = StringBuilder()
            val starts = cells.map { (column, shown) ->
                if (text.isNotEmpty()) text.append(if (text.last() in ".,;:!?…") " " else ", ")
                val start = text.length
                text.append(shown.trim().replace(Regex("\\s+"), " "))
                start to column
            }
            return SpokenRow(row, text.toString(), starts)
        }
    }
}

/** A long sheet is read in parts of some rows, as other documents by pages. */
internal object SheetRows {
    private const val PART = 100

    fun parts(first: Int, last: Int): Int = if (last < first) 0 else (last - first) / PART + 1

    fun rows(part: Int, first: Int, last: Int): IntRange = (first + part * PART)..minOf(last, first + part * PART + PART - 1)

    fun partOf(row: Int, first: Int): Int = (row - first) / PART
}
