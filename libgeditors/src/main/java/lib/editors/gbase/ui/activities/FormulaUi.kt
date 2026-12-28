package lib.editors.gbase.ui.activities

import android.app.Activity
import android.content.res.Configuration
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import lib.editors.base.engine.SheetRegion
import lib.editors.gbase.R
import lib.editors.gbase.formula.FunctionCatalog
import lib.editors.gbase.formula.cycleFixed
import lib.editors.gbase.formula.formulaCall
import lib.editors.resources.R as Resources

/**
 * Help while a cell is edited, in a strip over the keyboard: what the function at the cursor takes,
 * with the argument being written marked, and the signs of formulas, which keyboards hide.
 */
internal class FormulaUi(
    private val activity: Activity,
    private val cell: EditText,
    /** Types a text at the cursor. */
    private val type: (String) -> Unit,
    private val showFunctions: () -> Unit
) {

    var catalog = FunctionCatalog()
        set(value) {
            field = value
            update()
        }

    private val strip = activity.findViewById<View>(R.id.formulaStrip)
    private val help = activity.findViewById<TextView>(R.id.formulaHelp)
    private val keysScroll = activity.findViewById<View>(R.id.formulaKeysScroll)
    private val keys = activity.findViewById<LinearLayout>(R.id.formulaKeys)
    private val density = activity.resources.displayMetrics.density
    private var region = SheetRegion()
    private var prompt: CharSequence? = null

    init {
        Accessibility.pane(keysScroll, activity.getString(Resources.string.editors_formula_keys))
        fillKeys()
    }

    /** The signs the region's formulas have. */
    fun setRegion(new: SheetRegion) {
        if (new == region) return
        region = new
        fillKeys()
        update()
    }

    /** What the selected cell says about itself, shown while nothing is typed. */
    fun setPrompt(text: CharSequence?) {
        prompt = text
        update()
    }

    /** After the text, its cursor or its focus changed. */
    fun update() {
        val editing = cell.hasFocus()
        val line = (if (editing) argumentHelp() else null) ?: prompt
        help.isVisible = line != null
        if (line != null && line.toString() != help.text.toString() || line is Spanned) help.text = line
        keysScroll.isVisible = editing && usesScreenKeyboard()
        strip.isVisible = help.isVisible || keysScroll.isVisible
    }

    private fun usesScreenKeyboard(): Boolean {
        val configuration = activity.resources.configuration
        val hasKeyboard = configuration.keyboard != Configuration.KEYBOARD_NOKEYS && configuration.hardKeyboardHidden == Configuration.HARDKEYBOARDHIDDEN_NO
        return !hasKeyboard || ViewCompat.getRootWindowInsets(cell)?.isVisible(WindowInsetsCompat.Type.ime()) == true
    }

    private fun argumentHelp(): CharSequence? {
        val call = formulaCall(cell.text.toString(), cell.selectionStart) ?: return null
        val function = catalog.of(call.name) ?: return null
        val about = function.help ?: return null
        val text = SpannableStringBuilder(function.name).append("(").append(about.arguments(region.separator)).append(")")
        about.argumentAt(call.argument, region.separator)?.let { (start, end) ->
            val from = function.name.length + 1
            text.setSpan(StyleSpan(Typeface.BOLD), from + start, from + end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.setSpan(ForegroundColorSpan(ContextCompat.getColor(activity, Resources.color.editors_accent)), from + start, from + end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return text.append("  ").append(about.text)
    }

    private fun fillKeys() {
        keys.removeAllViews()
        key("fx", Resources.string.editors_functions) { showFunctions() }.setTypeface(Typeface.SERIF, Typeface.BOLD_ITALIC)
        for (sign in listOf("=", "(", ")", ":", region.separator)) key(sign) { type(sign) }
        key("$", Resources.string.editors_formula_fix) {
            val fixed = cycleFixed(cell.text.toString(), cell.selectionStart)
            if (fixed == null) type("$") else {
                cell.text.replace(0, cell.length(), fixed.first)
                cell.setSelection(fixed.second)
            }
        }
        for (sign in listOf("+", "-", "*", "/", "\"", "&", "<", ">", "%", "^")) key(sign) { type(sign) }
    }

    private fun key(text: String, name: Int? = null, onClick: () -> Unit) = TextView(activity).apply {
        this.text = text
        gravity = Gravity.CENTER
        textSize = 18f
        minWidth = (44 * density).toInt()
        setTextColor(ContextCompat.getColor(context, Resources.color.editors_icon))
        setBackgroundResource(R.drawable.editor_tool_background)
        // The cell keeps the focus, and with it the keyboard
        isFocusable = false
        if (name != null) contentDescription = context.getString(name)
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onClick()
        }
        keys.addView(this, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }
}
