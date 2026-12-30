package lib.editors.gbase.ui.activities

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import lib.editors.gbase.ribbon.Ribbon
import lib.editors.gbase.ribbon.RibbonFormat
import lib.editors.gbase.sidebar.SideKind
import lib.editors.gbase.tools.Steps
import lib.editors.resources.R as Resources

/** Above the tools of "Home": the font, the size and the style at the cursor, to change them. */
internal class HomeTools(context: Context, private val host: EditorTools.Host) : PanelBuilder<RibbonFormat>(context) {

    private lateinit var fontChooser: FontChooser

    val view: View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPaddingRelative(dp(12), dp(4), dp(12), 0)
        selector(Resources.string.editors_format_font, { it.font.ifEmpty { "—" } }) { chooseFont() }.fill()
        row {
            button("−") { step(up = false) }.contentDescription = context.getString(Resources.string.editors_format_size_down)
            val size = TextView(context).apply {
                gravity = Gravity.CENTER
                textSize = 17f
                minHeight = dp(48)
                setBackgroundResource(lib.editors.gbase.R.drawable.editor_tool_background)
                setOnClickListener { chooseSize() }
            }
            addView(size, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            updaters += {
                size.text = if (it.size > 0) Steps.text(it.size) else "—"
                size.contentDescription = context.getString(Resources.string.editors_format_size) + " " + size.text
            }
            button("+") { step(up = true) }.contentDescription = context.getString(Resources.string.editors_format_size_up)
        }
        if (host.kind == SideKind.DOCUMENT) {
            selector(Resources.string.editors_format_style, { EditorTranslations.styleName(context, it.style).ifEmpty { "—" } }) { editing { host.chooseStyle(host.format.style) } }.fill()
        }
    }

    private fun View.fill() {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    }

    fun update() = updaters.forEach { it(host.format) }

    private fun editing(action: () -> Unit) {
        host.startEditing()
        action()
    }

    private fun step(up: Boolean) = editing {
        val next = Ribbon.nextSize(host.format.size, up)
        if (next > 0) host.edit { setFontSize(next) }
    }

    private fun chooseSize() = editing {
        host.panels.choose(context.getString(Resources.string.editors_format_size), Ribbon.SIZES.map { it.toString() }, Ribbon.SIZES.indexOf(host.format.size.toInt())) { index ->
            host.edit { setFontSize(Ribbon.SIZES[index].toDouble()) }
        }
    }

    private fun chooseFont() = editing {
        host.read({ fonts() to documentFonts() }) { lists ->
            if (lists == null) return@read
            if (!::fontChooser.isInitialized) fontChooser = FontChooser(context, host.panels)
            fontChooser.choose(lists.first, lists.second, host.format.font, host.panels::dismiss) { name -> host.edit { setFontName(name) } }
        }
    }
}
