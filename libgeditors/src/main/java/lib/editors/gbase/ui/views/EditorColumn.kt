package lib.editors.gbase.ui.views

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.view.isGone
import lib.editors.gbase.R

/**
 * The editor's bars and its document, one under the other. The toolbar at the bottom floats over
 * the document, which goes on under it; with another bar right above it (the sheets, the slides,
 * a note's) it has its own place under that one.
 */
class EditorColumn @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs) {

    /** The height of the document that the toolbar covers. */
    var covered = 0
        private set(value) {
            if (field == value) return
            field = value
            onCovered?.invoke(value)
        }

    var onCovered: ((height: Int) -> Unit)? = null
        set(value) {
            field = value
            value?.invoke(covered)
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val toolbar = findViewById<View?>(R.id.editorToolbar)
        val params = toolbar?.layoutParams as? MarginLayoutParams
        if (toolbar != null && params != null) {
            val above = (indexOfChild(toolbar) - 1 downTo 0).asSequence().map(::getChildAt).firstOrNull { !it.isGone }
            covered = if (onCovered != null && !toolbar.isGone && above?.id == R.id.editorContent) {
                toolbar.measure(ViewGroup.getChildMeasureSpec(widthMeasureSpec, 0, params.width), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
                toolbar.measuredHeight
            } else 0
            params.topMargin = -covered
            // Over the document alone, not over a panel or the tools beside it
            params.marginEnd = if (covered == 0) 0 else listOf(R.id.editorSidePane, R.id.editorPaneDivider, R.id.editorToolSpace)
                .mapNotNull { findViewById<View?>(it) }.filterNot { it.isGone }.sumOf { it.layoutParams.width.coerceAtLeast(0) }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
