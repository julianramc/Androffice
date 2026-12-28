package lib.editors.gbase.keyboard

import android.view.KeyEvent.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeysTest {

    private fun engine(keyCode: Int, char: Char? = null, ctrl: Boolean = false, shift: Boolean = false, alt: Boolean = false) =
        engineKeyOf(KeyPress(keyCode, char, ctrl, shift, alt))

    @Test
    fun `keys that move or delete go to the engine`() {
        assertEquals(EngineKey(37), engine(KEYCODE_DPAD_LEFT))
        assertEquals(EngineKey(39, shift = true, ctrl = true), engine(KEYCODE_DPAD_RIGHT, ctrl = true, shift = true))
        assertEquals(EngineKey(KEY_BACKSPACE), engine(KEYCODE_DEL))
        assertEquals(EngineKey(KEY_ENTER, ctrl = true), engine(KEYCODE_ENTER, '\n', ctrl = true))
        assertEquals(EngineKey(120), engine(KEYCODE_F9))
    }

    @Test
    fun `characters are written, not sent as keys`() {
        assertNull(engine(KEYCODE_A, 'a'))
        assertNull(engine(KEYCODE_1, '1'))
        assertNull(engine(KEYCODE_SPACE, ' '))
        assertNull(engine(KEYCODE_RIGHT_BRACKET, ']'))
        // Alt writes other characters
        assertNull(engine(KEYCODE_Q, '@', alt = true))
    }

    @Test
    fun `with Ctrl they are shortcuts of the engine`() {
        assertEquals(EngineKey(76, shift = true, ctrl = true), engine(KEYCODE_L, 'L', ctrl = true, shift = true))
        assertEquals(EngineKey(49, ctrl = true, alt = true), engine(KEYCODE_1, '1', ctrl = true, alt = true))
        assertEquals(EngineKey(32, ctrl = true), engine(KEYCODE_SPACE, ' ', ctrl = true))
        assertEquals(EngineKey(53, ctrl = true), engine(KEYCODE_5, '5', ctrl = true))
    }

    @Test
    fun `signs are the ones the keyboard writes`() {
        assertEquals(EngineKey(221, ctrl = true), engine(KEYCODE_RIGHT_BRACKET, ']', ctrl = true))
        // A Spanish keyboard has ] with Shift, on another key
        assertEquals(EngineKey(221, ctrl = true), engine(KEYCODE_BACKSLASH, ']', ctrl = true, shift = true))
        assertEquals(EngineKey(219, ctrl = true), engine(KEYCODE_APOSTROPHE, '[', ctrl = true, shift = true))
        // Word's Ctrl+Shift+> and <
        assertEquals(EngineKey(221, ctrl = true), engine(KEYCODE_PERIOD, '>', ctrl = true, shift = true))
        assertEquals(EngineKey(219, ctrl = true), engine(KEYCODE_COMMA, '<', ctrl = true, shift = true))
        assertEquals(EngineKey(190, ctrl = true), engine(KEYCODE_PERIOD, '.', ctrl = true))
        assertNull(engine(KEYCODE_SLASH, '/', ctrl = true))
    }

    private fun shortcut(keyCode: Int, char: Char? = null, shift: Boolean = false, alt: Boolean = false, ctrl: Boolean = true) =
        shortcutOf(KeyPress(keyCode, char, ctrl, shift, alt))

    @Test
    fun `the app's own shortcuts`() {
        assertEquals(Shortcut.SEARCH, shortcut(KEYCODE_F, 'f'))
        assertEquals(Shortcut.REPLACE, shortcut(KEYCODE_H, 'h'))
        assertEquals(Shortcut.SAVE, shortcut(KEYCODE_S, 's'))
        assertEquals(Shortcut.SAVE_COPY, shortcut(KEYCODE_S, 'S', shift = true))
        assertEquals(Shortcut.PRINT, shortcut(KEYCODE_P, 'p'))
        assertEquals(Shortcut.PASTE_TEXT, shortcut(KEYCODE_V, 'V', shift = true))
        assertEquals(Shortcut.LINK, shortcut(KEYCODE_K, 'k'))
        assertEquals(Shortcut.COMMANDS, shortcut(KEYCODE_K, 'K', shift = true))
        assertEquals(Shortcut.COMMANDS, shortcut(KEYCODE_Q, 'q', alt = true, ctrl = false))
        assertEquals(Shortcut.COPY_FORMAT, shortcut(KEYCODE_C, 'C', shift = true))
        assertEquals(Shortcut.COPY_FORMAT, shortcut(KEYCODE_C, 'c', alt = true))
        assertEquals(Shortcut.PASTE_FORMAT, shortcut(KEYCODE_V, 'v', alt = true))
        assertEquals(Shortcut.READ_ALOUD, shortcut(KEYCODE_SPACE, ' ', alt = true))
        assertEquals(Shortcut.EQUATION, shortcut(KEYCODE_EQUALS, '=', alt = true, ctrl = false))
        assertEquals(Shortcut.CASE, shortcut(KEYCODE_F3, shift = true, ctrl = false))
        assertEquals(Shortcut.ZOOM_IN, shortcut(KEYCODE_EQUALS, '='))
        assertEquals(Shortcut.ZOOM_IN, shortcut(KEYCODE_EQUALS, '+', shift = true))
        assertEquals(Shortcut.ZOOM_IN, shortcut(KEYCODE_NUMPAD_ADD, '+'))
        assertEquals(Shortcut.ZOOM_OUT, shortcut(KEYCODE_MINUS, '-'))
        assertEquals(Shortcut.ZOOM_RESET, shortcut(KEYCODE_0, '0'))
        assertEquals(Shortcut.CONTEXT_MENU, shortcut(KEYCODE_F10, shift = true, ctrl = false))
        assertEquals(Shortcut.CONTEXT_MENU, shortcut(KEYCODE_MENU, ctrl = false))
    }

    @Test
    fun `other keys are not the app's`() {
        assertNull(shortcut(KEYCODE_F, 'f', ctrl = false))
        // The @ of keyboards that have it there
        assertNull(shortcut(KEYCODE_Q, '@', alt = true, ctrl = false))
        // Page numbers in documents, headings
        assertNull(shortcut(KEYCODE_P, 'P', shift = true))
        assertNull(shortcut(KEYCODE_1, '1', alt = true))
        assertNull(shortcut(KEYCODE_V, 'v'))
        assertNull(shortcut(KEYCODE_F, 'f', alt = true))
    }

    private fun sheet(keyCode: Int, char: Char? = null, ctrl: Boolean = true, shift: Boolean = false, alt: Boolean = false) =
        sheetActionOf(KeyPress(keyCode, char, ctrl, shift, alt))

    @Test
    fun `keys on cells`() {
        assertEquals(SheetAction.LAST_CELL, sheet(KEYCODE_MOVE_END))
        assertEquals(SheetAction.EXTEND_TO_LAST_CELL, sheet(KEYCODE_MOVE_END, shift = true))
        assertEquals(SheetAction.SELECT_COLUMNS, sheet(KEYCODE_SPACE, ' '))
        assertEquals(SheetAction.SELECT_ROWS, sheet(KEYCODE_SPACE, ' ', ctrl = false, shift = true))
        assertEquals(SheetAction.FILL_DOWN, sheet(KEYCODE_D, 'd'))
        assertEquals(SheetAction.SUM, sheet(KEYCODE_EQUALS, '=', ctrl = false, alt = true))
        assertEquals(SheetAction.FILTER, sheet(KEYCODE_L, 'L', shift = true))
        assertEquals(SheetAction.FILL_RIGHT, sheet(KEYCODE_R, 'r'))
        assertEquals(SheetAction.NEXT_SHEET, sheet(KEYCODE_PAGE_DOWN))
        assertEquals(SheetAction.PREVIOUS_SHEET, sheet(KEYCODE_PAGE_UP))
        assertEquals(SheetAction.STRIKEOUT, sheet(KEYCODE_5, '5'))
        assertEquals(SheetAction.FORMAT, sheet(KEYCODE_1, '1'))
        assertNull(sheet(KEYCODE_SPACE, ' ', ctrl = false))
        assertNull(sheet(KEYCODE_D, 'd', ctrl = false))
    }

    @Test
    fun `the date and the time, where the keyboard has the signs`() {
        assertEquals(SheetAction.TODAY, sheet(KEYCODE_SEMICOLON, ';'))
        assertEquals(SheetAction.TODAY, sheet(KEYCODE_COMMA, ';', shift = true))
        assertEquals(SheetAction.NOW, sheet(KEYCODE_SEMICOLON, ':', shift = true))
    }

    @Test
    fun `number formats`() {
        val formats = listOf(KEYCODE_1, KEYCODE_2, KEYCODE_3, KEYCODE_4, KEYCODE_5).map { sheet(it, '!', shift = true) }
        assertEquals(listOf(SheetAction.NUMBER, SheetAction.TIME, SheetAction.DATE, SheetAction.CURRENCY, SheetAction.PERCENT), formats)
        assertEquals(SheetAction.GENERAL, sheet(KEYCODE_GRAVE, '~', shift = true))
    }

    private fun cell(keyCode: Int, overCell: Boolean = true, shift: Boolean = false, alt: Boolean = false, ctrl: Boolean = false) =
        cellKeyOf(KeyPress(keyCode, null, ctrl, shift, alt), overCell)

    @Test
    fun `leaving a cell that is typed into`() {
        assertEquals(CellKey.DOWN, cell(KEYCODE_ENTER))
        assertEquals(CellKey.UP, cell(KEYCODE_ENTER, shift = true))
        assertEquals(CellKey.NEW_LINE, cell(KEYCODE_ENTER, alt = true))
        assertEquals(CellKey.RIGHT, cell(KEYCODE_TAB, overCell = false))
        assertEquals(CellKey.LEFT, cell(KEYCODE_TAB, shift = true))
        assertEquals(CellKey.CANCEL, cell(KEYCODE_ESCAPE))
        assertNull(cell(KEYCODE_A))
    }

    @Test
    fun `arrows go on to the next cell only over one`() {
        assertEquals(CellKey.LEFT, cell(KEYCODE_DPAD_LEFT))
        assertEquals(CellKey.UP, cell(KEYCODE_DPAD_UP))
        // In the text of a cell that is changed, they move the cursor; and with Shift they select
        assertNull(cell(KEYCODE_DPAD_LEFT, overCell = false))
        assertNull(cell(KEYCODE_DPAD_LEFT, shift = true))
        assertNull(cell(KEYCODE_DPAD_LEFT, ctrl = true))
    }

    @Test
    fun `F4 fixes the reference being typed`() {
        assertEquals(CellKey.FIX, cellKeyOf(KeyPress(KEYCODE_F4, null, ctrl = false, shift = false, alt = false), overCell = true))
        assertNull(cellKeyOf(KeyPress(KEYCODE_F4, null, ctrl = false, shift = false, alt = true), overCell = false))
    }

    @Test
    fun `characters are for the document, whatever has the focus`() {
        assertTrue(KeyPress(KEYCODE_A, 'a').writes())
        assertTrue(KeyPress(KEYCODE_SEMICOLON, 'Ñ', shift = true).writes())
        // A button's own keys, and shortcuts
        assertFalse(KeyPress(KEYCODE_SPACE, ' ').writes())
        assertFalse(KeyPress(KEYCODE_ENTER, '\n').writes())
        assertFalse(KeyPress(KEYCODE_TAB, '\t').writes())
        assertFalse(KeyPress(KEYCODE_DPAD_LEFT).writes())
        assertFalse(KeyPress(KEYCODE_S, 's', ctrl = true).writes())
        assertFalse(KeyPress(KEYCODE_Q, 'q', alt = true).writes())
    }
}
