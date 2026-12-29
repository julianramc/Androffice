package lib.editors.gbase.letters

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException

/** A list of people to write the same letter to: the [names] of its columns and what each has for them. */
class PeopleList(val names: List<String>, val rows: List<Map<String, String>>)

/** The list in the cells of a sheet, whose first row names its columns; null without anybody in it. */
fun peopleOf(cells: List<List<String>>): PeopleList? {
    val filled = cells.map { row -> row.map { it.trim() } }.filter { row -> row.any { it.isNotEmpty() } }
    val first = filled.firstOrNull() ?: return null
    if (filled.size < 2) return null
    // As wide as what is in it
    val width = filled.maxOf { row -> row.indexOfLast { it.isNotEmpty() } + 1 }
    val names = mutableListOf<String>()
    for (column in 0 until width) {
        val name = first.getOrElse(column) { "" }.ifEmpty { columnName(column) }
        names += if (name !in names) name else generateSequence(2) { it + 1 }.map { "$name $it" }.first { it !in names }
    }
    return PeopleList(names, filled.drop(1).map { row -> names.indices.associate { names[it] to row.getOrElse(it) { "" } } })
}

// A, B, ..., Z, AA, ...
private fun columnName(column: Int): String = (if (column >= 26) columnName(column / 26 - 1) else "") + ('A' + column % 26)

/** The cells of a text: rows in lines, their cells apart by tabs (as copied from a sheet), semicolons or commas. */
fun cellsOf(text: String): List<List<String>> {
    val mark = delimiterOf(text)
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val cell = StringBuilder()
    var isQuoted = false
    var index = 0
    fun endCell() {
        row += cell.toString()
        cell.clear()
    }
    fun endRow() {
        endCell()
        rows += row
        row = mutableListOf()
    }
    while (index < text.length) {
        val letter = text[index]
        when {
            isQuoted && letter == '"' && text.getOrNull(index + 1) == '"' -> {
                cell.append('"')
                index++
            }
            letter == '"' && (isQuoted || cell.isEmpty()) -> isQuoted = !isQuoted
            isQuoted -> cell.append(letter)
            letter == mark -> endCell()
            letter == '\n' -> endRow()
            letter != '\r' -> cell.append(letter)
        }
        index++
    }
    if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
    return rows
}

// The one the first line has most of; a comma may also be in its words
private fun delimiterOf(text: String): Char {
    var isQuoted = false
    val counts = mutableMapOf('\t' to 0, ';' to 0, ',' to 0)
    for (letter in text) {
        if (letter == '"') isQuoted = !isQuoted
        else if (!isQuoted && letter == '\n') break
        else if (!isQuoted && letter in counts) counts[letter] = counts.getValue(letter) + 1
    }
    return counts.maxBy { it.value }.key
}

/** The text of a file, whichever letters it was saved with. */
fun textOf(bytes: ByteArray): String = when {
    bytes.size >= 2 && bytes[0] == (-1).toByte() && bytes[1] == (-2).toByte() -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
    bytes.size >= 2 && bytes[0] == (-2).toByte() && bytes[1] == (-1).toByte() -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
    else -> try {
        Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
    } catch (_: CharacterCodingException) {
        String(bytes, charset("windows-1252"))
    }
}
