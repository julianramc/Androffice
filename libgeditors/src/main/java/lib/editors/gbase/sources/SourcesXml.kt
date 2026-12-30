package lib.editors.gbase.sources

import lib.editors.gbase.share.XmlNode

/**
 * Serializes and parses Word OpenXML bibliography sources (`customXml` namespace
 * `http://schemas.openxmlformats.org/officeDocument/2006/bibliography`).
 */
object SourcesXml {

    private const val NAMESPACE = "http://schemas.openxmlformats.org/officeDocument/2006/bibliography"

    fun write(sources: List<Source>): String {
        val out = StringBuilder()
        out.append("<b:Sources SelectedStyle=\"\" xmlns:b=\"").append(NAMESPACE)
            .append("\" xmlns=\"").append(NAMESPACE).append("\">")
        for (source in sources) {
            out.append("<b:Source>")
            tag(out, "Tag", source.tag)
            tag(out, "SourceType", source.kind.key)
            writeAuthors(out, source.authors)
            tag(out, "Title", source.title)
            if (source.year.isNotEmpty()) tag(out, "Year", source.year)
            if (source.within.isNotEmpty()) {
                val withinTag = when (source.kind) {
                    SourceKind.ARTICLE -> "JournalName"
                    SourceKind.SITE -> "InternetSiteTitle"
                    else -> "PublicationTitle"
                }
                tag(out, withinTag, source.within)
            }
            if (source.volume.isNotEmpty()) tag(out, "Volume", source.volume)
            if (source.issue.isNotEmpty()) tag(out, "Issue", source.issue)
            if (source.pages.isNotEmpty()) tag(out, "Pages", source.pages)
            if (source.publisher.isNotEmpty()) tag(out, "Publisher", source.publisher)
            if (source.url.isNotEmpty()) tag(out, "URL", source.url)
            out.append("</b:Source>")
        }
        out.append("</b:Sources>")
        return out.toString()
    }

    fun parse(xml: String): List<Source> {
        if (xml.isBlank()) return emptyList()
        val root = runCatching { XmlNode.parse(xml) }.getOrNull() ?: return emptyList()
        val container = root.elements.firstOrNull { localName(it.name) == "Sources" } ?: return emptyList()
        return container.elements
            .filter { localName(it.name) == "Source" }
            .mapNotNull(::parseSource)
    }

    private fun parseSource(node: XmlNode.Element): Source? {
        fun value(vararg names: String): String {
            val match = node.elements.firstOrNull { localName(it.name) in names } ?: return ""
            return unescape(match.text).trim()
        }
        val tag = value("Tag")
        val typeKey = value("SourceType")
        val kind = SourceKind.entries.firstOrNull { it.key.equals(typeKey, ignoreCase = true) } ?: SourceKind.BOOK
        val title = value("Title")
        if (tag.isEmpty() && title.isEmpty()) return null
        val authors = node.elements.firstOrNull { localName(it.name) == "Author" }?.let(::parseAuthors).orEmpty()
        return Source(
            tag = tag.ifEmpty { "Src" },
            kind = kind,
            authors = authors,
            year = value("Year"),
            title = title,
            within = value("JournalName", "InternetSiteTitle", "PublicationTitle", "BookTitle"),
            volume = value("Volume"),
            issue = value("Issue"),
            pages = value("Pages"),
            publisher = value("Publisher"),
            url = value("URL")
        )
    }

    private fun parseAuthors(outer: XmlNode.Element): String {
        val holder = outer.elements.firstOrNull { localName(it.name) == "Author" } ?: outer
        val corporate = holder.elements.firstOrNull { localName(it.name) == "Corporate" }
        if (corporate != null) return unescape(corporate.text).trim()
        val nameList = holder.elements.firstOrNull { localName(it.name) == "NameList" } ?: holder
        return nameList.elements
            .filter { localName(it.name) == "Person" }
            .mapNotNull { person ->
                val last = person.elements.firstOrNull { localName(it.name) == "Last" }?.let { unescape(it.text).trim() }.orEmpty()
                val first = person.elements.firstOrNull { localName(it.name) == "First" }?.let { unescape(it.text).trim() }.orEmpty()
                when {
                    last.isEmpty() && first.isEmpty() -> null
                    first.isEmpty() -> last
                    last.isEmpty() -> first
                    else -> "$last, $first"
                }
            }
            .joinToString("; ")
    }

    private fun writeAuthors(out: StringBuilder, rawAuthors: String) {
        val list = authorsOf(rawAuthors)
        if (list.isEmpty()) return
        out.append("<b:Author><b:Author>")
        if (list.size == 1 && list[0].first.isEmpty()) {
            tag(out, "Corporate", list[0].last)
        } else {
            out.append("<b:NameList>")
            for (author in list) {
                out.append("<b:Person>")
                tag(out, "Last", author.last)
                if (author.first.isNotEmpty()) tag(out, "First", author.first)
                out.append("</b:Person>")
            }
            out.append("</b:NameList>")
        }
        out.append("</b:Author></b:Author>")
    }

    private fun tag(out: StringBuilder, name: String, value: String) {
        out.append("<b:").append(name).append(">")
            .append(escape(value))
            .append("</b:").append(name).append(">")
    }

    private fun localName(qualified: String): String = qualified.substringAfter(':', qualified)

    private fun escape(text: String): String = buildString(text.length + 8) {
        for (ch in text) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                else -> append(ch)
            }
        }
    }

    private fun unescape(text: String): String = text
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&amp;", "&")
}
