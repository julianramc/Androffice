package lib.editors.gbase.tools

/** What to look for with "goal seek": the cell [formula] should give [value] by changing the cell [changing]. */
class SheetGoal private constructor(val formula: String, val value: Double, val changing: String) {

    companion object {
        private val CELL = Regex("[A-Z]{1,3}[1-9][0-9]{0,6}")

        private fun cell(typed: String): String? = typed.trim().replace("$", "").uppercase().takeIf { CELL.matches(it) }

        /** The number as it is typed in some country: 1500, 1500.5 or 1500,5. */
        private fun number(typed: String): Double? = typed.trim().replace(" ", "").let { text ->
            text.toDoubleOrNull() ?: text.takeIf { it.count { sign -> sign == ',' } == 1 && '.' !in it }?.replace(',', '.')?.toDoubleOrNull()
        }

        /** Null when something isn't a cell or a number, or the same cell is both. */
        fun of(formula: String, value: String, changing: String): SheetGoal? {
            val from = cell(formula) ?: return null
            val goal = number(value) ?: return null
            val to = cell(changing) ?: return null
            return if (from == to) null else SheetGoal(from, goal, to)
        }
    }
}
