package lib.localai.text

/** The marks language models write their answers with, as far as they use them. */
internal object Markdown {

    /** Words with the same looks. */
    data class Span(
        val text: String, val bold: Boolean = false, val italic: Boolean = false, val code: Boolean = false, val strike: Boolean = false
    )

    sealed interface Block {
        data class Paragraph(val spans: List<Span>) : Block
        data class Heading(val spans: List<Span>, val level: Int) : Block

        /** Of a list, inside of as many others as [level]; [number]: null for a bullet. */
        data class Item(val spans: List<Span>, val level: Int, val number: Int?) : Block
        data class Code(val text: String) : Block
        data class Quote(val spans: List<Span>) : Block

        /** Its rows, the first one being the heading. */
        data class Table(val rows: List<List<List<Span>>>) : Block
        data object Rule : Block
    }

    private val HEADING = Regex("(#{1,6})\\s+(.*?)\\s*#*")
    private val ITEM = Regex("(\\s*)(?:[-*+•]|(\\d{1,3})[.)])\\s+(.*)")
    private val RULE = Regex("\\s*([-*_])(\\s*\\1){2,}\\s*")
    private val FENCE = Regex("\\s*(```|~~~).*")
    private val TABLE_LINE = Regex("\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*")
    private const val INDENT = 2

    fun blocks(text: String): List<Block> {
        val blocks = mutableListOf<Block>()
        // The lines of a paragraph, an item or a quote, which can go on in the next one
        val open = StringBuilder()
        var make: ((List<Span>) -> Block)? = null
        fun close() {
            make?.let { blocks += it(spans(open.toString())) }
            make = null
            open.clear()
        }
        fun begin(line: String, block: (List<Span>) -> Block) {
            close()
            open.append(line.trim())
            make = block
        }

        val lines = text.lines()
        var index = 0
        var isQuote = false
        while (index < lines.size) {
            val line = lines[index++]
            val heading = HEADING.matchEntire(line.trim())
            val item = ITEM.matchEntire(line)
            when {
                FENCE.matches(line) -> {
                    close()
                    val end = (index until lines.size).firstOrNull { FENCE.matches(lines[it]) } ?: lines.size
                    blocks += Block.Code(lines.subList(index, end).joinToString("\n"))
                    index = end + 1
                }
                line.isBlank() -> close()
                RULE.matches(line) -> {
                    close()
                    blocks += Block.Rule
                }
                heading != null -> {
                    close()
                    blocks += Block.Heading(spans(heading.groupValues[2]), heading.groupValues[1].length)
                }
                '|' in line && index < lines.size && TABLE_LINE.matches(lines[index]) && '|' in lines[index] -> {
                    close()
                    val end = (index + 1 until lines.size).firstOrNull { '|' !in lines[it] } ?: lines.size
                    blocks += Block.Table((listOf(line) + lines.subList(index + 1, end)).map(::cells))
                    index = end
                }
                item != null -> {
                    val (space, number, words) = item.destructured
                    val level = space.length / INDENT
                    begin(words) { Block.Item(it, level, number.toIntOrNull()) }
                }
                line.trimStart().startsWith(">") -> {
                    val words = line.trimStart().drop(1).trim()
                    if (open.isNotEmpty() && isQuote) open.append(' ').append(words) else begin(words) { Block.Quote(it) }
                    isQuote = true
                    continue
                }
                make != null -> open.append(' ').append(line.trim())
                else -> begin(line) { Block.Paragraph(it) }
            }
            isQuote = false
        }
        close()
        return blocks
    }

    private fun cells(line: String) = line.trim().removePrefix("|").removeSuffix("|").split('|').map { spans(it.trim()) }

    private val LINK = Regex("!?\\[([^\\]]*)\\]\\([^)\\s]*\\)")

    fun spans(text: String): List<Span> = mutableListOf<Span>().also { add(LINK.replace(text, "$1"), Span(""), it) }

    private fun add(text: String, looks: Span, spans: MutableList<Span>) {
        val words = StringBuilder()
        fun flush() {
            if (words.isNotEmpty()) spans += looks.copy(text = words.toString())
            words.clear()
        }
        var index = 0
        while (index < text.length) {
            if (text[index] == '\\' && index + 1 < text.length && text[index + 1] in ESCAPED) {
                words.append(text[index + 1])
                index += 2
                continue
            }
            val mark = MARKS.firstOrNull { text.startsWith(it, index) }
            val end = if (mark == null) -1 else endOf(text, index, mark)
            if (end < 0) {
                words.append(text[index++])
                continue
            }
            flush()
            val inside = text.substring(index + mark!!.length, end)
            when (mark) {
                "`" -> spans += looks.copy(text = inside, code = true)
                "~~" -> add(inside, looks.copy(strike = true), spans)
                "***" -> add(inside, looks.copy(bold = true, italic = true), spans)
                "**", "__" -> add(inside, looks.copy(bold = true), spans)
                else -> add(inside, looks.copy(italic = true), spans)
            }
            index = end + mark.length
        }
        flush()
    }

    // Where what the mark at [start] opens ends, or -1: words have to be right inside the marks, and
    // those with "_" aren't in the middle of one
    private fun endOf(text: String, start: Int, mark: String): Int {
        val first = start + mark.length
        if (first >= text.length || text[first].isWhitespace() || mark.last() == '_' && start > 0 && text[start - 1].isLetterOrDigit()) return -1
        var end = text.indexOf(mark, first + 1)
        while (end >= 0) {
            val after = end + mark.length
            val isInWord = mark.last() == '_' && after < text.length && text[after].isLetterOrDigit()
            // One "*" isn't half of "**"
            val isOther = mark.length == 1 && mark != "`" && (text.startsWith(mark, after) || text[end - 1] == mark[0])
            if (!text[end - 1].isWhitespace() && !isInWord && !isOther) return end
            end = text.indexOf(mark, end + (if (isOther) 2 else 1))
        }
        return -1
    }

    private val MARKS = listOf("***", "**", "__", "~~", "*", "_", "`")
    private const val ESCAPED = "\\`*_{}[]()#+-.!|~>"

    /** For where the marks would be seen: lists with bullets, the cells of tables apart by tabs. */
    fun withoutMarks(text: String): String {
        val result = StringBuilder()
        var before: Block? = null
        for (block in blocks(text)) {
            if (before != null) result.append(if (before is Block.Item && block is Block.Item) "\n" else "\n\n")
            result.append(
                when (block) {
                    is Block.Paragraph -> block.spans.words()
                    is Block.Heading -> block.spans.words()
                    is Block.Quote -> block.spans.words()
                    is Block.Item -> "    ".repeat(block.level) + (block.number?.let { "$it. " } ?: "• ") + block.spans.words()
                    is Block.Code -> block.text
                    is Block.Table -> block.rows.joinToString("\n") { row -> row.joinToString("\t") { it.words() } }
                    Block.Rule -> "———"
                }
            )
            before = block
        }
        return result.toString()
    }

    /** For the documents, with their own headings, lists and tables. */
    fun toHtml(text: String): String {
        val html = StringBuilder()
        // The lists that are open, by their tag
        val lists = ArrayDeque<String>()
        fun leaveLists(level: Int) {
            while (lists.size > level) html.append("</li></").append(lists.removeLast()).append('>')
        }
        for (block in blocks(text)) {
            if (block !is Block.Item) leaveLists(0)
            when (block) {
                is Block.Paragraph -> html.append("<p>").append(html(block.spans)).append("</p>")
                is Block.Heading -> html.append("<h${block.level}>").append(html(block.spans)).append("</h${block.level}>")
                is Block.Quote -> html.append("<blockquote>").append(html(block.spans)).append("</blockquote>")
                is Block.Code -> html.append("<pre>").append(escaped(block.text)).append("</pre>")
                is Block.Table -> block.rows.forEachIndexed { index, row ->
                    val cell = if (index == 0) "th" else "td"
                    if (index == 0) html.append("<table border=\"1\">")
                    html.append("<tr>")
                    row.forEach { html.append("<$cell>").append(html(it)).append("</$cell>") }
                    html.append("</tr>")
                    if (index == block.rows.lastIndex) html.append("</table>")
                }
                is Block.Item -> {
                    val tag = if (block.number == null) "ul" else "ol"
                    // Not deeper than one more than there are
                    val level = minOf(block.level, lists.size)
                    leaveLists(level + 1)
                    if (lists.size == level + 1 && lists.last() != tag) leaveLists(level)
                    if (lists.size == level) {
                        lists += tag
                        html.append('<').append(tag).append("><li>")
                    } else {
                        html.append("</li><li>")
                    }
                    html.append(html(block.spans))
                }
                Block.Rule -> html.append("<hr>")
            }
        }
        leaveLists(0)
        return html.toString()
    }

    /** The [rows] of a table without a heading, as [toHtml] writes them. */
    fun table(rows: List<List<String>>): String =
        rows.joinToString("", "<table border=\"1\">", "</table>") { row -> row.joinToString("", "<tr>", "</tr>") { "<td>${escaped(it)}</td>" } }

    private fun html(spans: List<Span>) = spans.joinToString("") { span ->
        val tags = listOfNotNull("b".takeIf { span.bold }, "i".takeIf { span.italic }, "s".takeIf { span.strike }, "code".takeIf { span.code })
        tags.joinToString("") { "<$it>" } + escaped(span.text) + tags.reversed().joinToString("") { "</$it>" }
    }

    private fun escaped(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun List<Span>.words() = joinToString("") { it.text }
}
