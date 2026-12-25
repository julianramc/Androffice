package lib.editors.gbase.speech

import lib.editors.base.engine.PageText

/** A paragraph of a PDF's page: [places] has each character's index in the page's text. */
internal class PageParagraph(id: String, text: String, val places: IntArray, top: Double, bottom: Double) :
    SpokenBlock(id, text, top = top, bottom = bottom)

/**
 * The paragraphs of pages that only have lines (PDF, XPS and DjVu files): lines that go on are
 * joined, with words cut at their end whole again. Page numbers aren't there.
 */
internal object PageParagraphs {

    private class Line(val start: Int, val end: Int, val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val height get() = bottom - top
    }

    // The top and bottom of a page where its number is
    private const val MARGIN = 0.08
    private const val HYPHENS = "-\u00AD\u2010"
    private val PAGE_NUMBER = Regex("(?i)\\W*(p[áa]g(ina|\\.)?|page|p\\.)?\\s*[\\divxlc]{1,6}(\\s*(de|of|/)\\s*\\d+)?\\W*")
    private val ITEM = Regex("([•▪◦‣●○■□–—*]|\\(?(\\d{1,3}|[a-zA-Z])[.)])\\s.*")

    fun of(page: PageText, height: Double): List<PageParagraph> {
        val lines = lines(page).filterNot {
            (it.bottom < height * MARGIN || it.top > height * (1 - MARGIN)) && PAGE_NUMBER.matches(page.text.substring(it.start, it.end))
        }
        // How far to the right the text goes: a line that ends before is a paragraph's last
        val paragraphs = mutableListOf<MutableList<Line>>()
        for (line in lines) {
            val previous = paragraphs.lastOrNull()?.last()
            val edge = lines.filter { it.left < line.right && it.right > line.left }.maxOf { it.right }
            if (previous == null || startsParagraph(page, previous, line, edge)) paragraphs += mutableListOf(line)
            else paragraphs.last() += line
        }
        return paragraphs.mapIndexed { index, joined -> join(page, index, joined) }
    }

    /**
     * Without a page's first and last paragraphs that the page read before it has there too, but
     * for their numbers: headers and footers.
     */
    fun <T : SpokenBlock> withoutRunning(page: List<T>, previous: List<T>?): List<T> {
        if (previous == null || page.size < 2) return page
        fun same(one: T?, other: T?) = one != null && other != null && one.text.length <= HEADER_LENGTH &&
            one.text.filterNot { it.isDigit() } == other.text.filterNot { it.isDigit() }
        val first = if (same(page.first(), previous.firstOrNull())) 1 else 0
        val last = if (same(page.last(), previous.lastOrNull())) 1 else 0
        return page.subList(first, maxOf(first, page.size - last))
    }

    /** The paragraph (its id) and the place in its text of a character of the page's text, or of the one after it. */
    fun at(paragraphs: List<PageParagraph>, index: Int): Pair<String, Int>? {
        val near = paragraphs.minByOrNull { paragraph ->
            val first = paragraph.places.first()
            val last = paragraph.places.last()
            if (index < first) first - index else maxOf(0, index - last)
        } ?: return null
        return near.id to (near.places.indexOfFirst { it >= index }.takeIf { it >= 0 } ?: 0)
    }

    private const val HEADER_LENGTH = 200

    private fun lines(page: PageText): List<Line> {
        val lines = mutableListOf<Line>()
        var start = 0
        for (end in 0..page.text.length) {
            if (end < page.text.length && page.text[end] != '\n') continue
            val seen = (start until end).filter { page.right(it) > page.left(it) && !page.text[it].isWhitespace() }
            if (seen.isNotEmpty()) lines += Line(
                seen.first(), seen.last() + 1, seen.minOf { page.left(it) }, seen.minOf { page.top(it) },
                seen.maxOf { page.right(it) }, seen.maxOf { page.bottom(it) }
            )
            start = end + 1
        }
        return lines
    }

    private fun startsParagraph(page: PageText, previous: Line, line: Line, edge: Float): Boolean {
        val text = page.text.substring(line.start, line.end)
        if (ITEM.matches(text)) return true
        // Another size: a title, or the text after it
        if (maxOf(previous.height, line.height) > 1.3f * minOf(previous.height, line.height)) return true
        val goesOn = page.text[previous.end - 1] !in ".:;!?…"
        val up = line.bottom <= previous.top
        // The next column or beside it (a table's cells are apart)
        if (up || line.top < previous.bottom - previous.height / 2) return !goesOn || !(up && text[0].isLowerCase())
        if (line.top - previous.bottom > 0.9f * previous.height) return true
        val short = previous.right < edge - 3 * previous.height
        return if (goesOn) short && !text[0].isLowerCase() && page.text[previous.end - 1] !in HYPHENS else short || line.left > previous.left + previous.height / 2
    }

    private fun join(page: PageText, index: Int, lines: List<Line>): PageParagraph {
        val text = StringBuilder()
        val places = mutableListOf<Int>()
        for ((i, line) in lines.withIndex()) {
            if (i > 0) {
                val cut = text.length > 1 && text.last() in HYPHENS && text[text.length - 2].isLetter()
                when {
                    cut && page.text[line.start].isLowerCase() -> {
                        text.setLength(text.length - 1)
                        places.removeAt(places.size - 1)
                    }
                    cut -> Unit
                    else -> {
                        text.append(' ')
                        places += line.start
                    }
                }
            }
            for (place in line.start until line.end) {
                text.append(page.text[place])
                places += place
            }
        }
        return PageParagraph("$index", text.toString(), places.toIntArray(), lines.minOf { it.top }.toDouble(), lines.maxOf { it.bottom }.toDouble())
    }
}
