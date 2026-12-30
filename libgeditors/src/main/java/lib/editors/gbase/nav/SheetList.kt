package lib.editors.gbase.nav

import lib.editors.base.engine.Sheet

/**
 * A sheet in the list of them. [canLeave]: it can be hidden or deleted, as others are seen.
 * [before] and [after]: where to move it (EditorDocument.moveSheet) to go past the one that is
 * seen before or after it; null where there is none.
 */
data class SheetRow(
    val index: Int, val name: String, val color: String, val isActive: Boolean, val isHidden: Boolean,
    val canLeave: Boolean, val before: Int?, val after: Int?
)

fun sheetRows(sheets: List<Sheet>, active: Int): List<SheetRow> {
    val seen = sheets.indices.filter { !sheets[it].hidden }
    return sheets.mapIndexed { index, sheet ->
        val position = seen.indexOf(index)
        SheetRow(
            index, sheet.name, sheet.color, index == active, sheet.hidden,
            canLeave = !sheet.hidden && seen.size > 1,
            before = if (position > 0) seen[position - 1] else null,
            // Before the one after the next, or at the end
            after = if (position < 0 || position == seen.lastIndex) null else seen.getOrNull(position + 2) ?: sheets.size
        )
    }
}
