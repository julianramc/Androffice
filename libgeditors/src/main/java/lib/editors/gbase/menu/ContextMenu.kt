package lib.editors.gbase.menu

/** What the menu of a right click offers. */
enum class MenuAction {
    SPELLING,
    CUT, COPY, PASTE, PASTE_TEXT, SELECT_ALL, DELETE,
    COMMENT,
    TABLE_INSERT, TABLE_DELETE, TABLE_MERGE, TABLE_FORMAT,
    DRAWING_FORMAT, TEXT_FORMAT,
    CELLS_INSERT, CELLS_DELETE, FILL, CLEAR, CELL_FORMAT
}

/** What was clicked, and what can be done with it. */
data class MenuPlace(
    val editable: Boolean,
    /** Text is selected; on sheets, more than a cell. */
    val selection: Boolean = false,
    /** A picture, shape or chart is selected. */
    val drawing: Boolean = false,
    val table: Boolean = false,
    /** Cells of the table are selected that can become one. */
    val canMerge: Boolean = false,
    val misspelled: Boolean = false,
    val canPaste: Boolean = false,
    /** What would be pasted has a format, not only text. */
    val pastesFormat: Boolean = false,
    val canComment: Boolean = false
)

/** The menu on a page or slide, in groups. */
fun textMenu(place: MenuPlace): List<List<MenuAction>> = groups(
    listOfNotNull(MenuAction.SPELLING.takeIf { place.misspelled && place.editable && !place.drawing }),
    listOfNotNull(
        MenuAction.CUT.takeIf { place.editable && (place.selection || place.drawing) },
        MenuAction.COPY.takeIf { place.selection || place.drawing },
        MenuAction.PASTE.takeIf { place.editable && place.canPaste },
        MenuAction.PASTE_TEXT.takeIf { place.editable && place.canPaste && place.pastesFormat },
        MenuAction.SELECT_ALL.takeIf { place.editable && !place.drawing }
    ),
    listOfNotNull(MenuAction.DELETE.takeIf { place.editable && place.drawing }),
    if (!place.editable || !place.table || place.drawing) emptyList() else listOfNotNull(
        MenuAction.TABLE_INSERT, MenuAction.TABLE_DELETE, MenuAction.TABLE_MERGE.takeIf { place.canMerge }, MenuAction.TABLE_FORMAT
    ),
    listOfNotNull(MenuAction.COMMENT.takeIf { place.canComment && place.selection && !place.drawing }),
    listOfNotNull((if (place.drawing) MenuAction.DRAWING_FORMAT else MenuAction.TEXT_FORMAT).takeIf { place.editable })
)

/** The menu on cells, in groups. */
fun cellMenu(place: MenuPlace): List<List<MenuAction>> = groups(
    listOfNotNull(
        MenuAction.CUT.takeIf { place.editable },
        MenuAction.COPY,
        MenuAction.PASTE.takeIf { place.editable && place.canPaste },
        MenuAction.PASTE_TEXT.takeIf { place.editable && place.canPaste && place.pastesFormat }
    ),
    when {
        !place.editable -> emptyList()
        place.drawing -> listOf(MenuAction.DELETE)
        else -> listOfNotNull(MenuAction.CELLS_INSERT, MenuAction.CELLS_DELETE, MenuAction.FILL.takeIf { place.selection }, MenuAction.CLEAR)
    },
    listOfNotNull(MenuAction.COMMENT.takeIf { place.canComment && !place.drawing }),
    listOfNotNull((if (place.drawing) MenuAction.DRAWING_FORMAT else MenuAction.CELL_FORMAT).takeIf { place.editable })
)

private fun groups(vararg groups: List<MenuAction>) = groups.filter { it.isNotEmpty() }
