package lib.editors.gbase.ui.speech

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorEngine
import lib.editors.base.engine.PageText
import lib.editors.base.engine.PagedDocument
import lib.editors.base.engine.SelectionArea
import lib.editors.gbase.speech.PageParagraph
import lib.editors.gbase.speech.PageParagraphs
import lib.editors.gbase.speech.Reading
import lib.editors.gbase.speech.Sentence
import lib.editors.gbase.speech.SheetRows
import lib.editors.gbase.speech.SpokenBlock
import lib.editors.gbase.speech.SpokenRow
import lib.editors.gbase.ui.activities.lineAreas
import lib.editors.gbase.ui.views.DocumentView
import lib.editors.gbase.ui.views.SheetView

/** What is read aloud: its text, where to start, and how it is shown while it is read. */
internal interface SpeechSource : Reading.Source {
    suspend fun start(): Reading.Start
    /** Marks the sentence and its [word]; [jumped]: also when it is out of sight. */
    suspend fun show(sentence: Sentence, word: IntRange?, jumped: Boolean)
    fun clear()
    suspend fun close() = Unit
}

/** Documents and presentations, from the editor. [cursor]: it starts there, not at what is seen. */
internal class DocumentSpeech(
    private val document: () -> EditorDocument?, private val view: DocumentView, private val isPresentation: Boolean, private val cursor: () -> Boolean
) : SpeechSource {

    override suspend fun pageCount() = ask { pageCount } ?: 0

    override suspend fun blocks(page: Int) =
        ask { speechBlocks(page) }.orEmpty().map { SpokenBlock(it.id, it.text, it.label, it.top, it.bottom) }

    override suspend fun pageOf(id: String) = ask { speechPage(id) }

    override suspend fun start(): Reading.Start {
        val start = if (cursor()) ask { speechStart() } else null
        if (start != null && start.id.isNotEmpty()) return Reading.Start(start.page, start.id, start.offset)
        // A slide is read from its start
        if (isPresentation) return Reading.Start(view.visibleCenter()?.first ?: 0)
        val (page, top) = view.visibleTop()
        return Reading.Start(page, top = top)
    }

    private var shown: Sentence? = null
    private var areas: List<SelectionArea> = emptyList()

    override suspend fun show(sentence: Sentence, word: IntRange?, jumped: Boolean) {
        if (sentence !== shown || word == null) {
            areas = areas(sentence, sentence.start, sentence.end)
            shown = sentence
        }
        view.showSpoken(areas, if (word == null) emptyList() else areas(sentence, word.first, word.last + 1), jumped)
    }

    override fun clear() = view.showSpoken(emptyList(), emptyList(), jumped = false)

    private suspend fun areas(sentence: Sentence, start: Int, end: Int) = ask { speechAreas(sentence.page, sentence.block.id, start, end) }.orEmpty()

    private suspend fun <T> ask(what: EditorDocument.() -> T): T? = withContext(EditorEngine.dispatcher) {
        document()?.let { runCatching { it.what() }.getOrNull() }
    }
}

/** PDF, XPS and DjVu files, by the lines of their pages. [opened] for the reading alone, it is closed after it. */
internal class PagesSpeech(
    private val document: () -> PagedDocument?, private val opened: PagedDocument?, private val view: DocumentView,
    private val selection: () -> SelectionArea?
) : SpeechSource {

    private val pages = mutableMapOf<Int, Pair<PageText, List<PageParagraph>>?>()

    override suspend fun pageCount() = withContext(EditorEngine.dispatcher) { runCatching { document()?.pageCount }.getOrNull() } ?: 0

    override suspend fun blocks(page: Int): List<SpokenBlock> {
        val own = page(page)?.second.orEmpty()
        return PageParagraphs.withoutRunning(own, if (page > 0) page(page - 1)?.second else null)
    }

    private suspend fun page(page: Int) = pages.getOrPut(page) {
        withContext(EditorEngine.dispatcher) {
            runCatching {
                val file = document() ?: return@runCatching null
                file.pageText(page)?.let { it to PageParagraphs.of(it, file.pageSize(page).heightMm) }
            }.getOrNull()
        }
    }

    override suspend fun start(): Reading.Start {
        val selected = selection()
        if (selected != null) {
            val (text, paragraphs) = page(selected.page) ?: return Reading.Start(selected.page)
            val points = selected.points
            // Just inside the selection's first line
            val index = text.indexAt(points[0].toFloat() + 0.5f, ((points[1] + points[7]) / 2).toFloat())
            val at = PageParagraphs.at(paragraphs, index)
            return if (at == null) Reading.Start(selected.page) else Reading.Start(selected.page, at.first, at.second)
        }
        val (page, top) = view.visibleTop()
        return Reading.Start(page, top = top)
    }

    override suspend fun show(sentence: Sentence, word: IntRange?, jumped: Boolean) {
        val text = page(sentence.page)?.first ?: return
        fun areas(start: Int, end: Int): List<SelectionArea> {
            val places = (sentence.block as? PageParagraph)?.places ?: return emptyList()
            if (start >= end || end > places.size) return emptyList()
            return lineAreas(sentence.page, text, places[start], places[end - 1])
        }
        view.showSpoken(areas(sentence.start, sentence.end), if (word == null) emptyList() else areas(word.first, word.last + 1), jumped)
    }

    override fun clear() = view.showSpoken(emptyList(), emptyList(), jumped = false)

    override suspend fun close() {
        withContext(NonCancellable + EditorEngine.dispatcher) { opened?.close() }
    }
}

/** The active sheet, row by row, or the cells selected. */
internal class SheetSpeech(private val document: () -> EditorDocument?, private val view: SheetView) : SpeechSource {

    private var range: lib.editors.base.engine.SpeechRange? = null

    private suspend fun range() = range ?: ask { speechRange() }?.also { range = it }

    override suspend fun pageCount() = range()?.let { SheetRows.parts(it.r1, it.r2) } ?: 0

    override suspend fun blocks(page: Int): List<SpokenBlock> {
        val cells = range() ?: return emptyList()
        val rows = SheetRows.rows(page, cells.r1, cells.r2)
        return ask { speechRows(rows.first, rows.last, cells.c1, cells.c2) }.orEmpty().map { SpokenRow(it.row, it.cells) }
    }

    override suspend fun start(): Reading.Start {
        val cells = range() ?: return Reading.Start()
        // The next row with text, if the first one has none
        val part = SheetRows.partOf(cells.row, cells.r1)
        val row = blocks(part).firstOrNull { it.id.toInt() >= cells.row } ?: return Reading.Start(part + 1)
        return Reading.Start(part, row.id)
    }

    override suspend fun show(sentence: Sentence, word: IntRange?, jumped: Boolean) {
        val row = sentence.block as? SpokenRow ?: return
        view.showSpoken(row.row, row.columns, row.columnAt(word?.first ?: sentence.start), jumped)
    }

    override fun clear() = view.showSpoken(-1, emptyList(), -1, jumped = false)

    private suspend fun <T> ask(what: EditorDocument.() -> T): T? = withContext(EditorEngine.dispatcher) {
        document()?.let { runCatching { it.what() }.getOrNull() }
    }
}
