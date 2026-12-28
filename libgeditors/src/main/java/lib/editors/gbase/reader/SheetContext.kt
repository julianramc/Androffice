package lib.editors.gbase.reader

import org.json.JSONObject

/** The cells a formula can be about (eoEngine.formulaContext), in words for the AI on the device. */
internal class SheetContext private constructor(
    /** Where the formula is, or goes: "F2". */
    val cell: String,
    /** The one it has, as files have it, or empty. */
    val formula: String,
    val words: String
) {
    companion object {
        fun of(json: String): SheetContext? = runCatching {
            val root = JSONObject(json)
            val cell = root.getString("cell")
            val formula = root.optString("formula")
            val columns = root.getJSONArray("columns")
            val range = root.optString("range")
            val lines = mutableListOf<String>()
            if (formula.isNotEmpty()) lines += "Cell $cell has the formula $formula"
            if (range.isNotEmpty()) {
                val (first, last) = range.split(':').map { place -> place.dropWhile { it.isLetter() }.toInt() }
                val hasTitles = root.optBoolean("header")
                lines += if (hasTitles) "The sheet has a table in $range. Row $first has the titles, rows ${first + 1} to $last the data:" else "The sheet has data in $range, without titles:"
                for (index in 0 until columns.length()) {
                    val column = columns.getJSONObject(index)
                    val samples = column.getJSONArray("samples").let { values -> List(values.length()) { "\"${values.getString(it)}\"" } }
                    val title = column.optString("title")
                    lines += "Column ${column.getString("letter")}" + (if (title.isEmpty()) "" else " \"$title\"") +
                        if (samples.isEmpty()) ": empty" else ": for example " + samples.joinToString(", ")
                }
            }
            if (formula.isEmpty()) lines += "The formula goes in cell $cell"
            SheetContext(cell, formula, lines.joinToString("\n"))
        }.getOrNull()
    }
}
