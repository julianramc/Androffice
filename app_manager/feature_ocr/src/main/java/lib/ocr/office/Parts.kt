package lib.ocr.office

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** What the files of Word and Excel have in common: XML in a zip. */
internal object Parts {

    const val XML = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
    const val RELATIONSHIPS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"

    fun zip(parts: List<Pair<String, String>>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            parts.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write((XML + text).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    fun contentTypes(parts: List<Pair<String, String>>) = """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
        """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/>""" +
        parts.joinToString("") { (name, type) -> """<Override PartName="/$name" ContentType="application/vnd.openxmlformats-officedocument.$type+xml"/>""" } + "</Types>"

    /** Of each part, its kind and where it is: "rId1" is the first. */
    fun relationships(targets: List<Pair<String, String>>) = """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
        targets.mapIndexed { index, (kind, target) -> """<Relationship Id="rId${index + 1}" Type="$RELATIONSHIPS/$kind" Target="$target"/>""" }.joinToString("") + "</Relationships>"

    // XML can't have most control characters
    fun escape(text: String): String = buildString(text.length) {
        for (char in text) {
            when {
                char == '&' -> append("&amp;")
                char == '<' -> append("&lt;")
                char == '>' -> append("&gt;")
                char == '"' -> append("&quot;")
                char < ' ' || char == '\uFFFE' || char == '\uFFFF' -> Unit
                else -> append(char)
            }
        }
    }

    /** Whether the first row of a table names its columns: all have a name, without numbers. */
    fun hasNames(rows: List<List<String>>) = rows.size > 1 && rows.first().all { cell -> cell.any { it.isLetter() } && cell.none { it.isDigit() } }
}
