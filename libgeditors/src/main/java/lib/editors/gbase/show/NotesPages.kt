package lib.editors.gbase.show

import kotlin.math.min

/**
 * Pages with a slide each and its notes below, as handouts: sizes in points, of A4. Notes that
 * don't fit go on on another page. Without Android's classes.
 */
class NotesPages(slideAspect: Double) {

    val width = 595
    val height = 842
    val margin = 48
    val textWidth = width - 2 * margin

    // Slides upright leave room for the notes too
    val slideHeight = min(textWidth / slideAspect, height * 0.45).toInt()
    val slideWidth = min(textWidth.toDouble(), slideHeight * slideAspect).toInt()

    /** Where the notes begin, under the slide and on a page of their own. */
    val notesTop = margin + slideHeight + 24
    val bottom = height - margin

    /**
     * The lines of the notes on each page, by the [bottoms] of the lines (from the text's top): the
     * first page's range is empty when not even a line fits under the slide.
     */
    fun split(bottoms: List<Int>): List<IntRange> {
        val pages = mutableListOf<IntRange>()
        var first = 0
        var room = bottom - notesTop
        do {
            val top = if (first == 0) 0 else bottoms[first - 1]
            var end = first
            while (end < bottoms.size && bottoms[end] - top <= room) end++
            // A line higher than a page goes there all the same
            if (end == first && end < bottoms.size && pages.isNotEmpty()) end++
            pages += first until end
            first = end
            room = bottom - margin
        } while (first < bottoms.size)
        return pages
    }
}
