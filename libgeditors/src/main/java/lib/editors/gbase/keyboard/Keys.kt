package lib.editors.gbase.keyboard

import android.view.KeyEvent

// Keys as the engine (sdkjs) takes them, by the web's key codes: for typing into documents and into
// shapes on sheets

internal val CLIPBOARD_KEYS = setOf(KeyEvent.KEYCODE_X, KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_V, KeyEvent.KEYCODE_A)

internal const val KEY_BACKSPACE = 8
internal const val KEY_ENTER = 13
internal const val KEY_DELETE = 46

/**
 * A key pressed with its modifiers. [char] is what it writes in the keyboard's language with Shift
 * and without Ctrl: signs like ] are on other keys in each. [alt] is any of the two: the right one
 * (AltGr) writes characters, so on its own it is no shortcut.
 */
data class KeyPress(
    val keyCode: Int,
    val char: Char? = null,
    val ctrl: Boolean = false,
    val shift: Boolean = false,
    val alt: Boolean = false
)

fun KeyEvent.press(): KeyPress {
    val char = getUnicodeChar(metaState and (KeyEvent.META_SHIFT_MASK or KeyEvent.META_CAPS_LOCK_ON))
    return KeyPress(keyCode, char.takeIf { it in 1..0xFFFF }?.toChar(), isCtrlPressed, isShiftPressed, isAltPressed)
}

/** Whether it writes a character, so that it is for the document even when a button has the focus (Space presses it). */
fun KeyPress.writes(): Boolean = char != null && !char.isISOControl() && !char.isWhitespace() && !ctrl && !alt

/** A key for the engine. */
data class EngineKey(val code: Int, val shift: Boolean = false, val ctrl: Boolean = false, val alt: Boolean = false)

/**
 * The key for the engine, which has the desktop editors' shortcuts; null for the ones that write
 * a character.
 */
fun engineKeyOf(press: KeyPress): EngineKey? {
    val code = when (press.keyCode) {
        KeyEvent.KEYCODE_DEL -> KEY_BACKSPACE
        KeyEvent.KEYCODE_FORWARD_DEL -> KEY_DELETE
        KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> KEY_ENTER
        KeyEvent.KEYCODE_TAB -> 9
        KeyEvent.KEYCODE_ESCAPE -> 27
        KeyEvent.KEYCODE_PAGE_UP -> 33
        KeyEvent.KEYCODE_PAGE_DOWN -> 34
        KeyEvent.KEYCODE_MOVE_END -> 35
        KeyEvent.KEYCODE_MOVE_HOME -> 36
        KeyEvent.KEYCODE_DPAD_LEFT -> 37
        KeyEvent.KEYCODE_DPAD_UP -> 38
        KeyEvent.KEYCODE_DPAD_RIGHT -> 39
        KeyEvent.KEYCODE_DPAD_DOWN -> 40
        KeyEvent.KEYCODE_F9 -> 120
        else -> null
    }
    if (code != null) return EngineKey(code, press.shift, press.ctrl, press.ctrl && press.alt)
    if (!press.ctrl) return null
    return when (press.keyCode) {
        in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> EngineKey(65 + press.keyCode - KeyEvent.KEYCODE_A, press.shift, true, press.alt)
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> EngineKey(48 + press.keyCode - KeyEvent.KEYCODE_0, press.shift, true, press.alt)
        KeyEvent.KEYCODE_SPACE -> EngineKey(32, press.shift, true, press.alt)
        // Shift is only what this keyboard has the sign with
        else -> SIGNS[press.char]?.let { EngineKey(it, ctrl = true, alt = press.alt) }
    }
}

// Larger and smaller letters also with Word's Ctrl+Shift+> and <
private val SIGNS = mapOf(']' to 221, '>' to 221, '[' to 219, '<' to 219, '.' to 190, ',' to 188)

/** What the app itself does on a key. */
enum class Shortcut {
    SEARCH, REPLACE, SAVE, SAVE_COPY, PRINT, ZOOM_IN, ZOOM_OUT, ZOOM_RESET, CONTEXT_MENU,
    PASTE_TEXT, COPY_FORMAT, PASTE_FORMAT, LINK, EQUATION, CASE, READ_ALOUD, COMMANDS
}

fun shortcutOf(press: KeyPress): Shortcut? = when {
    press.keyCode == KeyEvent.KEYCODE_MENU || press.keyCode == KeyEvent.KEYCODE_F10 && press.shift -> Shortcut.CONTEXT_MENU
    press.keyCode == KeyEvent.KEYCODE_F3 && press.shift -> Shortcut.CASE
    press.alt && press.ctrl -> when (press.keyCode) {
        KeyEvent.KEYCODE_C -> Shortcut.COPY_FORMAT
        KeyEvent.KEYCODE_V -> Shortcut.PASTE_FORMAT
        KeyEvent.KEYCODE_SPACE -> Shortcut.READ_ALOUD
        else -> null
    }
    // As in Word
    press.alt && press.keyCode == KeyEvent.KEYCODE_Q && press.char?.isLetter() != false -> Shortcut.COMMANDS
    press.alt -> Shortcut.EQUATION.takeIf { press.char == '=' }
    !press.ctrl -> null
    press.keyCode == KeyEvent.KEYCODE_F && !press.shift -> Shortcut.SEARCH
    press.keyCode == KeyEvent.KEYCODE_H && !press.shift -> Shortcut.REPLACE
    press.keyCode == KeyEvent.KEYCODE_S -> if (press.shift) Shortcut.SAVE_COPY else Shortcut.SAVE
    press.keyCode == KeyEvent.KEYCODE_P && !press.shift -> Shortcut.PRINT
    press.keyCode == KeyEvent.KEYCODE_V && press.shift -> Shortcut.PASTE_TEXT
    press.keyCode == KeyEvent.KEYCODE_C && press.shift -> Shortcut.COPY_FORMAT
    press.keyCode == KeyEvent.KEYCODE_K -> if (press.shift) Shortcut.COMMANDS else Shortcut.LINK
    press.keyCode == KeyEvent.KEYCODE_0 && !press.shift -> Shortcut.ZOOM_RESET
    press.char == '+' || press.char == '=' && !press.shift -> Shortcut.ZOOM_IN
    press.char == '-' && !press.shift -> Shortcut.ZOOM_OUT
    else -> null
}

/** What keys do on cells, besides moving, typing and the clipboard: as in Excel. */
enum class SheetAction {
    LAST_CELL, EXTEND_TO_LAST_CELL, SELECT_COLUMNS, SELECT_ROWS, NEXT_SHEET, PREVIOUS_SHEET,
    FILL_DOWN, FILL_RIGHT, SUM, FILTER, TODAY, NOW, STRIKEOUT, FORMAT,
    GENERAL, NUMBER, TIME, DATE, CURRENCY, PERCENT
}

fun sheetActionOf(press: KeyPress): SheetAction? = when {
    press.alt -> SheetAction.SUM.takeIf { !press.ctrl && press.char == '=' }
    press.keyCode == KeyEvent.KEYCODE_SPACE && press.shift && !press.ctrl -> SheetAction.SELECT_ROWS
    !press.ctrl -> null
    // Before the digits: some keyboards write them with Shift
    press.char == ';' -> SheetAction.TODAY
    press.char == ':' -> SheetAction.NOW
    press.keyCode == KeyEvent.KEYCODE_MOVE_END -> if (press.shift) SheetAction.EXTEND_TO_LAST_CELL else SheetAction.LAST_CELL
    press.shift -> when (press.keyCode) {
        KeyEvent.KEYCODE_L -> SheetAction.FILTER
        KeyEvent.KEYCODE_GRAVE -> SheetAction.GENERAL
        KeyEvent.KEYCODE_1 -> SheetAction.NUMBER
        KeyEvent.KEYCODE_2 -> SheetAction.TIME
        KeyEvent.KEYCODE_3 -> SheetAction.DATE
        KeyEvent.KEYCODE_4 -> SheetAction.CURRENCY
        KeyEvent.KEYCODE_5 -> SheetAction.PERCENT
        else -> null
    }
    else -> when (press.keyCode) {
        KeyEvent.KEYCODE_SPACE -> SheetAction.SELECT_COLUMNS
        KeyEvent.KEYCODE_PAGE_DOWN -> SheetAction.NEXT_SHEET
        KeyEvent.KEYCODE_PAGE_UP -> SheetAction.PREVIOUS_SHEET
        KeyEvent.KEYCODE_D -> SheetAction.FILL_DOWN
        KeyEvent.KEYCODE_R -> SheetAction.FILL_RIGHT
        KeyEvent.KEYCODE_5 -> SheetAction.STRIKEOUT
        KeyEvent.KEYCODE_1 -> SheetAction.FORMAT
        else -> null
    }
}

/** What a physical keyboard's keys do while a cell is typed into: they enter it and go on to the next one, or drop what was typed. */
enum class CellKey { UP, DOWN, LEFT, RIGHT, NEW_LINE, CANCEL, FIX }

/** [overCell]: what is typed replaces the cell, so arrows go on to the next one; else they move in its text. */
fun cellKeyOf(press: KeyPress, overCell: Boolean): CellKey? = when (press.keyCode) {
    KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> when {
        press.ctrl -> null
        press.alt -> CellKey.NEW_LINE
        press.shift -> CellKey.UP
        else -> CellKey.DOWN
    }
    KeyEvent.KEYCODE_TAB -> if (press.shift) CellKey.LEFT else CellKey.RIGHT
    KeyEvent.KEYCODE_ESCAPE -> CellKey.CANCEL
    // The reference at the cursor: A1, $A$1, A$1, $A1
    KeyEvent.KEYCODE_F4 -> if (press.shift || press.ctrl || press.alt) null else CellKey.FIX
    else -> if (!overCell || press.shift || press.ctrl || press.alt) null else when (press.keyCode) {
        KeyEvent.KEYCODE_DPAD_UP -> CellKey.UP
        KeyEvent.KEYCODE_DPAD_DOWN -> CellKey.DOWN
        KeyEvent.KEYCODE_DPAD_LEFT -> CellKey.LEFT
        KeyEvent.KEYCODE_DPAD_RIGHT -> CellKey.RIGHT
        else -> null
    }
}
