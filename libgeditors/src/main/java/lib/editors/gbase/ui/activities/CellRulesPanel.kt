package lib.editors.gbase.ui.activities

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.TooltipCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.editors.base.engine.CellRule
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorEngine
import lib.editors.base.engine.EditorState
import lib.editors.base.engine.RulePresets
import lib.editors.gbase.R
import lib.editors.gbase.sheet.RuleChoice
import lib.editors.gbase.sheet.RuleLook
import lib.editors.resources.R as Resources

/** Formats by value: cells highlighted by a condition, bars, color scales and icons for the selected cells, and those there are. */
internal class CellRulesPanel(
    context: Context,
    private val scope: CoroutineScope,
    private val document: () -> EditorDocument?,
    private val panels: PanelHost,
    private val edit: (EditorDocument.() -> EditorState) -> Unit
) : PanelBuilder<List<CellRule>>(context) {

    private var presets = RulePresets(emptyList(), emptyList(), emptyList())
    private var wholeSheet = false
    private var isOpen = false

    // The rule being made
    private var first = ""
    private var second = ""
    private var look = RuleLook.ALL.first()

    fun show() {
        scope.launch {
            presets = read { rulePresets() } ?: return@launch
            open()
        }
    }

    private suspend fun <T> read(what: EditorDocument.() -> T): T? = withContext(EditorEngine.dispatcher) { runCatching { document()?.what() }.getOrNull() }

    private fun open() {
        updaters.clear()
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(16), 0, dp(16), dp(24))
            action(Resources.string.editors_rules_highlight, icon = Resources.drawable.ic_editor_fill) { chooseCondition() }
            caption(Resources.string.editors_rules_bars)
            for (gradient in listOf(false, true)) scrollRow {
                presets.bars.forEachIndexed { index, bar ->
                    if (bar.gradient == gradient) sample(barPicture(bar), barName(bar)) { add("bars", index) }
                }
            }
            caption(Resources.string.editors_rules_scales)
            scrollRow {
                presets.scales.forEachIndexed { index, scale -> sample(scalePicture(scale), scaleName(scale)) { add("scales", index) } }
            }
            action(Resources.string.editors_rules_icons, icon = Resources.drawable.ic_editor_icon) { chooseIcons() }
            rules()
        }
        panels.show(context.getString(Resources.string.editors_rules), content, modal = false) { isOpen = false }
        isOpen = true
        refresh()
    }

    /** Other cells are selected: theirs. */
    fun onSelection() {
        if (isOpen && !wholeSheet) refresh()
    }

    private fun add(kind: String, index: Int) {
        edit { addRulePreset(kind, index) }
        refresh()
    }

    // The rules there are, after the commands sent before
    private fun refresh() {
        scope.launch {
            val whole = wholeSheet
            val rules = read { rules(whole) } ?: return@launch
            updaters.forEach { it(rules) }
        }
    }

    private fun LinearLayout.rules() {
        scrollRow {
            choice(context.getString(Resources.string.editors_rules_here), { !wholeSheet }) { wholeSheet = false; refresh() }
            choice(context.getString(Resources.string.editors_rules_sheet), { wholeSheet }) { wholeSheet = true; refresh() }
        }
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }.also { addView(it) }
        updaters += { rules ->
            list.removeAllViews()
            if (rules.isEmpty()) list.addView(TextView(context).apply {
                setText(Resources.string.editors_rules_empty)
                minHeight = dp(48)
                gravity = Gravity.CENTER_VERTICAL
            })
            for (rule in rules) list.rule(rule)
            if (rules.isNotEmpty()) list.button(context.getString(Resources.string.editors_rules_clear)) {
                val whole = wholeSheet
                edit { clearRules(whole) }
                refresh()
            }.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        }
    }

    private fun LinearLayout.rule(rule: CellRule) = row {
        val name = ruleName(rule)
        val picture = when {
            rule.scale.isNotEmpty() -> scalePicture(rule.scale)
            rule.bar.isNotEmpty() -> barPicture(RulePresets.Bar(rule.bar, gradient = false))
            else -> null
        }
        addView(if (picture != null) View(context).apply { background = picture } else sampleText(RuleLook(rule.fill, rule.color, rule.bold)),
            LinearLayout.LayoutParams(dp(64), dp(28)))
        addView(TextView(context).apply {
            text = if (rule.range.isEmpty()) name else "$name\n${rule.range}"
            textSize = 14f
            maxLines = 3
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) })
        icon(Resources.drawable.ic_editor_delete, Resources.string.editors_delete) {
            edit { removeRule(rule.id) }
            refresh()
        }.contentDescription = context.getString(Resources.string.editors_rules_delete, name)
    }

    private fun ruleName(rule: CellRule): String {
        val choice = RuleChoice.of(rule)
        val name = context.getString(
            when (rule.type) {
                CellRule.Type.SCALE -> Resources.string.editors_rules_scales
                CellRule.Type.BAR -> Resources.string.editors_rules_bars
                CellRule.Type.ICONS -> ICONS.getOrNull(rule.icons) ?: Resources.string.editors_rules_icons
                else -> choice?.let(::choiceName) ?: Resources.string.editors_rules_other
            }
        )
        val value = when {
            choice == null -> ""
            choice.values > 1 -> context.getString(Resources.string.editors_rules_two_values, rule.value1, rule.value2)
            choice == RuleChoice.TOP || choice == RuleChoice.BOTTOM -> rule.rank.toString() + if (rule.percent) " %" else ""
            choice.values > 0 -> rule.value1.ifEmpty { rule.text }
            else -> ""
        }
        return if (value.isEmpty()) name else "$name $value"
    }

    // ---------------------------------------------------------------------------------
    // New ones

    private fun chooseCondition() {
        val all = RuleChoice.entries
        panels.choose(context.getString(Resources.string.editors_rules_highlight), all.map { context.getString(choiceName(it)) }, -1) { index ->
            first = if (all[index] == RuleChoice.TOP || all[index] == RuleChoice.BOTTOM) TOP_COUNT else ""
            second = ""
            scope.launch { showCondition(all[index]) }
        }
    }

    private fun showCondition(choice: RuleChoice) {
        updaters.clear()
        var field: EditText? = null
        var other: EditText? = null
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(16), 0, dp(16), dp(24))
            if (choice.values > 0) {
                val name = when (choice) {
                    RuleChoice.FORMULA -> Resources.string.editors_rules_formula_hint
                    RuleChoice.TOP, RuleChoice.BOTTOM -> Resources.string.editors_filter_rule_count
                    else -> Resources.string.editors_filter_rule_value
                }
                field = field(name, { first }) { first = it }
            }
            if (choice.values > 1) other = field(Resources.string.editors_filter_rule_and, { second }) { second = it }
            caption(Resources.string.editors_rules_look)
            scrollRow {
                for (one in RuleLook.ALL) addView(LinearLayout(context).apply {
                    setPadding(dp(5), dp(5), dp(5), dp(5))
                    setBackgroundResource(R.drawable.editor_tool_background)
                    addView(sampleText(one), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)))
                    Accessibility.toggle(this)
                    contentDescription = listOf(one.fill, one.color).filter { it.isNotEmpty() }.joinToString { Accessibility.colorName(context, it) }
                        .ifEmpty { context.getString(Resources.string.editors_bold) }
                    updaters += { isSelected = look == one }
                    setOnClickListener {
                        look = one
                        updaters.forEach { it(emptyList()) }
                    }
                })
            }
            mainButton(Resources.string.editors_rules_add) {
                val rule = choice.rule(first, second, look)
                if (rule == null) {
                    (if (first.isBlank() || choice.values == 1) field else other)?.refuse(Resources.string.editors_limits_missing)
                    return@mainButton
                }
                edit { addRule(rule) }
                open()
            }
        }
        panels.show(context.getString(choiceName(choice)), content, onBack = ::open) {}
        updaters.forEach { it(emptyList()) }
    }

    private fun chooseIcons() {
        val names = presets.icons.mapIndexed { index, count ->
            context.getString(Resources.string.editors_icons_count, context.getString(ICONS.getOrNull(index) ?: Resources.string.editors_rules_icons), count)
        }
        panels.choose(context.getString(Resources.string.editors_rules_icons), names, -1, onBack = ::open) { index -> edit { addRulePreset("icons", index) } }
    }

    // ---------------------------------------------------------------------------------
    // Their pictures

    private fun LinearLayout.sample(picture: GradientDrawable, name: String, onClick: () -> Unit) {
        addView(LinearLayout(context).apply {
            setPadding(dp(4), dp(6), dp(4), dp(6))
            setBackgroundResource(R.drawable.editor_tool_background)
            contentDescription = name
            TooltipCompat.setTooltipText(this, name)
            addView(View(context).apply { background = picture }, LinearLayout.LayoutParams(dp(52), dp(36)))
            setOnClickListener { onClick() }
        })
    }

    private fun barPicture(bar: RulePresets.Bar) = GradientDrawable(
        GradientDrawable.Orientation.LEFT_RIGHT,
        if (bar.gradient) intArrayOf(opaque(bar.color), Color.WHITE) else intArrayOf(opaque(bar.color), opaque(bar.color))
    ).apply { cornerRadius = 4 * density }

    // From the highest value at the top
    private fun scalePicture(scale: List<String>) =
        GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, scale.map(::opaque).let { if (it.size > 1) it else it + it }.toIntArray())
            .apply { cornerRadius = 4 * density }

    private fun barName(bar: RulePresets.Bar) =
        context.getString(if (bar.gradient) Resources.string.editors_rules_gradient_bar else Resources.string.editors_rules_solid_bar) + ", " +
            Accessibility.colorName(context, bar.color)

    private fun scaleName(scale: List<String>) = context.getString(Resources.string.editors_rules_scale, scale.joinToString { Accessibility.colorName(context, it) })

    private fun sampleText(look: RuleLook) = TextView(context).apply {
        setText(Resources.string.editors_rules_sample)
        gravity = Gravity.CENTER
        textSize = 13f
        maxLines = 1
        setPaddingRelative(dp(6), 0, dp(6), 0)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        // As on the sheet's white cells
        background = GradientDrawable().apply {
            cornerRadius = 4 * density
            setColor(if (look.fill.isEmpty()) Color.WHITE else opaque(look.fill))
        }
        setTextColor(if (look.color.isEmpty()) Color.BLACK else opaque(look.color))
        if (look.bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun opaque(hex: String) = hex.toIntOrNull(16)?.let { it or (0xFF shl 24) } ?: Color.GRAY

    private companion object {
        const val TOP_COUNT = "10"

        // By sdkjs' numbers of the sets
        val ICONS = listOf(
            Resources.string.editors_icons_arrows, Resources.string.editors_icons_arrows_gray, Resources.string.editors_icons_flags,
            Resources.string.editors_icons_signs, Resources.string.editors_icons_symbols, Resources.string.editors_icons_symbols_plain,
            Resources.string.editors_icons_lights, Resources.string.editors_icons_lights_frame, Resources.string.editors_icons_arrows,
            Resources.string.editors_icons_arrows_gray, Resources.string.editors_icons_rating, Resources.string.editors_icons_red_black,
            Resources.string.editors_icons_lights, Resources.string.editors_icons_arrows, Resources.string.editors_icons_arrows_gray,
            Resources.string.editors_icons_quarters, Resources.string.editors_icons_rating, Resources.string.editors_icons_triangles,
            Resources.string.editors_icons_stars, Resources.string.editors_icons_boxes
        )

        fun choiceName(choice: RuleChoice): Int = when (choice) {
            RuleChoice.GREATER -> Resources.string.editors_filter_rule_greater
            RuleChoice.LESS -> Resources.string.editors_filter_rule_less
            RuleChoice.BETWEEN -> Resources.string.editors_filter_rule_between
            RuleChoice.EQUALS -> Resources.string.editors_filter_rule_equals
            RuleChoice.NOT_EQUALS -> Resources.string.editors_filter_rule_not_equals
            RuleChoice.CONTAINS -> Resources.string.editors_filter_rule_contains
            RuleChoice.NOT_CONTAINS -> Resources.string.editors_filter_rule_not_contains
            RuleChoice.BEGINS -> Resources.string.editors_filter_rule_begins
            RuleChoice.ENDS -> Resources.string.editors_filter_rule_ends
            RuleChoice.DUPLICATE -> Resources.string.editors_rules_duplicate
            RuleChoice.UNIQUE -> Resources.string.editors_rules_unique
            RuleChoice.TOP -> Resources.string.editors_filter_rule_top
            RuleChoice.BOTTOM -> Resources.string.editors_filter_rule_bottom
            RuleChoice.ABOVE_AVERAGE -> Resources.string.editors_filter_rule_above
            RuleChoice.BELOW_AVERAGE -> Resources.string.editors_filter_rule_below
            RuleChoice.TODAY -> Resources.string.editors_filter_rule_today
            RuleChoice.YESTERDAY -> Resources.string.editors_filter_rule_yesterday
            RuleChoice.TOMORROW -> Resources.string.editors_filter_rule_tomorrow
            RuleChoice.LAST_7_DAYS -> Resources.string.editors_rules_last_7_days
            RuleChoice.THIS_WEEK -> Resources.string.editors_filter_rule_this_week
            RuleChoice.THIS_MONTH -> Resources.string.editors_filter_rule_this_month
            RuleChoice.LAST_MONTH -> Resources.string.editors_filter_rule_last_month
            RuleChoice.BLANK -> Resources.string.editors_rules_blank
            RuleChoice.NOT_BLANK -> Resources.string.editors_rules_not_blank
            RuleChoice.ERROR -> Resources.string.editors_rules_error
            RuleChoice.FORMULA -> Resources.string.editors_rules_formula
        }
    }
}
