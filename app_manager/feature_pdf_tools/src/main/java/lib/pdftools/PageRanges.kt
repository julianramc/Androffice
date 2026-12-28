package lib.pdftools

/** Pages as people write them: "1-3, 5". */
internal object PageRanges {

    private val RANGE = Regex("(\\d*)-(\\d*)|\\d+")

    /** The pages of [text] (from 1), all of them if it's empty, or null if it's wrong or a page isn't there. */
    fun parse(text: String, pageCount: Int): Set<Int>? {
        val pages = sortedSetOf<Int>()
        val ranges = text.replace(Regex("\\s*-\\s*"), "-").split(Regex("[\\s,;]+")).filter { it.isNotEmpty() }
        if (ranges.isEmpty()) return (1..pageCount).toSet()
        for (range in ranges) {
            if (range == "-" || !RANGE.matches(range)) return null
            val first = range.substringBefore('-').ifEmpty { "1" }.toIntOrNull() ?: return null
            val last = range.substringAfter('-').ifEmpty { pageCount.toString() }.toIntOrNull() ?: return null
            if (first < 1 || last > pageCount || first > last) return null
            pages += first..last
        }
        return pages
    }

    /** What [parse] reads as [pages]: nothing if they are all of them. */
    fun format(pages: Set<Int>, pageCount: Int): String {
        if (pages.size >= pageCount) return ""
        val ranges = mutableListOf<IntRange>()
        for (page in pages.sorted()) {
            val last = ranges.lastOrNull()
            if (last != null && last.last == page - 1) ranges[ranges.lastIndex] = last.first..page else ranges += page..page
        }
        return ranges.joinToString(", ") { if (it.first == it.last) "${it.first}" else "${it.first}-${it.last}" }
    }
}
