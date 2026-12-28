package lib.ocr.text

/** What a scanned page has, from top to bottom, in the order people read it. */
sealed interface ScanBlock {
    /** [level]: 1 for the page's title, 2 for what stands out less, 0 for the usual text. */
    data class Paragraph(val text: String, val level: Int = 0) : ScanBlock
    data class Item(val text: String) : ScanBlock
    /** Rows of cells, as many in each; a cell with nothing is empty. */
    data class Table(val rows: List<List<String>>) : ScanBlock
}

/** Finds the paragraphs, lists and tables of a page in the lines read from its picture. */
object ScanLayout {

    // Of the height of a usual line
    private const val TITLE = 1.55f
    private const val HEADING = 1.25f
    // How much of the width of the text a line has that goes on in the next one
    private const val FULL_LINE = 0.8f
    private const val MOST_TITLE_LETTERS = 120
    private val BULLETS = Regex("^\\s*(?:[•●▪■◦·*‣–—-]|o(?=\\s\\p{Lu}))\\s+")

    /** [lines] of one page. [mayBeColumns]: text side by side isn't taken for a table. */
    fun of(lines: List<OcrLine>, mayBeColumns: Boolean = true): List<ScanBlock> {
        val usable = lines.filter { it.text.isNotBlank() && it.box.width > 0 && it.box.height > 0 }
        if (usable.isEmpty()) return emptyList()
        val height = median(usable.map { it.box.height })
        val blocks = mutableListOf<ScanBlock>()
        TableFinder.split(usable, height, mayBeColumns).forEach { part ->
            when (part) {
                is TableFinder.Part.Table -> blocks += ScanBlock.Table(part.rows)
                is TableFinder.Part.Text -> blocks += paragraphs(ReadingOrder.rows(part.lines), height)
            }
        }
        return blocks
    }

    /** Of a page whose text was in the file: blank lines are between its paragraphs. */
    fun ofText(text: String): List<ScanBlock> = text.split(Regex("\\n\\s*\\n")).filter { it.isNotBlank() }.flatMap { part ->
        val lines = part.trim().lines().map { it.trim() }
        if (lines.all(BULLETS::containsMatchIn)) lines.map { ScanBlock.Item(it.replaceFirst(BULLETS, "")) } else listOf(ScanBlock.Paragraph(joined(lines)))
    }

    private fun paragraphs(rows: List<ReadingOrder.TextRow>, height: Float): List<ScanBlock> {
        val width = rows.maxOf { it.right - it.left }
        val blocks = mutableListOf<ScanBlock>()
        val current = mutableListOf<ReadingOrder.TextRow>()

        fun end() {
            if (current.isEmpty()) return
            val text = joined(current.map { it.text })
            val level = level(current, text, height)
            blocks += if (level == 0 && BULLETS.containsMatchIn(text)) ScanBlock.Item(text.replaceFirst(BULLETS, "")) else ScanBlock.Paragraph(text, level)
            current.clear()
        }
        rows.forEach { row ->
            val previous = current.lastOrNull()
            val goesOn = previous != null && !row.startsParagraph && !BULLETS.containsMatchIn(row.text) &&
                // A short line ends its paragraph, unless it's the first of a list's item or a title of several
                (previous.right - previous.left >= width * FULL_LINE || rowLevel(previous, height) > 0) && rowLevel(previous, height) == rowLevel(row, height)
            if (!goesOn) end()
            current += row
        }
        end()
        return blocks
    }

    private fun rowLevel(row: ReadingOrder.TextRow, height: Float) = when {
        row.height >= height * TITLE -> 1
        row.height >= height * HEADING -> 2
        else -> 0
    }

    private fun level(rows: List<ReadingOrder.TextRow>, text: String, height: Float) =
        if (text.length > MOST_TITLE_LETTERS || text.none { it.isLetter() }) 0 else rowLevel(rows.first(), height)

    // Lines of a paragraph go together, and a word cut at the end of one is whole again
    private fun joined(lines: List<String>): String = lines.fold(StringBuilder()) { text, line ->
        if (ReadingOrder.isCutWord(text, line)) text.setLength(text.length - 1) else if (text.isNotEmpty()) text.append(' ')
        text.append(line)
    }.toString()

    internal fun median(values: List<Int>): Float {
        val sorted = values.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[middle].toFloat() else (sorted[middle - 1] + sorted[middle]) / 2f
    }
}
