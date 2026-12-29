package lib.editors.gbase.ui.activities

import android.content.Context
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import lib.editors.gbase.R
import lib.editors.gbase.formula.FunctionCatalog
import lib.editors.resources.R as Resources

/** All functions, by their groups or found by their names or what they do, with what they take. */
internal class FunctionsPanel(
    context: Context,
    private val panels: PanelHost
) : PanelBuilder<String?>(context) {

    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private var group: String? = RECENT_GROUP

    /** The next time it opens at the [group] of sdkjs' names of them. */
    fun showGroup(group: String) {
        this.group = group
    }

    /**
     * [separator] of arguments; [english] whether the names are, null if there are no others;
     * [onChoose] with the name to type. [onDismiss] whether one was chosen or not.
     */
    fun show(
        catalog: FunctionCatalog, separator: String, english: Boolean?, onEnglish: (Boolean) -> Unit, onDismiss: () -> Unit, onChoose: (String) -> Unit
    ) {
        updaters.clear()
        lateinit var panel: PanelHost.Panel
        val recent = preferences.getString(RECENT, null)?.split(' ').orEmpty().mapNotNull { catalog.of(it) }.ifEmpty { USUAL.mapNotNull { catalog.of(it) } }
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        var query = ""

        fun row(entry: FunctionCatalog.Entry): View = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(0, dp(8), 0, dp(8))
            minimumHeight = dp(48)
            setBackgroundResource(R.drawable.editor_tool_background)
            addView(TextView(context).apply {
                text = entry.name + "(" + entry.help?.arguments(separator).orEmpty() + ")"
                textSize = 15f
                setTypeface(typeface, Typeface.BOLD)
            })
            entry.help?.let { help ->
                addView(TextView(context).apply {
                    text = help.text
                    textSize = 14f
                    setTextColor(ContextCompat.getColor(context, Resources.color.editors_icon))
                })
            }
            setOnClickListener {
                val names = (listOf(entry.english) + recent.map { it.english }).distinct().take(MOST_RECENT)
                preferences.edit().putString(RECENT, names.joinToString(" ")).apply()
                panel.dismiss()
                onChoose(entry.name)
            }
        }

        fun fill() {
            val found = when {
                query.isNotBlank() -> catalog.search(query)
                group == RECENT_GROUP -> recent
                else -> group?.let { catalog.inGroup(it) } ?: catalog.search("")
            }
            list.removeAllViews()
            found.take(MOST_SHOWN).forEach { list.addView(row(it)) }
            // The rest once the panel is there: hundreds of them
            if (found.size > MOST_SHOWN) list.post { if (list.childCount == MOST_SHOWN) found.drop(MOST_SHOWN).forEach { list.addView(row(it)) } }
            if (found.isEmpty()) list.addView(TextView(context).apply {
                setText(Resources.string.editors_functions_none)
                setPaddingRelative(0, dp(16), 0, dp(16))
            })
        }

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(16), 0, dp(16), dp(24))
            addView(EditText(context).apply {
                setHint(Resources.string.editors_functions_search)
                isSingleLine = true
                setCompoundDrawablesRelativeWithIntrinsicBounds(ContextCompat.getDrawable(context, Resources.drawable.ic_editor_search), null, null, null)
                compoundDrawablePadding = dp(8)
                doAfterTextChanged {
                    query = it.toString()
                    fill()
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            scrollRow {
                fun pill(name: Int, value: String?) = choice(context.getString(name), { it == value }) {
                    group = value
                    updaters.forEach { it(value) }
                    fill()
                }
                pill(Resources.string.editors_functions_recent, RECENT_GROUP)
                for (one in catalog.groups) GROUPS[one]?.let { pill(it, one) }
                pill(Resources.string.editors_functions_all, null)
            }
            addView(list)
            if (english != null) switchRow(Resources.string.editors_functions_english, { english }) {
                panel.dismiss()
                onEnglish(it)
            }
        }
        fill()
        panel = panels.show(context.getString(Resources.string.editors_functions), content, onDismiss = onDismiss)
        updaters.forEach { it(group) }
    }

    private companion object {
        const val PREFERENCES = "functions"
        const val RECENT = "recent"
        const val MOST_RECENT = 12
        const val MOST_SHOWN = 40
        const val RECENT_GROUP = ""

        // Until others are used
        val USUAL = listOf("SUM", "AVERAGE", "COUNT", "MAX", "MIN", "IF", "SUMIF", "COUNTIF", "VLOOKUP", "XLOOKUP", "ROUND", "TODAY")

        // sdkjs' names of the groups
        val GROUPS = mapOf(
            "Mathematic" to Resources.string.editors_functions_group_math, "Statistical" to Resources.string.editors_functions_group_statistical,
            "Logical" to Resources.string.editors_functions_group_logical, "LookupAndReference" to Resources.string.editors_functions_group_lookup,
            "TextAndData" to Resources.string.editors_functions_group_text, "DateAndTime" to Resources.string.editors_functions_group_date,
            "Financial" to Resources.string.editors_functions_group_financial, "Engineering" to Resources.string.editors_functions_group_engineering,
            "Information" to Resources.string.editors_functions_group_information, "Database" to Resources.string.editors_functions_group_database,
            "Cube" to Resources.string.editors_functions_group_cube
        )
    }
}
