package lib.editors.gbase.ui.activities

import android.content.Context
import android.widget.LinearLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorEngine
import lib.editors.base.engine.EditorState
import lib.editors.base.engine.PageBorder
import lib.editors.base.engine.PageLook
import lib.editors.base.engine.Watermark
import lib.editors.resources.R as Resources

/** Text documents: the pages' color and borders, applied as they are chosen, and their watermark. */
internal class PageLookPanel(
    context: Context,
    private val scope: CoroutineScope,
    private val document: () -> EditorDocument?,
    private val panels: PanelHost,
    private val colorPicker: ColorPicker,
    private val edit: (EditorDocument.() -> EditorState) -> Unit,
    /** A picture chosen on the device, in the document's images directory. */
    private val pickPicture: (onPicked: (name: String, width: Int, height: Int) -> Unit) -> Unit
) : PanelBuilder<PageLook>(context) {

    private var look = PageLook()
    private var mark = Watermark()

    fun show() {
        val document = document() ?: return
        scope.launch {
            look = withContext(EditorEngine.dispatcher) { runCatching { document.pageLook() }.getOrNull() } ?: return@launch
            mark = look.watermark?.takeIf { it.image == null } ?: Watermark()
            open()
        }
    }

    private fun open() {
        updaters.clear()
        lateinit var pageColors: ColorPicker.Row
        lateinit var borderColors: ColorPicker.Row
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(16), 0, dp(16), dp(24))
            caption(Resources.string.editors_page_color)
            pageColors = colorPicker.Row(Resources.string.editors_page_color, Resources.string.editors_color_none, ::open) { color ->
                change(look.copy(color = colorPicker.colors.hexOf(color).orEmpty())) { setPageColor(color) }
            }
            addView(pageColors.view)
            updaters += { pageColors.mark(it.color) }

            caption(Resources.string.editors_page_border)
            scrollRow {
                for ((name, border) in BORDERS) choice(context.getString(name), { it.border?.points == border?.points && it.border?.isDouble == border?.isDouble }) {
                    setBorder(border?.copy(color = look.border?.color ?: border.color))
                }
            }
            val lineColor = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                caption(Resources.string.editors_page_border_color)
                borderColors = colorPicker.Row(Resources.string.editors_page_border_color, null, ::open) { color ->
                    look.border?.let { setBorder(it.copy(color = colorPicker.colors.hexOf(color) ?: it.color)) }
                }
                addView(borderColors.view)
            }.also { addView(it) }
            updaters += {
                lineColor.visibility = if (it.border == null) LinearLayout.GONE else LinearLayout.VISIBLE
                borderColors.mark(it.border?.color)
            }

            expandable(Resources.string.editors_watermark, true, {}) { watermark() }
        }
        panels.show(context.getString(Resources.string.editors_page_look), content, modal = false) {}
        updaters.forEach { it(look) }
        colorPicker.load {
            pageColors.setColors(it)
            borderColors.setColors(it)
        }
    }

    private fun LinearLayout.watermark() {
        scrollRow {
            for (word in WORDS) button(context.getString(word)) {
                mark = mark.copy(text = context.getString(word))
                put()
            }
        }
        val field = field(Resources.string.editors_watermark_text, { mark.text }) { mark = mark.copy(text = it) }
        switchRow(Resources.string.editors_watermark_diagonal, { mark.isDiagonal }) {
            mark = mark.copy(isDiagonal = it)
            if (look.watermark != null) put()
        }
        switchRow(Resources.string.editors_watermark_strong, { mark.opacity > LIGHT }) {
            mark = mark.copy(opacity = if (it) STRONG else LIGHT)
            if (look.watermark != null) put()
        }
        mainButton(Resources.string.editors_watermark_put) {
            if (mark.text.isBlank()) field.refuse(Resources.string.editors_limits_missing) else put()
        }
        button(context.getString(Resources.string.editors_watermark_picture)) {
            pickPicture { name, width, height ->
                val picture = Watermark(image = name, width = width, height = height, opacity = mark.opacity)
                change(look.copy(watermark = picture)) { setWatermark(picture) }
            }
        }
        val remove = button(context.getString(Resources.string.editors_watermark_remove)) { change(look.copy(watermark = null)) { setWatermark(null) } }
        updaters += { remove.visibility = if (it.watermark == null) LinearLayout.GONE else LinearLayout.VISIBLE }
    }

    private fun put() {
        if (mark.text.isBlank()) return
        val new = mark.copy(text = mark.text.trim(), color = mark.color.ifEmpty { "808080" })
        change(look.copy(watermark = new)) { setWatermark(new) }
    }

    private fun setBorder(border: PageBorder?) = change(look.copy(border = border)) { setPageBorder(border) }

    private fun change(changed: PageLook, command: EditorDocument.() -> EditorState) {
        look = changed
        updaters.forEach { it(look) }
        edit(command)
    }

    private companion object {
        const val LIGHT = 0.5
        const val STRONG = 1.0
        val BORDERS = listOf(
            Resources.string.editors_page_border_none to null, Resources.string.editors_page_border_thin to PageBorder("000000", 0.5),
            Resources.string.editors_page_border_thick to PageBorder("000000", 2.25), Resources.string.editors_page_border_double to PageBorder("000000", 0.75, isDouble = true)
        )
        val WORDS = listOf(
            Resources.string.editors_watermark_draft, Resources.string.editors_watermark_confidential,
            Resources.string.editors_watermark_copy, Resources.string.editors_watermark_urgent
        )
    }
}
