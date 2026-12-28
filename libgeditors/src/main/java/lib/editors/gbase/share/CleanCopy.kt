package lib.editors.gbase.share

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * A copy of a document (docx, xlsx, pptx) without what tells who made it and how: its author,
 * company, dates and time of editing; its comments; and its tracked changes, as accepted.
 */
object CleanCopy {

    /** What to take out. */
    class What(val properties: Boolean = false, val comments: Boolean = false, val changes: Boolean = false)

    /** What there is of it in a document. */
    class Found(val author: String, val comments: Int, val changes: Int)

    fun find(file: File): Found = ZipFile(file).use { zip ->
        var author = ""
        var comments = 0
        var changes = 0
        for (entry in zip.entries()) {
            fun parts() = XmlNode.parse(zip.text(entry))
            when {
                entry.name == CORE -> parts().walk { if (it.name == "dc:creator") author = it.text.trim() }
                COMMENTS.matches(entry.name) -> parts().walk { if (it.name.substringAfter(':') in ONE_COMMENT) comments++ }
                TEXTS.matches(entry.name) -> parts().walk { if (it.name in INSERTED || it.name in DELETED) changes++ }
            }
        }
        Found(author, comments, changes)
    }

    /** Writes the copy of [source] in [target]. If it can't be cleaned it throws, and nothing should be sent. */
    fun write(source: File, target: File, what: What) = ZipFile(source).use { zip ->
        ZipOutputStream(target.outputStream().buffered()).use { output ->
            for (entry in zip.entries()) {
                if (what.comments && isOfComments(entry.name)) continue
                output.putNextEntry(ZipEntry(entry.name))
                if (changes(entry.name, what)) output.write(clean(entry.name, zip.text(entry), what).toByteArray())
                else zip.getInputStream(entry).use { it.copyTo(output) }
                output.closeEntry()
            }
        }
    }

    private const val CORE = "docProps/core.xml"
    private const val APP = "docProps/app.xml"
    private const val CUSTOM = "docProps/custom.xml"
    private val TEXTS = Regex("word/(document|header\\d*|footer\\d*|footnotes|endnotes)\\.xml")
    private val SHEETS = Regex("xl/worksheets/[^/]+\\.xml")
    private val COMMENTS = Regex("(word/comments|xl/comments\\d*|xl/comments/comment\\d*|ppt/comments/[^/]+)\\.xml")
    private val OF_COMMENTS = Regex(
        "(word/(comments\\w*|people)|xl/(comments\\d*|(comments|threadedComments|persons)/[^/]+)|ppt/(commentAuthors|authors|comments/[^/]+))\\.xml(\\.rels)?" +
            "|xl/drawings/(_rels/)?(vmlDrawing|commentsDrawing)[^/]*"
    )
    private val ONE_COMMENT = setOf("comment", "cm")
    private val INSERTED = setOf("w:ins", "w:moveTo")
    private val DELETED = setOf("w:del", "w:moveFrom")
    private val MOVES = setOf("w:moveFromRangeStart", "w:moveFromRangeEnd", "w:moveToRangeStart", "w:moveToRangeEnd")
    private val COMMENT_MARKS = setOf("w:commentRangeStart", "w:commentRangeEnd", "w:commentReference", "w:annotationRef")
    // What the documents' own fields use stays: the number of pages, of words
    private val OWN = setOf("Company", "Manager", "TotalTime", "HyperlinkBase", "Template")

    private fun isOfComments(name: String) = OF_COMMENTS.matches(name)

    private fun changes(name: String, what: What) = name.endsWith(".rels") || name == "[Content_Types].xml" ||
        what.properties && (name == CORE || name == APP || name == CUSTOM) ||
        TEXTS.matches(name) && (what.changes || what.comments) || name == "word/settings.xml" && what.changes || SHEETS.matches(name) && what.comments

    private fun clean(name: String, text: String, what: What): String {
        val root = XmlNode.parse(text)
        when {
            name.endsWith(".rels") -> if (what.comments) root.drop { it.name == "Relationship" && isOfComments(target(name, it)) }
            name == "[Content_Types].xml" -> if (what.comments) root.drop { it.name == "Override" && isOfComments(it.attribute("PartName").orEmpty().removePrefix("/")) }
            name == CORE || name == CUSTOM -> root.elements.firstOrNull()?.children = mutableListOf()
            name == APP -> root.drop { it.name in OWN }
            name == "word/settings.xml" -> root.drop { it.name == "w:trackRevisions" }
            SHEETS.matches(name) -> root.drop { it.name == "legacyDrawing" }
            else -> {
                if (what.comments) root.drop { it.name in COMMENT_MARKS }
                if (what.changes) {
                    accept(root)
                    // The marks of paragraphs that were joined with others
                    root.drop { it.name in DELETED }
                }
            }
        }
        return root.source()
    }

    // The part a relationship leads to, from the one it is of
    private fun target(rels: String, relationship: XmlNode.Element): String {
        val target = relationship.attribute("Target").orEmpty()
        if (target.startsWith("/")) return target.drop(1)
        val folder = rels.substringBefore("_rels/").split('/').filter { it.isNotEmpty() }.toMutableList()
        for (step in target.split('/')) if (step == "..") folder.removeLastOrNull() else folder += step
        return folder.joinToString("/")
    }

    private fun accept(root: XmlNode.Element) = root.replaceInside { element ->
        when {
            // Properties have only the mark of the change (their paragraph or row asks for it below)
            element.name in DELETED -> if (element.children.isEmpty()) null else emptyList()
            element.name in INSERTED -> element.children
            element.name in MOVES || element.name.endsWith("Change") -> emptyList()
            // A row, or a paragraph with all it had, that was deleted
            element.name == "w:tr" && isDeleted(element.child("w:trPr")) -> emptyList()
            element.name == "w:p" && isDeleted(element.child("w:pPr")?.child("w:rPr")) && element.elements.all { it.name == "w:pPr" } -> emptyList()
            else -> null
        }
    }

    private fun isDeleted(properties: XmlNode.Element?) = properties?.elements?.any { it.name in DELETED } == true

    private fun XmlNode.Element.drop(which: (XmlNode.Element) -> Boolean) = replaceInside { if (which(it)) emptyList() else null }

    private fun ZipFile.text(entry: ZipEntry) = getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) }.removePrefix("\uFEFF")
}
