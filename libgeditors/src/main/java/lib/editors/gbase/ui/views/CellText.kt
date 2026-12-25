package lib.editors.gbase.ui.views

import android.content.Context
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

    override fun onKeyPreIme(keyCode: Int, event: KeyEvent): Boolean {
        val isEscape = keyCode == KeyEvent.KEYCODE_ESCAPE && event.flags and KeyEvent.FLAG_SOFT_KEYBOARD == 0
        return isEscape && dispatchKeyEvent(event) || super.onKeyPreIme(keyCode, event)
    }
}
