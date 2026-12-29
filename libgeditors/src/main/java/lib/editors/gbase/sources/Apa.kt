package lib.editors.gbase.sources

import java.text.Collator
import java.util.Locale

/** A piece of a reference. */
data class Piece(val text: String, val isItalic: Boolean = false)

/** Citations and references as the 7th edition of APA has them, in Spanish or in English. */
class Apa(locale: Locale) {

    private val isSpanish = locale.language == "es"
    private val and = if (isSpanish) "y" else "&"
    private val undated = if (isSpanish) "s. f." else "n.d."
    private val order = Collator.getInstance(locale).apply { strength = Collator.SECONDARY }

    /** What goes in the text: who and when, and the [pages] it is from. */
    fun citation(source: Source, pages: String = ""): String {
        val authors = authorsOf(source.authors)
        val who = when (authors.size) {
            0 -> "“${source.title.trim().split(Regex("\\s+")).take(TITLE_WORDS).joinToString(" ").trimEnd('.', ',')}”"
            1 -> authors[0].last
            2 -> "${authors[0].last} $and ${authors[1].last}"
            else -> "${authors[0].last} et al."
        }
        val where = pages.trim()
        val place = if (where.isEmpty()) "" else (if (where.any { it == '-' || it == '–' || it == ',' }) ", pp. " else ", p. ") + where
        return "($who, ${source.year.ifBlank { undated }}$place)"
    }

    /** What goes in the list of references. */
    fun reference(source: Source): List<Piece> {
        val pieces = mutableListOf<Piece>()
        val title = source.title.trim().trimEnd('.')
        val authors = authorsOf(source.authors)
        val year = "(${source.year.ifBlank { undated }}). "
        val isPart = source.kind == SourceKind.ARTICLE
        // Without an author, its title goes first
        if (authors.isEmpty()) {
            pieces += Piece(title, isItalic = !isPart)
            pieces += Piece(". $year")
        } else {
            val names = namesOf(authors)
            pieces += Piece((if (names.endsWith('.')) names else "$names.") + " $year")
            pieces += Piece(title, isItalic = !isPart)
            pieces += Piece(". ")
        }
        if (isPart) {
            pieces += Piece(source.within, isItalic = true)
            if (source.volume.isNotBlank()) {
                pieces += Piece(", ")
                pieces += Piece(source.volume, isItalic = true)
            }
            if (source.issue.isNotBlank()) pieces += Piece((if (source.volume.isBlank()) ", " else "") + "(${source.issue})")
            if (source.pages.isNotBlank()) pieces += Piece(", ${source.pages}")
            pieces += Piece(". ")
        } else {
            val from = listOf(source.within, source.publisher).filter { it.isNotBlank() && it != authors.singleOrNull()?.last }.distinct()
            for (name in from) pieces += Piece("${name.trimEnd('.')}. ")
        }
        if (source.url.isNotBlank()) pieces += Piece(source.url.trim())
        return pieces.fold(mutableListOf<Piece>()) { joined, piece ->
            val last = joined.lastOrNull()
            if (piece.text.isEmpty()) Unit
            else if (last != null && last.isItalic == piece.isItalic) joined[joined.lastIndex] = Piece(last.text + piece.text, last.isItalic)
            else joined += piece
            joined
        }.also { joined -> joined.lastOrNull()?.let { joined[joined.lastIndex] = it.copy(text = it.text.trimEnd()) } }
    }

    private fun namesOf(authors: List<Author>): String {
        val names = authors.map { author -> if (author.first.isEmpty()) author.last else "${author.last}, ${initials(author.first)}" }
        return if (names.size == 1) names[0] else names.dropLast(1).joinToString(", ") + ", $and " + names.last()
    }

    // Ana María: A. M.; Jean-Paul: J.-P.
    private fun initials(first: String) = first.split(' ').filter { it.isNotEmpty() }
        .joinToString(" ") { name -> name.split('-').filter { it.isNotEmpty() }.joinToString("-") { "${it.first().uppercaseChar()}." } }

    /** In the order of the list; those of the same people and year are told apart by a letter after it. */
    fun apart(sources: List<Source>): List<Source> {
        fun who(source: Source) = authorsOf(source.authors).joinToString(" ") { "${it.last} ${it.first}" }.ifEmpty { source.title }
        val sorted = sources.sortedWith { a, b ->
            order.compare(who(a), who(b)).takeIf { it != 0 } ?: a.year.compareTo(b.year).takeIf { it != 0 } ?: order.compare(a.title, b.title)
        }
        val same = sorted.groupBy { who(it) to it.year }
        return sorted.map { source ->
            val group = same.getValue(who(source) to source.year)
            if (group.size < 2) source
            else source.copy(year = if (source.year.isBlank()) "$undated-${'a' + group.indexOf(source)}" else source.year + ('a' + group.indexOf(source)))
        }
    }

    private companion object {
        const val TITLE_WORDS = 4
    }
}
