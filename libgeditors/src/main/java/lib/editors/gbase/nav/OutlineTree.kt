package lib.editors.gbase.nav

import lib.editors.base.engine.OutlineItem

/** A document's headings as a tree, whose chapters can be folded. */
class OutlineTree(items: List<OutlineItem> = emptyList()) {

    /** [heading]: which one it is, from 1; [depth]: how far in it goes, without the levels that were skipped. */
    data class Row(val item: OutlineItem, val heading: Int, val depth: Int, val hasChildren: Boolean, val isFolded: Boolean)

    // By the engine's number of the heading
    private val folded = mutableSetOf<Int>()

    /** After a change of the document, the folded chapters stay so. */
    var items: List<OutlineItem> = items
        set(value) {
            field = value
            folded.retainAll(value.map { it.index }.toSet())
        }

    private fun hasChildren(position: Int) = items.getOrNull(position + 1)?.let { it.level > items[position].level } == true

    private val parents get() = items.indices.filter(::hasChildren).map { items[it].index }

    val isAllFolded: Boolean get() = parents.let { it.isNotEmpty() && folded.containsAll(it) }

    fun toggle(index: Int) {
        if (!folded.remove(index)) folded += index
    }

    fun foldAll() {
        folded += parents
    }

    fun unfoldAll() = folded.clear()

    /** Those to show, without what is in folded chapters. */
    fun rows(): List<Row> {
        val above = ArrayDeque<OutlineItem>()
        return items.mapIndexedNotNull { position, item ->
            while (above.isNotEmpty() && above.last().level >= item.level) above.removeLast()
            val isHidden = above.any { it.index in folded }
            val row = Row(item, item.level + 1, above.size, hasChildren(position), item.index in folded)
            above.addLast(item)
            row.takeIf { !isHidden }
        }
    }

    /** The chapter seen on [page]; null before the first one. Those not laid out yet have no page. */
    fun current(page: Int): OutlineItem? = items.lastOrNull { it.page in 0..page }

    /** The heading that shows for the one with [index]: itself, or the outermost folded chapter it is in. */
    fun shownFor(index: Int): Int {
        val above = ArrayDeque<OutlineItem>()
        for (item in items) {
            while (above.isNotEmpty() && above.last().level >= item.level) above.removeLast()
            if (item.index == index) return above.firstOrNull { it.index in folded }?.index ?: index
            above.addLast(item)
        }
        return index
    }
}
