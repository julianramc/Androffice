package lib.editors.gbase.sidebar

/** What the tools at the side are for. [READER]: files that are only looked at (XPS, DjVu). */
enum class SideKind { DOCUMENT, SHEET, SLIDES, PDF, READER }

/** The themes of the tools at the side. [TABLE] and [DRAWING] are there while one is selected. */
enum class SideTab {
    TABLE, DRAWING,
    HOME, INSERT, PAGE, REFERENCES, FORMULAS, DATA, DESIGN, EFFECTS, SHOW, REVIEW,
    MARK, EDIT, FORMS, SIGN, PAGES, PROTECT, CONVERT,
    VIEW, ASSISTANT, FILE
}

/** The themes there are, from the top; what is selected brings its own first. */
fun sideTabs(kind: SideKind, inTable: Boolean = false, drawing: Boolean = false): List<SideTab> {
    val own = when (kind) {
        SideKind.DOCUMENT -> listOf(SideTab.HOME, SideTab.INSERT, SideTab.PAGE, SideTab.REFERENCES, SideTab.REVIEW)
        SideKind.SHEET -> listOf(SideTab.HOME, SideTab.INSERT, SideTab.FORMULAS, SideTab.DATA, SideTab.PAGE, SideTab.REVIEW)
        SideKind.SLIDES -> listOf(SideTab.HOME, SideTab.INSERT, SideTab.DESIGN, SideTab.EFFECTS, SideTab.SHOW, SideTab.REVIEW)
        SideKind.PDF -> listOf(SideTab.MARK, SideTab.EDIT, SideTab.FORMS, SideTab.SIGN, SideTab.PAGES, SideTab.PROTECT, SideTab.CONVERT)
        SideKind.READER -> emptyList()
    }
    val selected = when {
        kind == SideKind.READER -> null
        inTable -> SideTab.TABLE
        drawing -> SideTab.DRAWING
        else -> null
    }
    return listOfNotNull(selected) + own + listOf(SideTab.VIEW, SideTab.ASSISTANT, SideTab.FILE)
}

// A tile with a name of two lines, and what is around all of them
private const val TILE_DP = 80
private const val MARGINS_DP = 16

/** How many tools fit beside each other in [widthDp], with names in letters [fontScale] times as large. */
fun sideColumns(widthDp: Float, fontScale: Float): Int =
    ((widthDp - MARGINS_DP) / (TILE_DP * fontScale.coerceAtLeast(1f))).toInt().coerceIn(1, 5)

/** The width of the tools in a window: whole tiles, with some of the document in sight beside them. */
fun sideDrawerWidth(windowDp: Int): Int = when {
    windowDp >= 600 -> 4 * TILE_DP + MARGINS_DP
    else -> (windowDp - RAIL_DP - 100).coerceIn(2 * TILE_DP + MARGINS_DP, 3 * TILE_DP + MARGINS_DP)
}

/** The width of the themes' bar. */
const val RAIL_DP = 56

/** Whether the tools have their own place beside the document; in others they are over it. */
fun sideDocked(widthDp: Int, heightDp: Int): Boolean = widthDp >= 700 && widthDp > heightDp
