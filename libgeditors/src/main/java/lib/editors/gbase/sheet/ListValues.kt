package lib.editors.gbase.sheet

import lib.editors.gbase.formula.formulaReferences

/**
 * The values typed for a cell's list: one on each line, or in one line between semicolons or commas.
 * Files separate them with commas, so a value can't have one, except between semicolons.
 */
fun listValues(text: String): List<String> {
    val separators = if (';' in text) charArrayOf('\n', ';') else charArrayOf('\n', ',')
    return text.split(*separators).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
}

private val NAME = Regex("[\\p{L}_][\\p{L}\\p{N}_.]*")
private val CELL = Regex("\\$?([A-Za-z]{1,3})\\$?([1-9][0-9]*)")

/** The cells of a list as a formula with fixed references ("=$A$2:$A$9"), or a name given to cells; null if [text] isn't one row or column of cells. */
fun listSource(text: String): String? {
    val formula = "=" + text.trim().removePrefix("=").trim()
    val reference = formulaReferences(formula).singleOrNull()?.takeIf { it.start == 1 && it.end == formula.length }
        ?: return formula.takeIf { NAME.matches(it.drop(1)) }
    if (reference.c1 != reference.c2 && reference.r1 != reference.r2) return null
    val cells = formula.lastIndexOf('!') + 1
    return if (cells > 0) formula.substring(0, cells) + fixed(formula.substring(cells)) else "=" + fixed(formula.drop(1))
}

private fun fixed(cells: String) = CELL.replace(cells) { "$" + it.groupValues[1].uppercase() + "$" + it.groupValues[2] }
