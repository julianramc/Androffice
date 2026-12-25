package lib.editors.gbase.ui.activities

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.widget.TooltipCompat
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorState
import lib.editors.gbase.R
import lib.editors.gbase.ink.InkInput
import lib.editors.gbase.ink.InkPen
import lib.editors.gbase.ink.InkStroke
import lib.editors.gbase.ink.InkTool
import lib.editors.gbase.ink.TapOrder
import java.text.NumberFormat
import lib.editors.resources.R as Resources

/**
 * Writing by hand on documents, sheets, slides and PDFs: a bar with the pen, the marker and the
 * eraser, their colors and widths, in the toolbar's place. With a pen that touches the screen the
 * fingers only scroll and zoom; without one, a finger draws.
 */
internal class InkUi(
    private val context: Context,
    private val ink: InkInput,
    private val colorPicker: ColorPicker,
    private val edit: (onDone: (EditorState?) -> Unit, command: EditorDocument.() -> EditorState) -> Unit,
    /** The bar opened (true) or closed. */
    private val onShown: (Boolean) -> Unit
) : InkInput.Listener {

    private val density = context.resources.displayMetrics.density
    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    // The pen's and the marker's color and width
    private class Kind(val name: String, val colors: List<String>, val widths: List<Double>, val opacity: Double, val firstWidth: Int)

    private val kinds = mapOf(
        InkTool.PEN to Kind("pen", listOf("000000", "1E63D6", "E53935", "2E9E44"), listOf(0.3, 0.5, 0.8, 1.4), 1.0, 1),
        InkTool.MARKER to Kind("marker", listOf("FFEB3B", "69F0AE", "FF80AB", "40C4FF"), listOf(3.0, 5.0, 8.0, 12.0), 0.4, 1)
    )

    private var tool = InkTool.PEN
    // The tool whose color and width show while erasing
    private var lastPen = InkTool.PEN

    private val taps = TapOrder()
    private val toolButtons = mutableMapOf<InkTool, View>()
    private val colorDots = mutableListOf<View>()
    private lateinit var widthButton: ImageView
    private lateinit var fingerButton: View

    /** Strokes were drawn since the bar opened. */
    var hasDrawn = false
        private set

    val isShown get() = bar.isVisible

    /** The bar, above the toolbar's place. */
    val bar: View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(ContextCompat.getColor(context, Resources.color.editors_bar))
        elevation = 4 * density
        isVisible = false
        Accessibility.pane(this, context.getString(Resources.string.editors_ink_bar))
        val tools = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(4), 0, dp(4), 0)
            toolButtons[InkTool.PEN] = button(Resources.drawable.ic_editor_pen, Resources.string.editors_ink_pen) { choose(InkTool.PEN) }
            toolButtons[InkTool.MARKER] = button(Resources.drawable.ic_editor_marker, Resources.string.editors_pdf_marker) { choose(InkTool.MARKER) }
            toolButtons[InkTool.ERASER] = button(Resources.drawable.ic_editor_eraser, Resources.string.editors_ink_eraser) { choose(InkTool.ERASER) }
            divider()
            repeat(COLORS) { index ->
                colorDots += View(context).apply {
                    onTap { setColor(colors()[index]) }
                    addView(this, LinearLayout.LayoutParams(dp(36), dp(48)))
                }
            }
            widthButton = button(Resources.drawable.ic_editor_pen, Resources.string.editors_ink_width) { nextWidth() }
            button(Resources.drawable.ic_editor_palette, Resources.string.editors_color_more) {
                colorPicker.choose(context.getString(Resources.string.editors_ink_color), color(lastPen), null, {}) { value ->
                    value?.let { colorPicker.colors.hexOf(it) }?.let(::setColor)
                }
            }
            fingerButton = button(Resources.drawable.ic_editor_touch, Resources.string.editors_ink_finger) { setFingerDraws(!ink.fingerDraws, chosen = true) }
        }
        addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(tools)
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        divider()
        button(Resources.drawable.ic_editor_check, Resources.string.editors_ink_done) { close() }
    }

    init {
        ink.listener = this
        (toolButtons.values + fingerButton).forEach { Accessibility.toggle(it) }
        // Fingers draw until a pen was used on this device
        ink.fingerDraws = preferences.getBoolean(FINGER_DRAWS, !preferences.getBoolean(PEN_SEEN, false))
        apply()
    }

    fun toggle() = if (isShown) close() else open()

    fun open() {
        if (isShown) return
        hasDrawn = false
        if (tool == InkTool.ERASER) tool = lastPen
        apply()
        bar.isVisible = true
        onShown(true)
        ink.excludeGestures()
    }

    fun close() {
        if (!isShown) return
        ink.active = false
        ink.excludeGestures()
        bar.isVisible = false
        onShown(false)
    }

    /** A pen is used for the first time: from now on fingers scroll, unless they were chosen to draw. */
    fun onPenSeen() {
        val known = preferences.getBoolean(PEN_SEEN, false)
        if (known) return
        preferences.edit().putBoolean(PEN_SEEN, true).apply()
        if (!preferences.contains(FINGER_DRAWS) && ink.fingerDraws) {
            setFingerDraws(false, chosen = false)
            if (isShown) toast(Resources.string.editors_ink_pen_seen)
        }
    }

    // ---------------------------------------------------------------------------------
    // The pen on the document

    override fun onStart() = open()

    /** The pen touches: a tool tapped just before counts for it. True if one was still to be chosen. */
    fun finishTap(): Boolean {
        if (!taps.finish()) return false
        // Its click was already waiting
        bar.post { taps.delivered() }
        return true
    }

    override fun onStroke(stroke: InkStroke, onDone: (Boolean) -> Unit) {
        hasDrawn = true
        edit({ state -> onDone(state != null && state.error == null) }) {
            addInk(stroke.page, stroke.curves, stroke.pen.color, stroke.pen.widthMm, stroke.pen.opacity)
        }
    }

    override fun onErase(page: Int, way: DoubleArray, radius: Double, onDone: () -> Unit) = edit({ onDone() }) { eraseInk(page, way, radius) }

    // ---------------------------------------------------------------------------------
    // Tools

    private fun choose(chosen: InkTool) {
        tool = chosen
        if (chosen != InkTool.ERASER) lastPen = chosen
        apply()
    }

    private fun kind() = kinds.getValue(lastPen)

    private fun color(of: InkTool): String {
        val kind = kinds.getValue(of)
        return preferences.getString("${kind.name}_color", null) ?: kind.colors.first()
    }

    // The tool's colors; one chosen from all of them in the last one's place
    private fun colors(): List<String> {
        val kind = kind()
        val custom = preferences.getString("${kind.name}_custom", null) ?: return kind.colors
        return kind.colors.dropLast(1) + custom
    }

    private fun setColor(hex: String) {
        val kind = kind()
        val editor = preferences.edit().putString("${kind.name}_color", hex)
        if (hex !in colors()) editor.putString("${kind.name}_custom", hex)
        editor.apply()
        choose(lastPen)
    }

    private fun widthIndex() = kind().let { preferences.getInt("${it.name}_width", it.firstWidth).coerceIn(it.widths.indices) }

    private fun nextWidth() {
        preferences.edit().putInt("${kind().name}_width", (widthIndex() + 1) % kind().widths.size).apply()
        choose(lastPen)
    }

    private fun setFingerDraws(on: Boolean, chosen: Boolean) {
        ink.fingerDraws = on
        if (chosen) {
            preferences.edit().putBoolean(FINGER_DRAWS, on).apply()
            toast(if (on) Resources.string.editors_pdf_pen_on else Resources.string.editors_ink_finger_scrolls)
        }
        apply()
    }

    // What is chosen, on the buttons and the pen
    private fun apply() {
        val kind = kind()
        val color = color(lastPen)
        val width = kind.widths[widthIndex()]
        ink.tool = tool
        ink.pen = InkPen(color, width, kind.opacity)
        toolButtons.forEach { (each, view) -> view.isSelected = each == tool }
        fingerButton.isSelected = ink.fingerDraws
        colors().forEachIndexed { index, hex ->
            colorDots[index].background = dot(hex, selected = hex == color)
            colorDots[index].contentDescription = Accessibility.colorName(context, hex)
            colorDots[index].isSelected = hex == color
        }
        // A dot as large as the line is wide, between 5 and 22 dp
        val size = dp(5) + (dp(17) * widthIndex() / (kind.widths.size - 1))
        widthButton.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, Resources.color.editors_icon))
        widthButton.setImageDrawable(GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
            setSize(size, size)
        })
        widthButton.scaleType = ImageView.ScaleType.CENTER
        widthButton.contentDescription = context.getString(Resources.string.editors_ink_width, NumberFormat.getNumberInstance().format(width))
        TooltipCompat.setTooltipText(widthButton, widthButton.contentDescription)
    }

    // 24 dp to see, a ring around the chosen one
    private fun dot(hex: String, selected: Boolean) = LayerDrawable(arrayOf(
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setStroke(dp(2), if (selected) ContextCompat.getColor(context, Resources.color.editors_accent) else Color.TRANSPARENT)
        },
        InsetDrawable(GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#$hex"))
            setStroke(dp(1), 0x40808080)
        }, dp(4))
    )).apply {
        for (layer in 0..1) {
            setLayerSize(layer, dp(30), dp(30))
            setLayerGravity(layer, Gravity.CENTER)
        }
    }

    private fun ViewGroup.button(icon: Int, label: Int, onClick: () -> Unit): ImageView = ImageView(context).apply {
        setImageResource(icon)
        contentDescription = context.getString(label)
        TooltipCompat.setTooltipText(this, contentDescription)
        scaleType = ImageView.ScaleType.FIT_CENTER
        val padding = dp(12)
        setPadding(padding, padding, padding, padding)
        imageTintList = ContextCompat.getColorStateList(context, Resources.color.editors_tool_icon)
        setBackgroundResource(R.drawable.editor_tool_background)
        onTap(onClick)
        this@button.addView(this, LinearLayout.LayoutParams(dp(48), dp(48)))
    }

    @SuppressLint("ClickableViewAccessibility") // The click stays the view's
    private fun View.onTap(action: () -> Unit) {
        setOnTouchListener { _, event ->
            val isTap = event.actionMasked == MotionEvent.ACTION_UP && event.x >= 0 && event.y >= 0 && event.x < width && event.y < height &&
                event.eventTime - event.downTime < ViewConfiguration.getLongPressTimeout()
            if (isTap) taps.lifted(action)
            false
        }
        setOnClickListener { taps.clicked(action) }
    }

    private fun ViewGroup.divider() = addView(View(context).apply {
        setBackgroundColor(0x33808080)
    }, LinearLayout.LayoutParams(dp(1), dp(28)).apply { setMargins(dp(4), 0, dp(4), 0) })

    private fun toast(text: Int) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        const val PREFERENCES = "editor_ink"
        const val PEN_SEEN = "pen_seen"
        const val FINGER_DRAWS = "finger_draws"
        const val COLORS = 4
    }
}
