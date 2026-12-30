package lib.editors.gbase.toolbar

import lib.editors.gbase.ribbon.RibbonKind
import lib.editors.gbase.ribbon.RibbonTool

/**
 * What each editor's toolbar has besides the tools of all: [first] what the editor is mostly for,
 * and [after] bold, italic and underline what goes with them.
 */
data class QuickTools(val first: List<RibbonTool>, val after: List<RibbonTool>) {

    companion object {

        fun of(kind: RibbonKind, dictates: Boolean, assists: Boolean): QuickTools {
            fun List<RibbonTool>.possible() = filter { (it != RibbonTool.DICTATE || dictates) && (it != RibbonTool.ASSIST || assists) }
            return when (kind) {
                RibbonKind.DOCUMENT -> QuickTools(
                    // Bold stays as near as it was
                    emptyList(),
                    listOf(
                        RibbonTool.HEADING_1, RibbonTool.HEADING_2, RibbonTool.NORMAL,
                        RibbonTool.BULLETS, RibbonTool.NUMBERS, RibbonTool.TEXT_COLOR, RibbonTool.HIGHLIGHT,
                        RibbonTool.INDENT_LESS, RibbonTool.INDENT_MORE, RibbonTool.DICTATE, RibbonTool.ASSIST
                    )
                )
                RibbonKind.SHEET -> QuickTools(
                    listOf(
                        RibbonTool.FUNCTIONS, RibbonTool.CURRENCY, RibbonTool.PERCENT, RibbonTool.DECIMALS_LESS, RibbonTool.DECIMALS_MORE,
                        RibbonTool.MERGE, RibbonTool.WRAP, RibbonTool.BORDERS, RibbonTool.FILL, RibbonTool.FREEZE_ROW, RibbonTool.ASSIST
                    ),
                    listOf(RibbonTool.TEXT_COLOR)
                )
                RibbonKind.SLIDES -> QuickTools(
                    listOf(
                        RibbonTool.NEW_SLIDE, RibbonTool.DUPLICATE_SLIDE, RibbonTool.SLIDE_LAYOUT, RibbonTool.TEXT_BOX, RibbonTool.SHAPE,
                        RibbonTool.NOTES, RibbonTool.TRANSITION, RibbonTool.SHOW, RibbonTool.ASSIST
                    ),
                    listOf(RibbonTool.TEXT_COLOR, RibbonTool.BULLETS, RibbonTool.NUMBERS)
                )
            }.run { QuickTools(first.possible(), after.possible()) }
        }
    }
}
