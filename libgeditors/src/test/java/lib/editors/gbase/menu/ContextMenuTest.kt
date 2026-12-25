package lib.editors.gbase.menu

import lib.editors.gbase.menu.MenuAction.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContextMenuTest {

    private val text = MenuPlace(editable = true)

    @Test
    fun `at the cursor`() {
        assertEquals(listOf(listOf(SELECT_ALL), listOf(LINK), listOf(READ_ALOUD), listOf(COPY_FORMAT, TEXT_FORMAT)), textMenu(text))
        assertEquals(listOf(PASTE, SELECT_ALL), textMenu(text.copy(canPaste = true)).first())
    }

    @Test
    fun `a copied format can be given to what is there`() {
        assertEquals(listOf(COPY_FORMAT, PASTE_FORMAT, TEXT_FORMAT), textMenu(text.copy(formatCopied = true)).last())
        assertEquals(listOf(COPY_FORMAT, PASTE_FORMAT, CELL_FORMAT), cellMenu(text.copy(formatCopied = true)).last())
    }

    @Test
    fun `an equation is changed from its menu`() {
        assertTrue(textMenu(text.copy(equation = true)).contains(listOf(EQUATION)))
        assertFalse(textMenu(text).contains(listOf(EQUATION)))
    }

    @Test
    fun `pasting only the text when there is a format to leave out`() {
        assertEquals(listOf(PASTE, PASTE_TEXT, SELECT_ALL), textMenu(text.copy(canPaste = true, pastesFormat = true)).first())
    }

    @Test
    fun `on selected text`() {
        val menu = textMenu(text.copy(selection = true, canPaste = true, canComment = true))
        assertEquals(listOf(listOf(CUT, COPY, PASTE, SELECT_ALL), listOf(LINK, COMMENT), listOf(READ_ALOUD), listOf(COPY_FORMAT, TEXT_FORMAT)), menu)
    }

    @Test
    fun `a wrong word's suggestions come first`() {
        assertEquals(listOf(SPELLING), textMenu(text.copy(misspelled = true)).first())
        // Not for one selected with more
        assertFalse(textMenu(text.copy(misspelled = true, drawing = true)).contains(listOf(SPELLING)))
    }

    @Test
    fun `in a table`() {
        assertTrue(textMenu(text.copy(table = true)).contains(listOf(TABLE_INSERT, TABLE_DELETE, TABLE_FORMAT)))
        assertTrue(textMenu(text.copy(table = true, canMerge = true)).contains(listOf(TABLE_INSERT, TABLE_DELETE, TABLE_MERGE, TABLE_FORMAT)))
    }

    @Test
    fun `a picture`() {
        val menu = textMenu(text.copy(selection = true, drawing = true, canPaste = true))
        assertEquals(listOf(listOf(CUT, COPY, PASTE), listOf(DELETE), listOf(LINK), listOf(COPY_FORMAT, DRAWING_FORMAT)), menu)
    }

    @Test
    fun `only reading`() {
        assertEquals(listOf(listOf(READ_ALOUD)), textMenu(MenuPlace(editable = false, canPaste = true)))
        assertEquals(listOf(listOf(COPY), listOf(COMMENT), listOf(READ_ALOUD)), textMenu(MenuPlace(editable = false, selection = true, canComment = true)))
    }

    @Test
    fun `on cells`() {
        assertEquals(
            listOf(listOf(CUT, COPY, PASTE), listOf(CELLS_INSERT, CELLS_DELETE, CLEAR), listOf(SORT_FILTER), listOf(LINK, COMMENT), listOf(READ_ALOUD), listOf(COPY_FORMAT, CELL_FORMAT)),
            cellMenu(MenuPlace(editable = true, canPaste = true, canComment = true))
        )
        assertTrue(cellMenu(MenuPlace(editable = true, selection = true)).contains(listOf(CELLS_INSERT, CELLS_DELETE, FILL, CLEAR)))
        assertEquals(listOf(listOf(CUT, COPY), listOf(DELETE), listOf(DRAWING_FORMAT)), cellMenu(MenuPlace(editable = true, drawing = true)))
    }
}
