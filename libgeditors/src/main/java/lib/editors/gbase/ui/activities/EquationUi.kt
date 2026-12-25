package lib.editors.gbase.ui.activities

import android.content.Context
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorState
import lib.editors.gbase.R
import lib.editors.gbase.tools.EquationTemplate
import lib.editors.gbase.tools.EquationText
import lib.editors.gbase.tools.Equations
import lib.editors.resources.R as Resources

/**
 * Writing an equation: a line of text with keys for its parts (fractions, roots, sums, Greek
 * letters) and formulas ready to change. See [Equations] for how it is written.
 */
internal class EquationUi(
    private val context: Context,
    private val panels: PanelHost,
    private val edit: (EditorDocument.() -> EditorState) -> Unit
) {

    private val density = context.resources.displayMetrics.density

    /** Changes the equation [current] at the cursor, or writes a new one (null). */
    fun show(current: String?) {
        lateinit var panel: PanelHost.Panel
        val field = EditText(context).apply {
            // No suggestions: they change the formula
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setHint(Resources.string.editors_equation_hint)
            textSize = 18f
            minLines = 2
            setText(current.orEmpty())
            setSelection(length())
        }
        fun apply(equation: EquationText) {
            field.setText(equation.text)
            field.setSelection(equation.start, equation.end)
            field.requestFocus()
        }
        fun written() = EquationText(field.text.toString(), field.selectionStart.coerceAtLeast(0), field.selectionEnd.coerceAtLeast(0))

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(16), 0, dp(16), dp(24))
            addView(field, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(TextView(context).apply {
                setText(Resources.string.editors_equation_help)
                textSize = 13f
            })
            // The parts, then the signs
            keys {
                for ((label, texts) in Equations.KEYS) key(label) { apply(Equations.insert(written(), Equations.keyText(texts, field.text.toString()))) }
                key("⇥", context.getString(Resources.string.editors_equation_next)) { apply(Equations.nextSlot(written())) }
            }
            keys { for (sign in Equations.SIGNS) key(sign) { apply(Equations.insert(written(), sign)) } }
            addView(Button(context, null, 0, R.style.EditorMainButton).apply {
                setText(if (current == null) Resources.string.editors_insert else Resources.string.editors_filter_apply)
                setOnClickListener {
                    val text = Equations.clean(field.text.toString())
                    if (text.isEmpty()) return@setOnClickListener
                    context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(field.windowToken, 0)
                    panel.dismiss()
                    edit { setEquation(text, Equations.isLinear(text)) }
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })

            for ((label, templates) in TEMPLATES) {
                addView(TextView(context).apply {
                    setText(label)
                    setTextColor(ContextCompat.getColor(context, Resources.color.editors_accent))
                    setTypeface(typeface, Typeface.BOLD)
                    setPaddingRelative(0, dp(16), 0, dp(4))
                })
                for (template in templates) addView(templateRow(template) { apply(Equations.insert(written().copy(start = 0, end = field.length()), template.text)) })
            }
        }
        panel = panels.show(context.getString(if (current == null) Resources.string.editors_equation else Resources.string.editors_equation_edit), content) {}
        field.requestFocus()
        field.post { context.getSystemService(InputMethodManager::class.java)?.showSoftInput(field, 0) }
    }

    private fun templateRow(template: EquationTemplate, onClick: () -> Unit) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(52)
        setPaddingRelative(dp(8), dp(6), dp(8), dp(6))
        setBackgroundResource(R.drawable.editor_tool_background)
        addView(TextView(context).apply {
            setText(template.name)
            textSize = 15f
        })
        addView(TextView(context).apply {
            text = template.text
            textSize = 13f
            setTextColor(ContextCompat.getColor(context, Resources.color.editors_icon))
        })
        setOnClickListener { onClick() }
    }

    private fun LinearLayout.keys(build: LinearLayout.() -> Unit) = addView(HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            build()
        })
    })

    private fun LinearLayout.key(label: String, description: String = label, onClick: () -> Unit) = addView(TextView(context).apply {
        text = label
        contentDescription = description
        gravity = Gravity.CENTER
        textSize = 18f
        minWidth = dp(48)
        minHeight = dp(48)
        setBackgroundResource(R.drawable.editor_tool_background)
        setOnClickListener { onClick() }
    })

    private fun dp(value: Int) = (value * density).toInt()

    companion object {
        val TEMPLATES = listOf(
            Resources.string.editors_equation_electrical to listOf(
                EquationTemplate(Resources.string.editors_equation_three_phase_power, "P=√3⋅V_L⋅I_L⋅cos φ"),
                EquationTemplate(Resources.string.editors_equation_three_phase_current, "I=P/(√3⋅V⋅cos φ)"),
                EquationTemplate(Resources.string.editors_equation_apparent_power, "S=√(P^2+Q^2)"),
                EquationTemplate(Resources.string.editors_equation_voltage_drop, "ΔV%=(√3⋅I⋅L⋅(R cos φ+X sin φ))/V⋅100"),
                EquationTemplate(Resources.string.editors_equation_short_circuit, "I_cc=S_n/(√3⋅V_n⋅Z_cc)"),
                EquationTemplate(Resources.string.editors_equation_impedance, "Z=√(R^2+(X_L-X_C)^2)"),
                EquationTemplate(Resources.string.editors_equation_resistance, "R=ρ⋅L/A"),
                EquationTemplate(Resources.string.editors_equation_power_factor, "Q_c=P⋅(tan φ_1-tan φ_2)"),
                EquationTemplate(Resources.string.editors_equation_rms, "V_rms=√(1/T ∫_0^T v^2 dt)")
            ),
            Resources.string.editors_equation_math to listOf(
                EquationTemplate(Resources.string.editors_equation_quadratic, "x=(-b±√(b^2-4ac))/2a"),
                EquationTemplate(Resources.string.editors_equation_derivative, "dy/dx=lim┬(h→0) (f(x+h)-f(x))/h"),
                EquationTemplate(Resources.string.editors_equation_integral, "∫_a^b f(x)dx=F(b)-F(a)"),
                EquationTemplate(Resources.string.editors_equation_series, "∑_(k=1)^n k=(n(n+1))/2"),
                EquationTemplate(Resources.string.editors_equation_matrix, "[■(a&b@c&d)]")
            )
        )
    }
}
