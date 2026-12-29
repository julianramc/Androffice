package lib.editors.gbase.tools

/**
 * What a style of a spreadsheet's tables looks like, by Excel's names for them: [accent] the
 * theme's accent it is in (0 to 5), null for black.
 */
class TableLook private constructor(val style: String, val kind: Kind, val accent: Int?) {

    enum class Kind { LINES, HEADER, BANDS, DARK }

    val solidHeader get() = kind != Kind.LINES

    companion object {
        // Black and the six accents follow each other in each kind
        private const val COLOURS = 7

        private fun kind(kind: Kind, name: String, first: Int) =
            (0 until COLOURS).map { TableLook("TableStyle$name${first + it}", kind, if (it == 0) null else it - 1) }

        val ALL: List<TableLook> = kind(Kind.HEADER, "Medium", 1) + kind(Kind.BANDS, "Medium", 8) + kind(Kind.LINES, "Light", 1) + kind(Kind.DARK, "Dark", 1)
    }
}
