package lib.editors.gbase.ribbon

import lib.editors.base.engine.Alignment
import lib.editors.base.engine.CellFormat
import lib.editors.base.engine.TextFormat

/** The editors by what their ribbons have. */
enum class RibbonKind { DOCUMENT, SLIDES, SHEET }

enum class RibbonTab { HOME, INSERT, LAYOUT, DATA, REVIEW }

/** The tools of the first tab; the others have the menus' items as buttons. */
enum class RibbonTool {
    PASTE, PASTE_TEXT, PAINTER, FONT, SIZE,
    BOLD, ITALIC, UNDERLINE, STRIKEOUT, SUBSCRIPT, SUPERSCRIPT, CLEAR, TEXT_COLOR, HIGHLIGHT,
    ALIGN_LEFT, ALIGN_CENTER, ALIGN_RIGHT, ALIGN_JUSTIFY, BULLETS, NUMBERS, INDENT_LESS, INDENT_MORE, LINE_SPACING, STYLE,
    FILL, BORDERS, WRAP, MERGE, NUMBER_FORMAT, DECIMALS_LESS, DECIMALS_MORE, SUM, DATA,
    PEN, ALL,
    // Only in the toolbar at the bottom (QuickTools)
    HEADING_1, HEADING_2, NORMAL, DICTATE, ASSIST,
    CURRENCY, PERCENT, FUNCTIONS, FREEZE_ROW,
    NEW_SLIDE, DUPLICATE_SLIDE, SLIDE_LAYOUT, TEXT_BOX, SHAPE, NOTES, TRANSITION, SHOW
}

/**
 * Where the ribbon is: at the [TOP], its tabs beside the document's name; in the place of the
 * toolbar at the bottom, its tools under the tabs ([STACKED]) or beside them ([IN_LINE]); or nowhere.
 */
enum class RibbonPlace { NONE, TOP, STACKED, IN_LINE }

/**
 * The toolbar of wide windows: tabs beside the document's name with their tools in one row under
 * them, as high as the toolbar at the bottom it takes the place of. On phones it opens in the place
 * of that toolbar, and folds back into it.
 */
object Ribbon {

    private const val MIN_WIDTH_DP = 840
    // Lower ones are phones held sideways: their tools are beside the document (SideToolsUi)
    private const val MIN_HEIGHT_DP = 480

    fun fits(widthDp: Int, heightDp: Int): Boolean = widthDp >= MIN_WIDTH_DP && heightDp >= MIN_HEIGHT_DP

    /** [wanted]: it was opened, where it isn't always there. */
    fun place(widthDp: Int, heightDp: Int, wanted: Boolean): RibbonPlace = when {
        fits(widthDp, heightDp) -> RibbonPlace.TOP
        !wanted -> RibbonPlace.NONE
        heightDp >= MIN_HEIGHT_DP -> RibbonPlace.STACKED
        else -> RibbonPlace.IN_LINE
    }

    fun tabs(kind: RibbonKind): List<RibbonTab> = when (kind) {
        RibbonKind.SHEET -> listOf(RibbonTab.HOME, RibbonTab.INSERT, RibbonTab.DATA, RibbonTab.LAYOUT, RibbonTab.REVIEW)
        else -> listOf(RibbonTab.HOME, RibbonTab.INSERT, RibbonTab.LAYOUT, RibbonTab.REVIEW)
    }

    /** The first tab's tools in their groups. */
    fun home(kind: RibbonKind): List<List<RibbonTool>> {
        val clipboard = listOf(RibbonTool.PASTE, RibbonTool.PASTE_TEXT, RibbonTool.PAINTER)
        val font = listOf(RibbonTool.FONT, RibbonTool.SIZE)
        val style = listOf(RibbonTool.BOLD, RibbonTool.ITALIC, RibbonTool.UNDERLINE, RibbonTool.STRIKEOUT)
        val align = listOf(RibbonTool.ALIGN_LEFT, RibbonTool.ALIGN_CENTER, RibbonTool.ALIGN_RIGHT)
        val end = listOf(RibbonTool.PEN, RibbonTool.ALL)
        if (kind == RibbonKind.SHEET) return listOf(
            clipboard, font, style, listOf(RibbonTool.TEXT_COLOR, RibbonTool.FILL, RibbonTool.BORDERS), align,
            listOf(RibbonTool.WRAP, RibbonTool.MERGE), listOf(RibbonTool.NUMBER_FORMAT, RibbonTool.DECIMALS_LESS, RibbonTool.DECIMALS_MORE),
            listOf(RibbonTool.SUM, RibbonTool.DATA), end
        )
        return listOfNotNull(
            clipboard, font, listOf(RibbonTool.STYLE).takeIf { kind == RibbonKind.DOCUMENT }, style, listOf(RibbonTool.TEXT_COLOR, RibbonTool.HIGHLIGHT),
            align + RibbonTool.ALIGN_JUSTIFY, listOf(RibbonTool.BULLETS, RibbonTool.NUMBERS),
            listOf(RibbonTool.INDENT_LESS, RibbonTool.INDENT_MORE, RibbonTool.LINE_SPACING),
            listOf(RibbonTool.SUBSCRIPT, RibbonTool.SUPERSCRIPT, RibbonTool.CLEAR), end
        )
    }

    /** The font sizes offered. */
    val SIZES = listOf(8, 9, 10, 11, 12, 14, 16, 18, 20, 22, 24, 26, 28, 36, 48, 72)

    /** The next of [SIZES], then by one below them and by ten above; 0 (several sizes) stays. */
    fun nextSize(size: Double, up: Boolean): Double {
        val first = SIZES.first()
        val last = SIZES.last()
        return when {
            size <= 0 -> size
            up && size < first || !up && size <= first -> maxOf(1.0, if (up) Math.floor(size) + 1 else Math.ceil(size) - 1)
            up && size >= last -> (Math.floor(size / 10) + 1) * 10
            !up && size > last -> maxOf(last.toDouble(), (Math.ceil(size / 10) - 1) * 10)
            up -> SIZES.first { it > size }.toDouble()
            else -> SIZES.last { it < size }.toDouble()
        }
    }
}

/** What the ribbon shows of the text or the cell at the cursor. */
data class RibbonFormat(
    val font: String = "", val size: Double = 0.0, val style: String = "", val alignment: Alignment? = null,
    val color: String = "", val background: String = "", val line: Double = 0.0, val numberFormat: Int = -1,
    private val on: Set<RibbonTool> = emptySet()
) {

    fun isOn(tool: RibbonTool): Boolean = tool in on || alignment != null && tool == ALIGNMENTS[alignment] ||
        STYLES[tool]?.equals(style, ignoreCase = true) == true || NUMBERS[tool] == numberFormat

    /** The style after a touch on [tool]: its own, or none again. */
    fun styleAfter(tool: RibbonTool): String = if (isOn(tool)) NORMAL_STYLE else STYLES.getValue(tool)

    /** The cells' format of numbers after a touch on [tool]: its own, or the general one again. */
    fun numberFormatAfter(tool: RibbonTool): Int = if (isOn(tool)) GENERAL else NUMBERS.getValue(tool)

    companion object {
        // As sdkjs calls them
        private const val NORMAL_STYLE = "Normal"
        private val STYLES = mapOf(RibbonTool.HEADING_1 to "Heading 1", RibbonTool.HEADING_2 to "Heading 2", RibbonTool.NORMAL to NORMAL_STYLE)
        // Asc.c_oAscNumFormatType
        private const val GENERAL = 0
        private val NUMBERS = mapOf(RibbonTool.CURRENCY to 4, RibbonTool.PERCENT to 8)
        private val ALIGNMENTS = mapOf(
            Alignment.LEFT to RibbonTool.ALIGN_LEFT, Alignment.CENTER to RibbonTool.ALIGN_CENTER,
            Alignment.RIGHT to RibbonTool.ALIGN_RIGHT, Alignment.JUSTIFY to RibbonTool.ALIGN_JUSTIFY
        )
        // EditorDocument.setLineSpacing's rule: a multiple of the line
        private const val LINE_MULTIPLE = 1

        private fun on(vararg tools: Pair<RibbonTool, Boolean>) = tools.filter { it.second }.map { it.first }.toSet()

        fun of(format: TextFormat) = RibbonFormat(
            format.fontName, format.fontSize, format.style, format.alignment, format.color, format.highlight,
            if (format.lineRule == LINE_MULTIPLE) format.line else 0.0,
            on = on(
                RibbonTool.BOLD to format.bold, RibbonTool.ITALIC to format.italic, RibbonTool.UNDERLINE to format.underline,
                RibbonTool.STRIKEOUT to format.strikeout, RibbonTool.SUBSCRIPT to (format.baseline == 1), RibbonTool.SUPERSCRIPT to (format.baseline == 2),
                RibbonTool.BULLETS to (format.list == 0), RibbonTool.NUMBERS to (format.list == 1)
            )
        )

        /** [frozenCol], [frozenRow]: the sheet's cells before them stay in place. */
        fun of(format: CellFormat, frozenCol: Int = 0, frozenRow: Int = 0) = RibbonFormat(
            format.fontName, format.fontSize, format.style, format.alignment, format.color, format.fill, numberFormat = format.numFormatType,
            on = on(
                RibbonTool.BOLD to format.bold, RibbonTool.ITALIC to format.italic, RibbonTool.UNDERLINE to format.underline,
                RibbonTool.STRIKEOUT to format.strikeout, RibbonTool.WRAP to format.wrap, RibbonTool.MERGE to format.merged,
                RibbonTool.FREEZE_ROW to (frozenCol == 0 && frozenRow == 1)
            )
        )
    }
}
