package lib.ocr.text

/** Tells the tables of a page from its text: rows with cells apart, one under the other. */
internal object TableFinder {

    sealed interface Part {
        data class Text(val lines: List<OcrLine>) : Part
        data class Table(val rows: List<List<String>>) : Part
    }

    // Of the height of a line: a wider space than between words
    private const val CELL_GAP = 1.1f
    private const val SAME_ROW = 0.5f
    // Rows further apart are of something else
    private const val ROW_GAP = 3.5f
    private const val CONTINUES = 0.6f

    private class Row(val cells: List<OcrLine>) {
        val top = cells.minOf { it.box.top }
        val bottom = cells.maxOf { it.box.bottom }
        val center = (top + bottom) / 2f
    }

    fun split(lines: List<OcrLine>, height: Float, mayBeColumns: Boolean): List<Part> {
        if (mayBeColumns && ReadingOrder.hasColumns(lines, height)) return listOf(Part.Text(lines))
        val rows = rows(lines.flatMap { cells(it, height) }, height)
        val parts = mutableListOf<Part>()
        val text = mutableListOf<OcrLine>()
        var index = 0
        while (index < rows.size) {
            val end = tableEnd(rows, index, height)
            if (end == null) {
                text += rows[index].cells
                index++
                continue
            }
            if (text.isNotEmpty()) parts += Part.Text(text.toList())
            text.clear()
            parts += Part.Table(table(rows.subList(index, end), height))
            index = end
        }
        if (text.isNotEmpty()) parts += Part.Text(text.toList())
        return parts
    }

    // A line has several cells where there is more space than between words
    private fun cells(line: OcrLine, height: Float): List<OcrLine> {
        if (line.words.size < 2) return listOf(line)
        val groups = mutableListOf(mutableListOf(line.words.first()))
        line.words.zipWithNext().forEach { (one, next) ->
            if (next.box.left - one.box.right > height * CELL_GAP) groups += mutableListOf(next) else groups.last() += next
        }
        if (groups.size == 1) return listOf(line)
        return groups.map { words ->
            OcrLine(words.joinToString(" ") { it.text }, Box(words.minOf { it.box.left }, words.minOf { it.box.top }, words.maxOf { it.box.right }, words.maxOf { it.box.bottom }), words)
        }
    }

    private fun rows(cells: List<OcrLine>, height: Float): List<Row> {
        val rows = mutableListOf<MutableList<OcrLine>>()
        cells.sortedBy { it.box.centerY }.forEach { cell ->
            val last = rows.lastOrNull()
            if (last != null && cell.box.centerY - last.map { it.box.centerY }.average() <= height * SAME_ROW) last += cell else rows += mutableListOf(cell)
        }
        return rows.map { row -> Row(row.sortedBy { it.box.left }) }
    }

    // Where the table that starts at a row ends, or null if none does: from two rows with cells on
    private fun tableEnd(rows: List<Row>, start: Int, height: Float): Int? {
        if (rows[start].cells.size < 2) return null
        var end = start + 1
        var last = start + 1
        while (end < rows.size && rows[end].top - rows[end - 1].bottom <= height * ROW_GAP) {
            val wanted = rows.subList(start, end + 1)
            if (columns(wanted.filter { it.cells.size > 1 }).size < 2) break
            // A line alone goes on the cell above it; two in a row are text again
            if (rows[end].cells.size < 2 && rows[end - 1].cells.size < 2) break
            end++
            if (rows[end - 1].cells.size > 1) last = end
            else if (isContinuation(rows, end - 1, columns(wanted.filter { it.cells.size > 1 }), height)) last = end
        }
        return last.takeIf { it - start >= 2 && rows.subList(start, it).count { row -> row.cells.size > 1 } >= 2 }
    }

    private fun isContinuation(rows: List<Row>, index: Int, columns: List<IntRange>, height: Float): Boolean {
        val cell = rows[index].cells.single()
        return rows[index].top - rows[index - 1].bottom <= height * CONTINUES && columns.count { it.first < cell.box.right && it.last > cell.box.left } == 1
    }

    // The strips that cells are in, with nothing between them in any row
    private fun columns(rows: List<Row>): List<IntRange> {
        val columns = mutableListOf<IntRange>()
        rows.flatMap { it.cells }.sortedBy { it.box.left }.forEach { cell ->
            val last = columns.lastOrNull()
            if (last != null && cell.box.left <= last.last) columns[columns.lastIndex] = last.first..maxOf(last.last, cell.box.right) else columns += cell.box.left..cell.box.right
        }
        return columns
    }

    private fun table(rows: List<Row>, height: Float): List<List<String>> {
        val columns = columns(rows.filter { it.cells.size > 1 })
        val table = mutableListOf<MutableList<String>>()
        rows.forEachIndexed { index, row ->
            fun column(cell: OcrLine) = columns.indices.maxBy { minOf(columns[it].last, cell.box.right) - maxOf(columns[it].first, cell.box.left) }
            if (index > 0 && row.cells.size == 1 && isContinuation(rows, index, columns, height)) {
                val place = column(row.cells.single())
                table.last()[place] = "${table.last()[place]} ${row.cells.single().text.trim()}".trim()
            } else {
                table += MutableList(columns.size) { "" }.also { cells ->
                    row.cells.forEach { cell -> column(cell).let { cells[it] = "${cells[it]} ${cell.text.trim()}".trim() } }
                }
            }
        }
        return table
    }
}
