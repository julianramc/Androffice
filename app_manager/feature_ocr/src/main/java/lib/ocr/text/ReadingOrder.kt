package lib.ocr.text

/**
 * Puts the lines read from a picture in the order people read them: columns one after the other,
 * rows from the top and their parts from the left. A wide space between rows starts a paragraph,
 * and a word cut with a hyphen at the end of a row is joined again.
 */
object ReadingOrder {

    // Of the height of a line
    private const val MIN_COLUMN_GAP = 0.5f
    private const val PARAGRAPH_GAP = 0.75f
    private const val SAME_ROW = 0.5f

    // A column's lines are this many times wider than the space beside them: a price far to the
    // right of its item is not a column
    private const val COLUMN_WIDTH = 2

    private const val HYPHENS = "-\u2010\u00AD"

    private class Row(val lines: List<OcrLine>) {
        val top = lines.minOf { it.box.top }
        val bottom = lines.maxOf { it.box.bottom }
        val text = lines.joinToString(" ") { it.text.trim() }
    }

    fun text(lines: List<OcrLine>): String {
        val usable = lines.filter { it.text.isNotBlank() && it.box.width > 0 && it.box.height > 0 }
        if (usable.isEmpty()) return ""
        val lineHeight = median(usable.map { it.box.height })
        val rows = mutableListOf<Row>()
        order(usable, lineHeight, rows)
        return write(rows, lineHeight)
    }

    /** A row of text as [text] orders them. [startsParagraph]: there's space before it, or it's in the next column. */
    internal class TextRow(val text: String, val left: Int, val right: Int, val height: Int, val startsParagraph: Boolean)

    internal fun rows(lines: List<OcrLine>): List<TextRow> {
        val lineHeight = median(lines.map { it.box.height })
        val rows = mutableListOf<Row>()
        order(lines, lineHeight, rows)
        return rows.mapIndexed { index, row ->
            TextRow(
                row.text, row.lines.minOf { it.box.left }, row.lines.maxOf { it.box.right }, row.lines.maxOf { it.box.height },
                index == 0 || row.top - rows[index - 1].bottom > lineHeight * PARAGRAPH_GAP || row.top < rows[index - 1].top
            )
        }
    }

    /** Whether the text is in columns, side by side as in a magazine. */
    internal fun hasColumns(lines: List<OcrLine>, lineHeight: Float): Boolean {
        if (lines.size < 2) return false
        if (columnCut(lines, lineHeight) != null) return true
        val (top, bottom) = bandCut(lines) ?: return false
        return hasColumns(top, lineHeight) || hasColumns(bottom, lineHeight)
    }

    private fun order(region: List<OcrLine>, lineHeight: Float, rows: MutableList<Row>) {
        columnCut(region, lineHeight)?.let { (left, right) ->
            order(left, lineHeight, rows)
            order(right, lineHeight, rows)
            return
        }
        bandCut(region)?.let { (top, bottom) ->
            order(top, lineHeight, rows)
            order(bottom, lineHeight, rows)
            return
        }
        // No space across: lines that touch, as in a slightly turned photo
        val sorted = region.sortedBy { it.box.centerY }
        var current = mutableListOf(sorted.first())
        for (line in sorted.drop(1)) {
            if (line.box.centerY - current.first().box.centerY > lineHeight * SAME_ROW) {
                rows += Row(current.sortedBy { it.box.left })
                current = mutableListOf()
            }
            current += line
        }
        rows += Row(current.sortedBy { it.box.left })
    }

    // The widest empty strip from top to bottom with columns of text on both sides
    private fun columnCut(region: List<OcrLine>, lineHeight: Float): Pair<List<OcrLine>, List<OcrLine>>? {
        val sorted = region.sortedBy { it.box.left }
        var right = Int.MIN_VALUE
        var best: Pair<List<OcrLine>, List<OcrLine>>? = null
        var bestGap = lineHeight * MIN_COLUMN_GAP
        for (index in 1 until sorted.size) {
            right = maxOf(right, sorted[index - 1].box.right)
            val gap = sorted[index].box.left - right
            if (gap < bestGap) continue
            val left = sorted.subList(0, index)
            val rest = sorted.subList(index, sorted.size)
            if (isColumn(left, gap) && isColumn(rest, gap)) {
                best = left to rest
                bestGap = gap.toFloat()
            }
        }
        return best
    }

    private fun isColumn(lines: List<OcrLine>, gap: Int) =
        lines.size >= 2 && median(lines.map { it.box.width }) >= gap * COLUMN_WIDTH

    // The widest empty strip from side to side
    private fun bandCut(region: List<OcrLine>): Pair<List<OcrLine>, List<OcrLine>>? {
        val sorted = region.sortedBy { it.box.top }
        var bottom = Int.MIN_VALUE
        var cut = -1
        var widest = 0
        for (index in 1 until sorted.size) {
            bottom = maxOf(bottom, sorted[index - 1].box.bottom)
            val gap = sorted[index].box.top - bottom
            if (gap > widest) {
                widest = gap
                cut = index
            }
        }
        return if (cut < 0) null else sorted.subList(0, cut) to sorted.subList(cut, sorted.size)
    }

    private fun write(rows: List<Row>, lineHeight: Float): String {
        val text = StringBuilder()
        var previous: Row? = null
        for (row in rows) {
            if (previous == null) {
                text.append(row.text)
            } else {
                // Up again: the next column
                val isParagraph = row.top - previous.bottom > lineHeight * PARAGRAPH_GAP || row.top < previous.top
                when {
                    isParagraph -> text.append("\n\n").append(row.text)
                    isCutWord(text, row.text) -> {
                        text.setLength(text.length - 1)
                        text.append(row.text)
                    }
                    else -> text.append('\n').append(row.text)
                }
            }
            previous = row
        }
        return text.toString()
    }

    internal fun isCutWord(text: CharSequence, next: String) =
        text.length >= 2 && text.last() in HYPHENS && text[text.length - 2].isLetter() &&
            next.firstOrNull()?.let { it.isLetter() && it.isLowerCase() } == true

    private fun median(values: List<Int>): Float {
        val sorted = values.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[middle].toFloat() else (sorted[middle - 1] + sorted[middle]) / 2f
    }
}
