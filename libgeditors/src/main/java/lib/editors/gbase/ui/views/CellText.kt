package lib.editors.gbase.ui.views

import android.content.Context
import android.os.SystemClock
import android.util.AttributeSet
import android.view.KeyEvent
import androidx.appcompat.widget.AppCompatEditText

/**
 * The formula bar's text. The screen's keyboard takes the Escape of a physical one to close
 * itself, and only the next one would get here: the first one is the cell's.
 */
class CellText @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.appcompat.R.attr.editTextStyle
) : AppCompatEditText(context, attrs, defStyleAttr) {

    private var startedAt = 0L

    /** The cursor moved. */
    var onCursor: (() -> Unit)? = null

    /**
     * The first letter was typed on the sheet, and the rest is typed here. The screen's keyboard,
     * which physical keys go through, takes a moment to change to this field and loses the letters
     * of fast typing meanwhile: they are taken before it.
     */
    fun startTyping() {
        startedAt = SystemClock.uptimeMillis()
    }

    override fun onKeyPreIme(keyCode: Int, event: KeyEvent): Boolean {
        val isStarting = startedAt > 0 && event.eventTime < startedAt + KEYBOARD_CHANGES_MS && event.unicodeChar != 0 && !event.isCtrlPressed
        val isPhysical = event.flags and KeyEvent.FLAG_SOFT_KEYBOARD == 0
        return isPhysical && (keyCode == KeyEvent.KEYCODE_ESCAPE || isStarting) && dispatchKeyEvent(event) || super.onKeyPreIme(keyCode, event)
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        onCursor?.invoke()
    }

    private companion object {
        const val KEYBOARD_CHANGES_MS = 1000
    }
}
