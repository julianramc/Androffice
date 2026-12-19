package lib.search

import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * The text of Office (docx, xlsx, pptx) and OpenDocument files, read from the XML inside them,
 * without the editors: paragraphs and rows on their own lines.
 */
object OfficeText {

    /** Enough to find a document by its words; the rest of a long one isn't read. */
    const val LIMIT = 300_000
    /** Parts larger than this aren't read: they would take too much memory. */
    private const val MAX_PART = 20L * 1024 * 1024

    private val PARAGRAPHS = setOf("p", "h", "row", "si")
    private val ROW = Regex("<(?:\\w+:)?row\\b[^>]*>(.*?)</(?:\\w+:)?row>", RegexOption.DOT_MATCHES_ALL)
    private val CELL = Regex("<(?:\\w+:)?c\\b([^>]*?)(?:/>|>(.*?)</(?:\\w+:)?c>)", RegexOption.DOT_MATCHES_ALL)
    private val CELL_TYPE = Regex("\\bt=\"([^\"]*)\"")
    private val VALUE = Regex("<(?:\\w+:)?v>(.*?)</(?:\\w+:)?v>", RegexOption.DOT_MATCHES_ALL)
    private val SHARED = Regex("<(?:\\w+:)?si\\b[^>]*>(.*?)</(?:\\w+:)?si>", RegexOption.DOT_MATCHES_ALL)
    private val SLIDE = Regex("ppt/slides/slide(\\d+)\\.xml")
    private val SHEET = Regex("xl/worksheets/sheet(\\d+)\\.xml")

    fun read(kind: Kind, input: InputStream, limit: Int = LIMIT): String {
        val parts = mutableMapOf<String, String>()
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (wanted(kind, entry.name) && entry.size <= MAX_PART) {
                    parts[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                }
            }
        }
        val text = when (kind) {
            Kind.DOCX -> parts["word/document.xml"]?.let(::xmlText).orEmpty()
            Kind.ODF -> parts["content.xml"]?.let(::xmlText).orEmpty()
            Kind.PPTX -> numbered(parts, SLIDE).joinToString("\n") { xmlText(it) }
            Kind.XLSX -> {
                val shared = parts["xl/sharedStrings.xml"]?.let { xml -> SHARED.findAll(xml).map { xmlText(it.groupValues[1]) }.toList() }.orEmpty()
                numbered(parts, SHEET).joinToString("\n") { sheet(it, shared) }
            }
            else -> ""
        }
        return text.trim().take(limit)
    }

    private fun wanted(kind: Kind, name: String) = when (kind) {
        Kind.DOCX -> name == "word/document.xml"
        Kind.ODF -> name == "content.xml"
        Kind.PPTX -> SLIDE.matches(name)
        Kind.XLSX -> name == "xl/sharedStrings.xml" || SHEET.matches(name)
        else -> false
    }

    // Slides and sheets in their order: 1, 2, ..., 10
    private fun numbered(parts: Map<String, String>, name: Regex): List<String> =
        parts.mapNotNull { (path, xml) -> name.matchEntire(path)?.let { it.groupValues[1].toInt() to xml } }
            .sortedBy { it.first }
            .map { it.second }

    private fun sheet(xml: String, shared: List<String>): String = ROW.findAll(xml).joinToString("\n") { row ->
        CELL.findAll(row.groupValues[1]).mapNotNull { cell ->
            val type = CELL_TYPE.find(cell.groupValues[1])?.groupValues?.get(1)
            val inner = cell.groupValues[2]
            val value = VALUE.find(inner)?.groupValues?.get(1)?.let(::decode)
            when (type) {
                "s" -> value?.toIntOrNull()?.let { shared.getOrNull(it) }
                "inlineStr" -> xmlText(inner)
                else -> value
            }?.takeIf { it.isNotBlank() }
        }.joinToString("\t")
    }.trim()

    /**
     * The text of an XML part: what's in the text elements (w:t, a:t, t) and in OpenDocument's
     * paragraphs, with paragraphs, tabs and line breaks.
     */
    fun xmlText(xml: String): String {
        val result = StringBuilder()
        val open = ArrayList<String>()
        var index = 0
        while (index < xml.length) {
            val tag = xml.indexOf('<', index)
            val textEnd = if (tag < 0) xml.length else tag
            if (textEnd > index && takesText(open)) result.append(decode(xml.substring(index, textEnd)))
            if (tag < 0) break
            val close = xml.indexOf('>', tag)
            if (close < 0) break
            val inside = xml.substring(tag + 1, close)
            index = close + 1
            when {
                inside.startsWith("?") || inside.startsWith("!") -> Unit
                inside.startsWith("/") -> {
                    val name = inside.substring(1).trim()
                    val at = open.lastIndexOf(name)
                    if (at >= 0) while (open.size > at) open.removeAt(open.size - 1)
                    if (local(name) in PARAGRAPHS) result.append('\n')
                }
                else -> {
                    val selfClosing = inside.endsWith("/")
                    val name = inside.removeSuffix("/").trim().substringBefore(' ').substringBefore('\t').substringBefore('\n')
                    when (local(name)) {
                        "tab" -> result.append('\t')
                        "br", "cr", "line-break" -> result.append('\n')
                        "s" -> if (name.startsWith("text:")) result.append(' ')
                    }
                    if (!selfClosing) open.add(name) else if (local(name) in PARAGRAPHS) result.append('\n')
                }
            }
        }
        return result.toString().replace(Regex("\n{3,}"), "\n\n").trim()
    }

    private fun local(name: String) = name.substringAfter(':')

    private fun takesText(open: List<String>): Boolean {
        val last = open.lastOrNull() ?: return false
        return local(last) == "t" || open.any { it == "text:p" || it == "text:h" }
    }

    private val ENTITY = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|amp|lt|gt|quot|apos);")

    private fun decode(text: String): String = if ('&' !in text) text else ENTITY.replace(text) { match ->
        val name = match.groupValues[1]
        when {
            name.startsWith("#x") -> name.substring(2).toIntOrNull(16)?.let { String(Character.toChars(it)) }
            name.startsWith("#") -> name.substring(1).toIntOrNull()?.let { String(Character.toChars(it)) }
            name == "amp" -> "&"
            name == "lt" -> "<"
            name == "gt" -> ">"
            name == "quot" -> "\""
            else -> "'"
        } ?: match.value
    }
}
