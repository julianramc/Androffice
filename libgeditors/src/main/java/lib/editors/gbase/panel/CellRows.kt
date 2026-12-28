package lib.editors.gbase.panel

/** Which cells go in each row of a grid, as many as fit. */
object CellRows {

    fun of(widths: List<Int>, available: Int): List<IntRange> {
        val rows = mutableListOf<IntRange>()
        var first = 0
        var used = 0
        widths.forEachIndexed { index, width ->
            if (index > first && used + width > available) {
                rows += first until index
                first = index
                used = 0
            }
            used += width
        }
        if (widths.isNotEmpty()) rows += first..widths.lastIndex
        return rows
    }
}
