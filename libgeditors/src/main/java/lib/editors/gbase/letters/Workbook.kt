package lib.editors.gbase.letters

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.StringReader
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory
import kotlin.math.roundToLong

/** Whether the file is a workbook (xlsx), or anything else in a zip. */
fun isWorkbook(bytes: ByteArray): Boolean = bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()

/** The cells of the first sheet of a workbook (xlsx) as they are shown, without the rows that aren't in it. */
fun cellsOfWorkbook(bytes: ByteArray, locale: Locale): List<List<String>> {
    val parts = partsOf(bytes)
    val book = parts["xl/workbook.xml"] ?: throw IOException("no workbook")
    var sheet: String? = null
    var isFrom1904 = false
    read(book) { name, attributes ->
        if (name == "sheet" && sheet == null) sheet = attributes["r:id"] ?: attributes["id"]
        if (name == "workbookPr") isFrom1904 = attributes["date1904"].let { it == "1" || it == "true" }
    }
    var target = "worksheets/sheet1.xml"
    parts["xl/_rels/workbook.xml.rels"]?.let { relations ->
        read(relations) { name, attributes -> if (name == "Relationship" && attributes["Id"] == sheet) attributes["Target"]?.let { target = it } }
    }
    val content = parts[if (target.startsWith("/")) target.drop(1) else "xl/$target"] ?: throw IOException("no sheet")
    val reader = SheetReader(parts["xl/sharedStrings.xml"]?.let(::sharedTexts).orEmpty(), parts["xl/styles.xml"]?.let(::formats).orEmpty(), isFrom1904, locale)
    parse(content, reader)
    return reader.rows
}

private const val MOST_BYTES = 64L shl 20

// What is read of the file; a small zip may hold much more than fits
private fun partsOf(bytes: ByteArray): Map<String, ByteArray> {
    val parts = mutableMapOf<String, ByteArray>()
    var left = MOST_BYTES
    ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            val name = entry.name.removePrefix("/")
            if (!name.startsWith("xl/") || !name.endsWith(".xml") && !name.endsWith(".rels")) continue
            val part = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val count = zip.read(buffer)
                if (count < 0) break
                left -= count
                if (left < 0) throw IOException("too large")
                part.write(buffer, 0, count)
            }
            parts[name] = part.toByteArray()
        }
    }
    return parts
}

private operator fun Attributes.get(name: String): String? = getValue(name)

private fun parse(xml: ByteArray, handler: DefaultHandler) = SAXParserFactory.newInstance().newSAXParser().parse(ByteArrayInputStream(xml), handler)

// Nothing from outside of the file
private abstract class Reader : DefaultHandler() {
    override fun resolveEntity(publicId: String?, systemId: String?) = InputSource(StringReader(""))
}

private fun read(xml: ByteArray, onElement: (name: String, attributes: Attributes) -> Unit) = parse(xml, object : Reader() {
    override fun startElement(uri: String?, localName: String?, name: String, attributes: Attributes) = onElement(name.substringAfter(':'), attributes)
})

private fun sharedTexts(xml: ByteArray): List<String> {
    val texts = mutableListOf<String>()
    parse(xml, object : Reader() {
        private val text = StringBuilder()
        private var isText = false
        // How it is pronounced
        private var isSound = false

        override fun startElement(uri: String?, localName: String?, name: String, attributes: Attributes) {
            when (name.substringAfter(':')) {
                "si" -> text.clear()
                "rPh" -> isSound = true
                "t" -> isText = !isSound
            }
        }

        override fun characters(letters: CharArray, start: Int, length: Int) {
            if (isText) text.append(letters, start, length)
        }

        override fun endElement(uri: String?, localName: String?, name: String) {
            when (name.substringAfter(':')) {
                "si" -> texts += text.toString()
                "rPh" -> isSound = false
                "t" -> isText = false
            }
        }
    })
    return texts
}

// The number format of each of the cells' styles
private fun formats(xml: ByteArray): List<String> {
    val own = mutableMapOf<Int, String>()
    val formats = mutableListOf<String>()
    var ofCells = false
    parse(xml, object : Reader() {
        override fun startElement(uri: String?, localName: String?, name: String, attributes: Attributes) {
            when (name.substringAfter(':')) {
                "numFmt" -> attributes["numFmtId"]?.toIntOrNull()?.let { own[it] = attributes["formatCode"].orEmpty() }
                "cellXfs" -> ofCells = true
                "xf" -> if (ofCells) formats += attributes["numFmtId"]?.toIntOrNull().let { own[it] ?: KNOWN_FORMATS[it].orEmpty() }
            }
        }

        override fun endElement(uri: String?, localName: String?, name: String) {
            if (name.substringAfter(':') == "cellXfs") ofCells = false
        }
    })
    return formats
}

// The ones that files name only by their number
private val KNOWN_FORMATS = mapOf(
    1 to "0", 2 to "0.00", 3 to "#,##0", 4 to "#,##0.00", 9 to "0%", 10 to "0.00%", 14 to "d/mm/yyyy", 15 to "d-mmm-yy", 16 to "d-mmm", 17 to "mmm-yy",
    18 to "h:mm AM/PM", 19 to "h:mm:ss AM/PM", 20 to "h:mm", 21 to "h:mm:ss", 22 to "d/mm/yyyy h:mm", 37 to "#,##0", 38 to "#,##0", 39 to "#,##0.00", 40 to "#,##0.00",
    45 to "mm:ss", 46 to "h:mm:ss", 47 to "mm:ss"
)

private class SheetReader(private val texts: List<String>, private val formats: List<String>, private val isFrom1904: Boolean, private val locale: Locale) : Reader() {

    val rows = mutableListOf<List<String>>()
    private var row = mutableListOf<String>()
    private var column = 0
    private var type = ""
    private var format = ""
    private val value = StringBuilder()
    private var isValue = false

    override fun startElement(uri: String?, localName: String?, name: String, attributes: Attributes) {
        when (name.substringAfter(':')) {
            "row" -> row = mutableListOf()
            "c" -> {
                column = attributes["r"]?.let(::columnOf) ?: row.size
                type = attributes["t"].orEmpty()
                format = attributes["s"]?.toIntOrNull()?.let(formats::getOrNull).orEmpty()
                value.clear()
            }
            "v", "t" -> isValue = true
        }
    }

    override fun characters(letters: CharArray, start: Int, length: Int) {
        if (isValue) value.append(letters, start, length)
    }

    override fun endElement(uri: String?, localName: String?, name: String) {
        when (name.substringAfter(':')) {
            "v", "t" -> isValue = false
            "c" -> {
                val shown = shown()
                if (shown.isEmpty() || column > MOST_COLUMNS) return
                while (row.size < column) row += ""
                row += shown
            }
            "row" -> if (row.isNotEmpty()) rows += row
        }
    }

    private fun shown(): String {
        val text = value.toString()
        return when (type) {
            "s" -> text.trim().toIntOrNull()?.let(texts::getOrNull).orEmpty()
            "", "n" -> text.trim().toDoubleOrNull()?.let { number ->
                cellText(if (isFrom1904 && isDate(format)) number + DAYS_TO_1904 else number, format, locale)
            } ?: text
            else -> text
        }
    }

    private fun columnOf(cell: String) = cell.takeWhile { it.isLetter() }.fold(0) { column, letter -> column * 26 + (letter.uppercaseChar() - 'A' + 1) } - 1

    private companion object {
        const val DAYS_TO_1904 = 1462
        const val MOST_COLUMNS = 500
    }
}

// What isn't of the format itself: words in quotes, letters after \ or _, colours and conditions
private val WORDS = Regex("\"[^\"]*\"|\\\\.|_.|\\*.|\\[[^]]*]")

private fun isDate(format: String): Boolean = format.substringBefore(';').replace(WORDS, "").let { code -> !code.equals("General", true) && code.any { it in "dDmMyYhHsS" } }

/** A cell's number with its [format] (of Excel), for what letters need: dates, times, money, percentages and decimals. */
fun cellText(value: Double, format: String, locale: Locale): String {
    val code = format.substringBefore(';')
    if (isDate(format)) return SimpleDateFormat(datePattern(code), locale).apply { timeZone = TimeZone.getTimeZone("UTC") }
        .format(Date(((value - DAYS_TO_1970) * MS_A_DAY / 1000).roundToLong() * 1000))
    val bare = code.replace(WORDS, "")
    val symbols = DecimalFormatSymbols(locale)
    if ('0' !in bare && '#' !in bare) return DecimalFormat("0.##########", symbols).format(value)
    val decimals = bare.substringAfter('.', "").count { it == '0' || it == '#' }
    val number = DecimalFormat((if (',' in bare) "#,##0" else "0") + if (decimals > 0) "." + "0".repeat(decimals) else "", symbols)
        .format(if ('%' in bare) value * 100 else value)
    val money = CURRENCIES.firstOrNull { it in code }.orEmpty()
    return (if (value < 0 && money.isNotEmpty()) "-$money${number.trimStart('-')}" else money + number) + if ('%' in bare) "%" else ""
}

private const val DAYS_TO_1970 = 25569
private const val MS_A_DAY = 86_400_000.0
private val CURRENCIES = listOf("$", "€", "£", "¥")

// As Java writes them: m is a month, or minutes after hours or before seconds
private fun datePattern(code: String): String {
    val is12 = Regex("AM/PM|A/P", RegexOption.IGNORE_CASE).containsMatchIn(code)
    val pattern = StringBuilder()
    fun words(text: String) {
        if (text.isNotEmpty()) pattern.append(if (text == "'") "''" else "'" + text.replace("'", "''") + "'")
    }
    var index = 0
    var isAfterHours = false
    while (index < code.length) {
        val letter = code[index].lowercaseChar()
        val count = code.drop(index).takeWhile { it.lowercaseChar() == letter }.length
        when {
            letter == '"' -> {
                val end = code.indexOf('"', index + 1).takeIf { it > 0 } ?: code.length
                words(code.substring(index + 1, end))
                index = end + 1
                continue
            }
            letter == '[' -> {
                index = code.indexOf(']', index).takeIf { it > 0 }?.plus(1) ?: code.length
                continue
            }
            letter == '\\' -> {
                words(code.getOrNull(index + 1)?.toString().orEmpty())
                index += 2
                continue
            }
            code.startsWith("AM/PM", index, ignoreCase = true) -> {
                pattern.append("a")
                index += 5
                continue
            }
            letter == 'y' -> pattern.append(if (count > 2) "yyyy" else "yy")
            letter == 'd' -> pattern.append(if (count > 2) "E".repeat(count) else "d".repeat(count))
            letter == 'h' -> pattern.append((if (is12) "h" else "H").repeat(count))
            letter == 's' -> pattern.append("s".repeat(count))
            letter == 'm' -> {
                val isMinutes = count <= 2 && (isAfterHours || code.drop(index + count).dropWhile { !it.isLetter() }.startsWith("s", ignoreCase = true))
                pattern.append((if (isMinutes) "m" else "M").repeat(count))
            }
            letter.isLetter() -> words(code.substring(index, index + count))
            letter == '@' || letter == '_' || letter == '*' -> {
                index += if (letter == '@') 1 else 2
                continue
            }
            else -> pattern.append(code.substring(index, index + count))
        }
        if (letter.isLetter()) isAfterHours = letter == 'h'
        index += count
    }
    return pattern.toString()
}
