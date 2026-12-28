package lib.pdftools

import java.io.File

/** A page on the light table: the [page] (from 1) of the file [item], turned to the right by [turn] degrees; [item] 0 is a blank one. */
internal data class Sheet(val id: Int, val item: Int, val page: Int, val turn: Int = 0) {
    val isBlank get() = item == BLANK

    companion object {
        const val BLANK = 0
    }
}

/**
 * The pages of all the files side by side, in the order they'll have. [chosen]: the ids of those
 * the actions are for. [cuts]: the ids of those where a new PDF begins.
 */
internal data class LightTable(
    val sheets: List<Sheet> = emptyList(),
    val chosen: Set<Int> = emptySet(),
    private val cuts: Set<Int> = emptySet(),
    private val lastId: Int = 0
) {

    /** With the pages of one more file at the end, or before those of the files in [after]. */
    fun added(item: Int, pageCount: Int, after: Set<Int> = emptySet()): LightTable {
        val at = sheets.indexOfFirst { it.item in after }.takeIf { it >= 0 } ?: sheets.size
        val pages = (1..pageCount).map { Sheet(lastId + it, item, it) }
        return copy(sheets = sheets.take(at) + pages + sheets.drop(at), lastId = lastId + pageCount)
    }

    fun without(item: Int) = keeping { it.item != item }

    /** With the page put in the place [to]. */
    fun moved(id: Int, to: Int): LightTable {
        val from = sheets.indexOfFirst { it.id == id }
        val place = to.coerceIn(0, maxOf(0, sheets.lastIndex))
        return if (from < 0 || from == place) this else copy(sheets = sheets.toMutableList().apply { add(place, removeAt(from)) })
    }

    /**
     * With the other chosen pages around the page [id], which was dragged, if it is one of them: in the
     * order they had [before] it was.
     */
    fun gathered(id: Int, before: LightTable): LightTable {
        if (id !in chosen) return this
        val together = before.sheets.filter { it.id in chosen }
        val (rest, at) = sheets.filter { it.id !in chosen } to sheets.takeWhile { it.id != id }.count { it.id !in chosen }
        return copy(sheets = rest.take(at) + together + rest.drop(at))
    }

    fun toggled(id: Int) = when {
        id in chosen -> copy(chosen = chosen - id)
        sheets.any { it.id == id } -> copy(chosen = chosen + id)
        else -> this
    }

    fun allChosen() = copy(chosen = sheets.mapTo(mutableSetOf()) { it.id })

    fun noneChosen() = copy(chosen = emptySet())

    /** The pages of a file and no others: all, or those with the numbers in [pages]; none if they already were. */
    fun fileChosen(item: Int, pages: Set<Int>? = null): LightTable {
        val ids = sheets.filter { it.item == item && (pages == null || it.page in pages) }.mapTo(mutableSetOf()) { it.id }
        return copy(chosen = if (ids == chosen) emptySet() else ids)
    }

    /** The chosen pages, or all of them, a quarter of a turn more to the right. */
    fun turned() = copy(sheets = sheets.map { if (chosen.isEmpty() || it.id in chosen) it.copy(turn = (it.turn + 90) % 360) else it })

    fun withoutChosen() = if (chosen.isEmpty()) this else keeping { it.id !in chosen }

    // A new PDF that began with a page that goes begins with the next one
    private fun keeping(stays: (Sheet) -> Boolean): LightTable {
        val left = mutableListOf<Sheet>()
        val cutsLeft = mutableSetOf<Int>()
        var begins = false
        for (sheet in sheets) {
            begins = begins || sheet.id in cuts
            if (!stays(sheet)) continue
            if (begins && left.isNotEmpty()) cutsLeft += sheet.id
            begins = false
            left += sheet
        }
        return copy(sheets = left, cuts = cutsLeft, chosen = chosen.filterTo(mutableSetOf()) { id -> left.any { it.id == id } })
    }

    /** With a blank page after the last chosen one, or at the end. */
    fun withBlank(): LightTable {
        val at = sheets.indexOfLast { it.id in chosen }.let { if (it < 0) sheets.size else it + 1 }
        return copy(sheets = sheets.take(at) + Sheet(lastId + 1, Sheet.BLANK, 0) + sheets.drop(at), lastId = lastId + 1)
    }

    /** A new PDF begins with the first of the chosen pages, or no longer does. They are let go. */
    fun cut(): LightTable {
        val id = sheets.firstOrNull { it.id in chosen }?.id ?: return this
        return copy(cuts = if (id in cuts) cuts - id else cuts + id, chosen = emptySet())
    }

    /** Whether a new PDF, not the first one, begins with that page. */
    fun isCut(id: Int) = id in cuts && sheets.firstOrNull()?.id != id

    /** The pages of each new PDF. */
    fun parts(): List<List<Sheet>> {
        val parts = mutableListOf<MutableList<Sheet>>()
        for (sheet in sheets) {
            if (parts.isEmpty() || sheet.id in cuts) parts += mutableListOf<Sheet>()
            parts.last() += sheet
        }
        return parts
    }

    /** What sharing gives to another app of these pages and the [items] they are of; null while one of them can't go. */
    fun delivery(items: List<PdfItem>): Delivery? {
        val apart = items.filter { it.lock != null }
        if (sheets.isEmpty() && apart.isEmpty() || apart.any { it.lock?.isAuthors != true || it.apart == null }) return null
        val parts = parts()
        val first = sheets.firstNotNullOfOrNull { sheet -> items.find { it.id == sheet.item } }?.name.orEmpty()
        val name = first.replace(Regex("\\.(pdf|jpe?g|png|webp|heic|heif|gif|bmp)$", RegexOption.IGNORE_CASE), "")
        return Delivery(parts, if (parts.size == 1) listOf("$name.pdf") else parts.indices.map { "$name ${it + 1}.pdf" }, apart)
    }
}

/**
 * What is given to another app: a PDF of each of the [parts], with its name, and the files that go
 * [apart] as their author doesn't let them be with others.
 */
internal class Delivery(val parts: List<List<Sheet>>, val names: List<String>, val apart: List<PdfItem>)

/** For [PdfBuilder]: a page of the [file], or a blank one. A picture is a page of its own. */
internal class PageSource(val file: File?, val page: Int, val turn: Int = 0, val isPicture: Boolean = false)

internal fun List<Sheet>.sources(items: List<PdfItem>): List<PageSource> = mapNotNull { sheet ->
    val item = items.find { it.id == sheet.item }
    if (item == null && !sheet.isBlank) null else PageSource(item?.file, sheet.page, sheet.turn, item?.isPicture == true)
}
