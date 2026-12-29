package lib.editors.gbase.sources

/** What a source is; [key] is its name in Office files. */
enum class SourceKind(val key: String) { BOOK("Book"), ARTICLE("JournalArticle"), SITE("InternetSite"), REPORT("Report") }

/** A book, an article or a page of the web cited in a document, by its [tag]. [within]: the journal or the site it is in. */
data class Source(
    val tag: String,
    val kind: SourceKind,
    /** As one writes them: "Pérez, Ana; Gómez, Luis", or the name of an institution. */
    val authors: String,
    val year: String,
    val title: String,
    val within: String = "",
    val volume: String = "",
    val issue: String = "",
    val pages: String = "",
    val publisher: String = "",
    val url: String = ""
)

/** A person, or an institution, which has no [first] name. */
data class Author(val last: String, val first: String)

/** The authors of a source; the ones without a comma are institutions. */
fun authorsOf(text: String): List<Author> = text.split(';').map { it.trim() }.filter { it.isNotEmpty() }
    .map { name -> Author(name.substringBefore(',').trim(), name.substringAfter(',', "").trim()) }

/** A name for a new source, as Word makes them: the first letters of its author and its year. */
fun newTag(source: Source, used: Set<String>): String {
    val name = authorsOf(source.authors).firstOrNull()?.last ?: source.title
    val base = name.filter { it.isLetter() }.take(3).replaceFirstChar { it.uppercase() }.let { it.take(1) + it.drop(1).lowercase() }.ifEmpty { "Src" } + source.year.takeLast(2)
    return if (base !in used) base else generateSequence(1) { it + 1 }.map { "$base$it" }.first { it !in used }
}
