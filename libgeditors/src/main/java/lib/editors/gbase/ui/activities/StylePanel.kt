package lib.editors.gbase.ui.activities

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.editors.base.engine.Alignment
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorEngine
import lib.editors.base.engine.EditorState
import lib.editors.base.engine.StyleFormat
import lib.editors.gbase.tools.Steps
import lib.editors.resources.R as Resources

/**
 * Text documents: what a paragraph style is like. Each change goes to all the text that has it,
 * at once, and is undone as any other.
 */
internal class StylePanel(
    context: Context,
    private val scope: CoroutineScope,
    private val document: () -> EditorDocument?,
    private val panels: PanelHost,
    private val colorPicker: ColorPicker,
    private val edit: (EditorDocument.() -> EditorState) -> Unit
) : PanelBuilder<StyleFormat>(context) {

    private val fontChooser = FontChooser(context, panels)
    private var name = ""
    private var format = StyleFormat()
    private var fonts = emptyList<String>()
    private var documentFonts = emptyList<String>()

    /** What the styles' pictures have above them: changing the [current] one, and a new one. */
    fun header(current: String, onBack: () -> Unit): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPaddingRelative(dp(8), 0, dp(8), dp(8))
        if (current.isNotEmpty()) {
            command(context.getString(Resources.string.editors_style_modify, EditorTranslations.styleName(context, current))) { show(current, onBack) }
        }
        command(context.getString(Resources.string.editors_style_new)) { askName(onBack) }
    }

    private fun LinearLayout.command(text: String, onClick: () -> Unit) = button(text, onClick).apply {
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    }

    fun show(style: String, onBack: () -> Unit) {
        scope.launch {
            val document = document() ?: return@launch
            val loaded = withContext(EditorEngine.dispatcher) {
                runCatching { Triple(document.styleFormat(style), document.fonts(), document.documentFonts()) }.getOrNull()
            } ?: return@launch
            format = loaded.first ?: return@launch
            name = style
            fonts = loaded.second
            documentFonts = loaded.third
            open(onBack)
        }
    }

    private fun open(onBack: () -> Unit) {
        updaters.clear()
        val again = { open(onBack) }
        lateinit var colors: ColorPicker.Row
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(16), 0, dp(16), dp(24))
            row {
                selector(Resources.string.editors_format_font, { it.font.ifEmpty { "—" } }) {
                    fontChooser.choose(fonts, documentFonts, format.font, again) { font -> change { copy(font = font) } }
                }
                button("−") { change { copy(size = Steps.next(this.size, 1.0, up = false).coerceAtLeast(1.0)) } }
                    .contentDescription = context.getString(Resources.string.editors_format_size_down)
                val size = TextView(context).apply { gravity = Gravity.CENTER; minWidth = dp(40) }.also { addView(it) }
                updaters += {
                    size.text = Steps.text(it.size)
                    size.contentDescription = context.getString(Resources.string.editors_format_size) + " " + size.text
                }
                button("+") { change { copy(size = Steps.next(this.size, 1.0, up = true).coerceAtMost(Steps.MAX_POINTS)) } }
                    .contentDescription = context.getString(Resources.string.editors_format_size_up)
            }
            scrollRow {
                group {
                    icon(Resources.drawable.ic_editor_bold, Resources.string.editors_bold, { it.bold }) { change { copy(bold = !bold) } }
                    icon(Resources.drawable.ic_editor_italic, Resources.string.editors_italic, { it.italic }) { change { copy(italic = !italic) } }
                    icon(Resources.drawable.ic_editor_underline, Resources.string.editors_underline, { it.underline }) { change { copy(underline = !underline) } }
                }
                group {
                    for ((alignment, icon, label) in ALIGNMENTS) icon(icon, label, { it.align == alignment }) { change { copy(align = alignment) } }
                }
            }
            caption(Resources.string.editors_format_color)
            colors = colorPicker.Row(Resources.string.editors_format_color, Resources.string.editors_color_automatic, again) { color -> change { copy(color = color.orEmpty()) } }
            addView(colors.view)
            updaters += { colors.mark(it.color) }
            caption(Resources.string.editors_format_line_spacing)
            scrollRow {
                for (lines in LINES) choice(Steps.text(lines), { it.lineRule == Steps.LINE_MULTIPLE && Math.abs(it.line - lines) < 0.01 }) {
                    change { copy(lineRule = Steps.LINE_MULTIPLE, line = lines) }
                }
            }
            caption(Resources.string.editors_format_space_before)
            stepper(Resources.string.editors_format_space_before, { points(it.beforeMm) }, { change { copy(beforeMm = Steps.nextPoint(beforeMm, up = false)) } }) {
                change { copy(beforeMm = Steps.nextPoint(beforeMm, up = true)) }
            }
            caption(Resources.string.editors_format_space_after)
            stepper(Resources.string.editors_format_space_after, { points(it.afterMm) }, { change { copy(afterMm = Steps.nextPoint(afterMm, up = false)) } }) {
                change { copy(afterMm = Steps.nextPoint(afterMm, up = true)) }
            }
            command(context.getString(Resources.string.editors_style_match)) {
                edit { styleFromSelection(name) }
                show(name, onBack)
            }
        }
        panels.show(context.getString(Resources.string.editors_style_modify, EditorTranslations.styleName(context, name)), content, onBack, modal = false) {}
        updaters.forEach { it(format) }
        colorPicker.load { colors.setColors(it) }
    }

    private fun change(change: StyleFormat.() -> StyleFormat) {
        val old = format
        val new = old.change()
        if (new == old) return
        format = new
        val style = name
        edit { setStyleFormat(style, old, new) }
        updaters.forEach { it(new) }
    }

    private fun askName(onBack: () -> Unit) {
        val input = EditText(context).apply {
            hint = context.getString(Resources.string.editors_style_new_name)
            isSingleLine = true
        }
        val dialog = AlertDialog.Builder(context)
            .setTitle(Resources.string.editors_style_new)
            .setView(FrameLayout(context).apply {
                setPaddingRelative(dp(24), dp(8), dp(24), 0)
                addView(input)
            })
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val style = input.text.toString().trim()
                if (style.isNotEmpty()) {
                    edit { styleFromSelection(style) }
                    show(style, onBack)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.show()
        input.requestFocus()
    }

    private fun points(mm: Double) = context.getString(Resources.string.editors_format_points_value, Steps.text(Steps.points(mm)))

    private companion object {
        val LINES = listOf(1.0, 1.15, 1.5, 2.0)
        val ALIGNMENTS = listOf(
            Triple(Alignment.LEFT, Resources.drawable.ic_editor_align_left, Resources.string.editors_align_left),
            Triple(Alignment.CENTER, Resources.drawable.ic_editor_align_center, Resources.string.editors_align_center),
            Triple(Alignment.RIGHT, Resources.drawable.ic_editor_align_right, Resources.string.editors_align_right),
            Triple(Alignment.JUSTIFY, Resources.drawable.ic_editor_align_justify, Resources.string.editors_align_justify)
        )
    }
}
