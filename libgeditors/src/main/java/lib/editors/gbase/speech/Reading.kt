package lib.editors.gbase.speech

/**
 * The order in which a document is read: sentence by sentence, over its pages, back and forth.
 * Pages are read when they are needed, and again after the document changed ([changed]).
 */
internal class Reading(private val source: Source) {

    interface Source {
        /** It may grow: long documents are laid out while they are read. */
        suspend fun pageCount(): Int
        suspend fun blocks(page: Int): List<SpokenBlock>
        /** The page that a block is on now, if it isn't where it was. */
        suspend fun pageOf(id: String): Int? = null
    }

    /**
     * Where to start: at [offset] in the block [id] of [page] (the cursor), or without one at the
     * first block that is seen below [top] (mm).
     */
    class Start(val page: Int = 0, val id: String = "", val offset: Int = 0, val top: Double = 0.0)

    private val pages = mutableMapOf<Int, List<SpokenBlock>>()

    /** The document was edited: its text is read again, going on where it was. */
    fun changed() = pages.clear()

    /** The sentence at [start] or the next one; the document's first when nothing follows; null without any text. */
    suspend fun first(start: Start): Sentence? {
        val blocks = blocks(start.page)
        val at = blocks.indexOfFirst { it.id == start.id && start.id.isNotEmpty() }
        val found = if (at >= 0) {
            sentences(start.page, at).firstOrNull { it.end > start.offset } ?: following(start.page, at + 1)
        } else {
            // One that is cut by the screen's top is read from its start
            val seen = blocks.indexOfFirst { it.bottom > start.top || start.top == 0.0 }
            if (seen >= 0) following(start.page, seen) else following(start.page + 1, 0)
        }
        return found ?: following(0, 0)
    }

    /** Text from [sentence] on, some [length] characters of it if there are, to know its language. */
    suspend fun sample(sentence: Sentence, length: Int): String {
        val text = StringBuilder()
        var index = sentence.index
        for (page in sentence.page until source.pageCount()) {
            for (block in blocks(page).drop(index)) {
                if (text.length >= length) return text.toString()
                if (text.isNotEmpty()) text.append('\n')
                text.append(block.text)
            }
            index = 0
        }
        return text.toString()
    }

    suspend fun after(sentence: Sentence): Sentence? {
        // Deleted: what is in its place now
        val (at, index) = locate(sentence) ?: return following(sentence.page, sentence.index)
        return sentences(at, index).firstOrNull { it.start >= sentence.end } ?: following(at, index + 1)
    }

    suspend fun before(sentence: Sentence): Sentence? {
        val place = locate(sentence)
        if (place != null) sentences(place.first, place.second).lastOrNull { it.start < sentence.start }?.let { return it }
        val (at, own) = place ?: (sentence.page to sentence.index)
        var index = own - 1
        for (page in minOf(at, source.pageCount() - 1) downTo 0) {
            if (page != at) index = Int.MAX_VALUE
            for (block in minOf(index, blocks(page).size - 1) downTo 0) sentences(page, block).lastOrNull()?.let { return it }
        }
        return null
    }

    private suspend fun following(page: Int, index: Int): Sentence? {
        var from = index
        var at = page
        while (at < source.pageCount()) {
            for (block in from until blocks(at).size) sentences(at, block).firstOrNull()?.let { return it }
            from = 0
            at++
        }
        return null
    }

    // The page and place of its block now
    private suspend fun locate(sentence: Sentence): Pair<Int, Int>? {
        val id = sentence.block.id
        if (blocks(sentence.page).getOrNull(sentence.index)?.id == id) return sentence.page to sentence.index
        val index = blocks(sentence.page).indexOfFirst { it.id == id }
        if (index >= 0) return sentence.page to index
        val page = source.pageOf(id) ?: return null
        return blocks(page).indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { page to it }
    }

    private suspend fun sentences(page: Int, index: Int): List<Sentence> {
        val block = blocks(page)[index]
        return Sentences.of(block.text).map { Sentence(page, index, block, it.first, it.last + 1) }
    }

    private suspend fun blocks(page: Int): List<SpokenBlock> =
        pages[page] ?: (if (page in 0 until source.pageCount()) source.blocks(page) else emptyList()).also { pages[page] = it }
}
