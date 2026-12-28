package lib.editors.gbase.ui.activities

import android.app.Activity
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.TooltipCompat
import androidx.core.view.isVisible
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorState
import lib.editors.gbase.R
import lib.editors.gbase.ui.views.DocumentView
import lib.editors.resources.R as Resources

/**
 * Redacting a PDF: what is dragged over, or a text wherever it is, is marked first, and then deleted
 * from the pages, which stay black there. [edit] runs a command, and tells when the state has come.
 */
internal class RedactUi(
    private val activity: Activity,
    private val documentView: DocumentView,
    private val edit: (onDone: () -> Unit, command: EditorDocument.() -> EditorState) -> Unit,
    private val tell: (String) -> Unit,
    private val onShown: (Boolean) -> Unit
) {

    private val density = activity.resources.displayMetrics.density
    private var marks = 0

    private val text = TextView(activity).apply {
        textSize = 15f
        maxLines = 2
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        Accessibility.live(this)
    }
    private val apply = TextView(activity).apply {
        setText(Resources.string.editors_redact_apply)
        textSize = 15f
        gravity = Gravity.CENTER
        minHeight = dp(48)
        setPaddingRelative(dp(12), 0, dp(12), 0)
        val accent = TypedValue()
        activity.theme.resolveAttribute(android.R.attr.colorAccent, accent, true)
        setTextColor(accent.data)
        setBackgroundResource(R.drawable.editor_tool_background)
        setOnClickListener { askToApply() }
    }

    val bar: View = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val background = TypedValue()
        activity.theme.resolveAttribute(android.R.attr.colorBackground, background, true)
        setBackgroundColor(background.data)
        elevation = 4 * density
        isVisible = false
        setPaddingRelative(dp(16), 0, dp(4), 0)
        addView(text)
        addView(button(Resources.drawable.ic_editor_search, Resources.string.editors_redact_text) { askText() })
        addView(apply)
        addView(button(Resources.drawable.ic_editor_close, Resources.string.editors_close) { close {} })
        Accessibility.pane(this, activity.getString(Resources.string.editors_redact))
    }

    val isShown get() = bar.isVisible

    fun show() {
        if (isShown) return
        bar.isVisible = true
        onShown(true)
        documentView.onAreaPicked = { page, x1, y1, x2, y2 -> edit({}) { redactArea(page, x1, y1, x2, y2) } }
        update(marks)
    }

    fun update(count: Int) {
        marks = count
        text.text = if (count == 0) activity.getString(Resources.string.editors_redact_hint)
        else activity.resources.getQuantityString(Resources.plurals.editors_redact_marks, count, count)
        apply.isEnabled = count > 0
        apply.alpha = if (count > 0) 1f else DISABLED_ALPHA
    }

    /** Closes it, once what is only marked was deleted or left as it was: a mark alone hides nothing. */
    fun close(onClosed: () -> Unit) {
        if (marks == 0) {
            hide()
            onClosed()
            return
        }
        EditorDialog(activity)
            .setTitle(Resources.string.editors_redact)
            .setMessage(Resources.string.editors_redact_pending)
            .setPositiveButton(Resources.string.editors_redact_apply) { _, _ ->
                applyMarks {
                    hide()
                    onClosed()
                }
            }
            .setNegativeButton(Resources.string.editors_redact_discard) { _, _ ->
                edit({
                    hide()
                    onClosed()
                }) { clearRedactions() }
            }
            .setNeutralButton(android.R.string.cancel, null)
            .show()
    }

    private fun hide() {
        bar.isVisible = false
        documentView.onAreaPicked = null
        onShown(false)
    }

    private fun askToApply() {
        EditorDialog(activity)
            .setTitle(Resources.string.editors_redact_question)
            .setMessage(Resources.string.editors_redact_explained)
            .setPositiveButton(Resources.string.editors_redact_apply) { _, _ -> applyMarks { tell(activity.getString(Resources.string.editors_redact_done)) } }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun applyMarks(onDone: () -> Unit) = edit(onDone) { applyRedactions() }

    private fun askText() {
        val input = EditText(activity).apply {
            isSingleLine = true
            hint = activity.getString(Resources.string.editors_redact_text_hint)
            imeOptions = EditorInfo.IME_ACTION_DONE
        }
        val dialog = EditorDialog(activity)
            .setTitle(Resources.string.editors_redact_text)
            .setView(FrameLayout(activity).apply {
                setPaddingRelative(dp(24), 0, dp(24), 0)
                addView(input)
            })
            .setPositiveButton(Resources.string.editors_redact_mark) { _, _ -> input.text.toString().trim().takeIf { it.isNotEmpty() }?.let(::mark) }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        input.setOnEditorActionListener { _, _, _ ->
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            true
        }
        dialog.show()
        input.requestFocus()
    }

    private fun mark(words: String) {
        val before = marks
        edit({ if (marks == before) tell(activity.getString(Resources.string.editors_redact_not_found)) }) { redactText(words) }
    }

    private fun dp(value: Int) = (value * density).toInt()

    private fun button(icon: Int, description: Int, onClick: () -> Unit) = ImageButton(activity).apply {
        layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
        setImageResource(icon)
        contentDescription = activity.getString(description)
        TooltipCompat.setTooltipText(this, contentDescription)
        setPaddingRelative(dp(12), dp(12), dp(12), dp(12))
        scaleType = ImageView.ScaleType.FIT_CENTER
        setBackgroundResource(R.drawable.editor_tool_background)
        setOnClickListener { onClick() }
    }

    private companion object {
        const val DISABLED_ALPHA = 0.4f
    }
}
