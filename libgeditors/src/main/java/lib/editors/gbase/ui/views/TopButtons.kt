package lib.editors.gbase.ui.views

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.view.isGone
import lib.editors.gbase.R
import lib.editors.gbase.topbar.foldedButtons

/**
 * The buttons at the end of the top bar. On a narrow screen the document's name needs room too:
 * the ones that are used least give theirs up and are in the menu instead ([folded]).
 */
class TopButtons @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs) {

    /** Those that apply but have no room, for the menu. */
    var folded: List<View> = emptyList()
        private set

    private val density = resources.displayMetrics.density
    private val full = mutableMapOf<View, Int>()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val buttons = (0 until childCount).map { getChildAt(it) }
        val widths = buttons.map { button -> full.getOrPut(button) { button.layoutParams.width }.let { if (button.isGone) 0 else it } }
        // The bar's whole width comes here: its other button and the name are beside these
        val room = MeasureSpec.getSize(widthMeasureSpec) - (REST_DP * density).toInt()
        val indices = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) emptySet()
        else foldedButtons(widths, FOLDING.map { id -> buttons.indexOfFirst { it.id == id } }.filter { it >= 0 }, room)
        folded = indices.sorted().map { buttons[it] }
        buttons.forEachIndexed { index, button ->
            // Only this view's own children, right before they are measured: no layout to ask for
            button.layoutParams.width = if (index in indices) 0 else full.getValue(button)
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onViewRemoved(child: View) {
        super.onViewRemoved(child)
        full.remove(child)?.let { child.layoutParams?.width = it }
    }

    override fun generateDefaultLayoutParams(): LayoutParams = LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT)

    private companion object {
        /** The button to close the document and the least room for its name. */
        const val REST_DP = 48 + 104

        // The least needed first: comments are in the navigation too, the slideshow in the toolbar. Undoing and the menu itself stay
        val FOLDING = listOf(R.id.toolComments, R.id.toolSlideshow, R.id.toolShare, R.id.toolNavigation)
    }
}
