package lib.editors.gbase.ui.activities

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import lib.editors.gbase.pdf.DynamicStampFormatter
import lib.editors.gbase.pdf.PageNumberFormat
import lib.editors.gbase.pdf.PdfContinuousTool
import lib.editors.gbase.pdf.PdfLinkTarget
import lib.editors.gbase.pdf.PdfMarkupController
import lib.editors.gbase.pdf.StampPosition
import lib.editors.resources.R as Resources
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * Floating status bar above the PDF bottom capsule when an Adobe continuous annotation mode
 * (Highlighter, Underline, Strikeout, Sticky Note) or Form Design mode is active.
 */
internal class PdfActiveModeBar(
    private val context: Context,
    private val controller: PdfMarkupController,
    private val onColorSelected: (String) -> Unit,
    private val onDismissMode: () -> Unit,
    private val onExitFormDesign: () -> Unit
) {
    private val density = context.resources.displayMetrics.density
    private val label = TextView(context).apply {
        textSize = 13f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(ContextCompat.getColor(context, Resources.color.editors_icon))
    }
    private val colorsRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private val actionButton = TextView(context).apply {
        textSize = 13f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(ContextCompat.getColor(context, Resources.color.editors_accent))
        setPadding(dp(10), dp(6), dp(10), dp(6))
    }

    val view: FrameLayout = FrameLayout(context).apply {
        isVisible = false
        setPadding(dp(12), dp(2), dp(12), dp(2))
        val pill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(6), dp(8), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(ContextCompat.getColor(context, Resources.color.editors_bar))
                setStroke(maxOf(1, dp(1)), ContextCompat.getColor(context, Resources.color.editors_accent))
            }
            elevation = 5 * density
            addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(colorsRow)
            addView(actionButton)
        }
        addView(pill, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL))
    }

    fun update(isPdfEditor: Boolean, isEditing: Boolean, formDesign: Boolean) {
        if (!isPdfEditor || !isEditing) {
            view.isVisible = false
            return
        }
        val tool = controller.activeTool
        if (tool == null && !formDesign) {
            view.isVisible = false
            return
        }
        view.isVisible = true
        if (tool != null) {
            label.setText(
                when (tool) {
                    PdfContinuousTool.HIGHLIGHT -> Resources.string.editors_pdf_mode_highlight
                    PdfContinuousTool.UNDERLINE -> Resources.string.editors_pdf_mode_underline
                    PdfContinuousTool.STRIKEOUT -> Resources.string.editors_pdf_mode_strikeout
                    PdfContinuousTool.STICKY_NOTE -> Resources.string.editors_pdf_mode_note
                }
            )
            colorsRow.removeAllViews()
            if (tool.markupKind != null) {
                colorsRow.isVisible = true
                val activeHex = controller.activeColor
                for (hex in MARKER_PALETTE) {
                    val chosen = hex.equals(activeHex, ignoreCase = true)
                    val dot = View(context).apply {
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(Color.parseColor("#$hex"))
                            setStroke(dp(if (chosen) 2 else 1), if (chosen) ContextCompat.getColor(context, Resources.color.editors_icon) else 0x55000000)
                        }
                        setOnClickListener { onColorSelected(hex) }
                    }
                    val size = dp(if (chosen) 22 else 18)
                    colorsRow.addView(dot, LinearLayout.LayoutParams(size, size).apply { marginStart = dp(6) })
                }
            } else {
                colorsRow.isVisible = false
            }
            actionButton.setText(Resources.string.editors_pdf_mode_done)
            actionButton.setOnClickListener { onDismissMode() }
        } else {
            colorsRow.isVisible = false
            label.setText(Resources.string.editors_pdf_mode_form_design)
            actionButton.setText(Resources.string.editors_pdf_mode_test_form)
            actionButton.setOnClickListener { onExitFormDesign() }
        }
    }

    private fun dp(value: Int) = (value * density).toInt()

    companion object {
        val MARKER_PALETTE = listOf("FFEB3B", "81C784", "4FC3F7", "F48FB1", "FFB74D")
    }
}

/** Dialogs for Adobe Acrobat Pro PDF tools: Watermarks, Bates & Page Numbering, Dynamic Stamps, Links, and Form Fields. */
internal object PdfProDialogs {

    fun showStickyNote(context: Context, onAdd: (String) -> Unit) {
        val pad = dp(context, 20)
        val input = EditText(context).apply {
            setHint(Resources.string.editors_pdf_note_hint)
            minLines = 2
        }
        EditorDialog(context)
            .setTitle(Resources.string.editors_pdf_sticky_note)
            .setView(FrameLayout(context).apply {
                setPaddingRelative(pad, dp(context, 8), pad, 0)
                addView(input)
            })
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val text = input.text.toString().trim()
                if (text.isNotEmpty()) onAdd(text)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    fun showDynamicStamp(
        context: Context,
        stamps: Stamps,
        presets: List<Pair<Int, Int>>,
        onCreate: (title: String, subtitle: String, color: Int) -> Unit
    ) {
        val pad = dp(context, 20)
        val names = presets.map { context.getString(it.first) }
        val spinner = Spinner(context).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, names)
        }
        val customInput = EditText(context).apply {
            setHint(Resources.string.editors_tool_stamp_own_hint)
        }
        val authorInput = EditText(context).apply {
            setHint(Resources.string.editors_pdf_stamp_author_hint)
            setText(stamps.lastName)
        }
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(pad, dp(context, 8), pad, 0)
            addView(spinner)
            addView(customInput)
            addView(authorInput)
        }
        EditorDialog(context)
            .setTitle(Resources.string.editors_pdf_stamp_dynamic)
            .setView(layout)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val selectedIdx = spinner.selectedItemPosition.coerceIn(0, presets.lastIndex)
                val custom = customInput.text.toString().trim()
                val rawTitle = custom.ifEmpty { names[selectedIdx] }
                val author = authorInput.text.toString().trim()
                if (author.isNotEmpty()) stamps.lastName = author
                val date = DateFormat.getDateInstance(DateFormat.SHORT).format(Date())
                val isSpanish = Locale.getDefault().language == "es"
                val (head, sub) = DynamicStampFormatter.lines(rawTitle, author, date, isSpanish)
                onCreate(head, sub, presets[selectedIdx].second)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    fun showWatermark(
        context: Context,
        onApply: (text: String, color: Int, diagonal: Boolean, allPages: Boolean) -> Unit
    ) {
        val pad = dp(context, 20)
        val defaultText = context.getString(Resources.string.editors_tool_stamp_confidential).uppercase()
        val textInput = EditText(context).apply {
            setHint(Resources.string.editors_pdf_watermark_text_hint)
            setText(defaultText)
            selectAll()
        }
        val colors = listOf(
            context.getString(Resources.string.editors_pdf_watermark_color_gray) to 0xFF546E7A.toInt(),
            context.getString(Resources.string.editors_pdf_watermark_color_red) to 0xFFC62828.toInt(),
            context.getString(Resources.string.editors_pdf_watermark_color_blue) to 0xFF1565C0.toInt()
        )
        val colorSpinner = Spinner(context).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, colors.map { it.first })
        }
        val diagonalCheck = CheckBox(context).apply {
            setText(Resources.string.editors_pdf_watermark_diagonal)
            isChecked = true
        }
        val allPagesCheck = CheckBox(context).apply {
            setText(Resources.string.editors_pdf_watermark_all_pages)
            isChecked = true
        }
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(pad, dp(context, 8), pad, 0)
            addView(textInput)
            addView(colorSpinner, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(context, 8)
            })
            addView(diagonalCheck)
            addView(allPagesCheck)
        }
        EditorDialog(context)
            .setTitle(Resources.string.editors_pdf_watermark)
            .setView(layout)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val text = textInput.text.toString().trim()
                if (text.isNotEmpty()) {
                    val color = colors[colorSpinner.selectedItemPosition.coerceIn(0, colors.lastIndex)].second
                    onApply(text, color, diagonalCheck.isChecked, allPagesCheck.isChecked)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    fun showPageNumbers(
        context: Context,
        onApply: (format: PageNumberFormat, position: StampPosition, prefix: String, startAt: Int) -> Unit
    ) {
        val pad = dp(context, 20)
        val formats = listOf(
            context.getString(Resources.string.editors_pdf_number_of_total) to PageNumberFormat.PAGE_OF_TOTAL,
            context.getString(Resources.string.editors_pdf_number_simple) to PageNumberFormat.SIMPLE,
            context.getString(Resources.string.editors_pdf_number_bates) to PageNumberFormat.BATES
        )
        val positions = listOf(
            context.getString(Resources.string.editors_pdf_pos_bottom_right) to StampPosition.BOTTOM_RIGHT,
            context.getString(Resources.string.editors_pdf_pos_bottom_center) to StampPosition.BOTTOM_CENTER,
            context.getString(Resources.string.editors_pdf_pos_bottom_left) to StampPosition.BOTTOM_LEFT,
            context.getString(Resources.string.editors_pdf_pos_top_right) to StampPosition.TOP_RIGHT,
            context.getString(Resources.string.editors_pdf_pos_top_center) to StampPosition.TOP_CENTER
        )
        val formatSpinner = Spinner(context).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, formats.map { it.first })
        }
        val positionSpinner = Spinner(context).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, positions.map { it.first })
        }
        val prefixInput = EditText(context).apply {
            setHint(Resources.string.editors_pdf_bates_prefix_hint)
            setText("DOC-")
        }
        val startInput = EditText(context).apply {
            setHint(Resources.string.editors_pdf_number_start_hint)
            inputType = InputType.TYPE_CLASS_NUMBER
            setText("1")
        }
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(pad, dp(context, 8), pad, 0)
            addView(formatSpinner)
            addView(positionSpinner, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(context, 6)
            })
            addView(prefixInput)
            addView(startInput)
        }
        EditorDialog(context)
            .setTitle(Resources.string.editors_pdf_page_numbers)
            .setView(ScrollView(context).apply { addView(layout) })
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val fmt = formats[formatSpinner.selectedItemPosition.coerceIn(0, formats.lastIndex)].second
                val pos = positions[positionSpinner.selectedItemPosition.coerceIn(0, positions.lastIndex)].second
                val prefix = prefixInput.text.toString().ifBlank { "DOC-" }
                val start = startInput.text.toString().trim().toIntOrNull()?.coerceAtLeast(1) ?: 1
                onApply(fmt, pos, prefix, start)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    fun showPdfLink(context: Context, pageCount: Int, onApply: (target: String) -> Unit) {
        val pad = dp(context, 20)
        val webRadio = RadioButton(context).apply {
            id = View.generateViewId()
            setText(Resources.string.editors_pdf_link_type_web)
            isChecked = true
        }
        val pageRadio = RadioButton(context).apply {
            id = View.generateViewId()
            text = context.getString(Resources.string.editors_pdf_link_type_page, pageCount.coerceAtLeast(1))
        }
        val input = EditText(context).apply {
            setHint(Resources.string.editors_pdf_link_web_hint)
            inputType = InputType.TYPE_TEXT_VARIATION_URI
        }
        val group = RadioGroup(context).apply {
            addView(webRadio)
            addView(pageRadio)
            setOnCheckedChangeListener { _, checkedId ->
                val isPage = checkedId == pageRadio.id
                input.setText("")
                input.setHint(if (isPage) Resources.string.editors_pdf_link_page_hint else Resources.string.editors_pdf_link_web_hint)
                input.inputType = if (isPage) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_TEXT_VARIATION_URI
            }
        }
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(pad, dp(context, 8), pad, 0)
            addView(group)
            addView(input)
        }
        EditorDialog(context)
            .setTitle(Resources.string.editors_pdf_link)
            .setView(layout)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val isPage = group.checkedRadioButtonId == pageRadio.id
                val target = PdfLinkTarget.normalize(input.text.toString(), pageCount, isPage)
                if (target.isNotEmpty()) onApply(target)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    fun showFormChoices(context: Context, titleRes: Int, onApply: (List<String>) -> Unit) {
        val pad = dp(context, 20)
        val input = EditText(context).apply {
            setHint(Resources.string.editors_tool_drop_down_choices)
            minLines = 3
        }
        EditorDialog(context)
            .setTitle(titleRes)
            .setView(FrameLayout(context).apply {
                setPaddingRelative(pad, dp(context, 8), pad, 0)
                addView(input)
            })
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val choices = input.text.toString().lines().map { it.trim() }.filter { it.isNotEmpty() }
                onApply(choices.ifEmpty { listOf("1", "2") })
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun dp(context: Context, value: Int) = (value * context.resources.displayMetrics.density).toInt()
}
