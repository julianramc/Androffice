package lib.editors.gbase.fonts

/** A font's file, and which of its fonts it is in a collection (.ttc). */
data class FontFile(val path: String, val face: Int)

/**
 * Reads the engine's index of the device's fonts (AllFonts.js): the files, and for each font the
 * numbers of its regular, italic, bold and bold italic files, each with its place in the file.
 */
object FontIndex {

    private val TEXT = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"")
    private val FONT = Regex("\\[\\s*" + TEXT.pattern + "((?:\\s*,\\s*-?\\d+)+)\\s*]")

    fun parse(script: String): Map<String, FontFile> {
        val files = TEXT.findAll(part(script, "__fonts_files")).map { unescape(it.groupValues[1]) }.toList()
        return FONT.findAll(part(script, "__fonts_infos")).mapNotNull { font ->
            val numbers = font.groupValues[2].split(',').mapNotNull { it.trim().toIntOrNull() }
            val style = numbers.chunked(2).firstOrNull { it.size == 2 && it[0] in files.indices } ?: return@mapNotNull null
            unescape(font.groupValues[1]) to FontFile(files[style[0]], style[1].coerceAtLeast(0))
        }.toMap()
    }

    // What is assigned to window["name"]
    private fun part(script: String, name: String): String =
        script.substringAfter("window[\"$name\"]", "").substringAfter('=', "").substringBefore("];")
            .let { if (it.isEmpty()) it else "$it]" }

    private fun unescape(text: String) = text.replace(Regex("\\\\(.)"), "$1")
}
