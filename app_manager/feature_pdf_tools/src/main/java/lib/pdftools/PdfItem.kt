package lib.pdftools

import java.io.File

/** Why a PDF can't be used yet. */
internal enum class Lock {
    /** It opens with a password. */
    PASSWORD,
    /** The one that was given isn't it. */
    WRONG,
    /** Its author doesn't let it be taken apart without theirs. */
    AUTHOR,
    /** The one that was given isn't the author's. */
    WRONG_AUTHOR;

    val isAuthors get() = this == AUTHOR || this == WRONG_AUTHOR
    val isWrong get() = this == WRONG || this == WRONG_AUTHOR
}

/**
 * One of the files for a new PDF. [pages]: which of them, as the user writes it. [turns]: how many
 * degrees each page was turned to the right. A picture is a page of its own. [apart]: a copy that opens
 * without a password, of one whose author doesn't let it be with others.
 */
internal data class PdfItem(
    val id: Int,
    val name: String,
    val file: File,
    val pageCount: Int,
    val isPicture: Boolean = false,
    val pages: String = "",
    val turns: Map<Int, Int> = emptyMap(),
    val lock: Lock? = null,
    val apart: File? = null
) {
    /** Null if they are written wrong. */
    val chosen: Set<Int>? = PageRanges.parse(pages, pageCount)

    val isValid get() = lock == null && chosen != null

    fun turn(page: Int): Int = turns[page] ?: 0

    /** A quarter of a turn more to the right for the [page], or for all of them. */
    fun turned(page: Int? = null): PdfItem {
        val pages = if (page == null) 1..pageCount else page..page
        return copy(turns = (turns + pages.map { it to (turn(it) + 90) % 360 }).filterValues { it != 0 })
    }

    /** Without the [page], or with it again. One of them always stays. */
    fun toggled(page: Int): PdfItem {
        val before = chosen ?: (1..pageCount).toSet()
        val after = if (page in before) before - page else before + page
        return if (after.isEmpty()) this else copy(pages = PageRanges.format(after, pageCount))
    }

    /** After trying a password, which left it with [result]. */
    fun tried(result: Lock?): PdfItem = copy(lock = if (result != null && lock?.isAuthors == true) Lock.WRONG_AUTHOR else result)

    fun source(): PdfSource? = when {
        !isValid -> null
        isPicture -> PdfSource.Picture(file, turn(1))
        else -> PdfSource.Pages(file, chosen.orEmpty(), turns)
    }
}

/** With the one with that [id] moved [by] places, if there are so many. */
internal fun List<PdfItem>.moved(id: Int, by: Int): List<PdfItem> {
    val from = indexOfFirst { it.id == id }
    val to = from + by
    return if (from < 0 || to !in indices) this else toMutableList().apply { add(to, removeAt(from)) }
}

/**
 * What is given to another app: a PDF called [name] of the ones that can be [together], if any,
 * and the ones that go [apart] as their author doesn't let them be with others.
 */
internal class Delivery(val together: List<PdfItem>, val apart: List<PdfItem>) {
    val name: String get() = together.firstOrNull()?.name.orEmpty().replace(Regex("\\.(pdf|jpe?g|png|webp|heic|heif|gif|bmp)$", RegexOption.IGNORE_CASE), "") + ".pdf"
}

/** Null if there are none, or while one of them can't go. */
internal fun List<PdfItem>.delivery(): Delivery? {
    val (together, others) = partition { it.isValid }
    return if (isEmpty() || others.any { it.lock?.isAuthors != true || it.apart == null }) null else Delivery(together, others)
}
