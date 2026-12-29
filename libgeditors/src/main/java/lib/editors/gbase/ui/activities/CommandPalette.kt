package lib.editors.gbase.ui.activities

import android.app.Activity
import android.content.Context
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.text.InputType
import android.view.Gravity
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import lib.editors.gbase.R
import lib.editors.gbase.command.Command
import lib.editors.gbase.command.searchCommands
import lib.editors.resources.R as Resources

/**
 * Finds what the editor does by its name, or another one people use, and does it: everything in
 * its menus and bars, wherever it is.
 */
internal class CommandPalette(private val activity: Activity, private val panels: PanelHost) {

    private val preferences = activity.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val density = activity.resources.displayMetrics.density

    /** [findInDocument] looks for what was typed in the document instead; null where that can't be done. */
    fun show(commands: List<Command>, findInDocument: ((String) -> Unit)?) {
        val recent = preferences.getString(RECENT, null)?.split("\n").orEmpty()
        lateinit var panel: PanelHost.Panel
        fun run(command: Command) {
            preferences.edit().putString(RECENT, (listOf(command.label) + recent.filter { it != command.label }).take(MOST_RECENT).joinToString("\n")).apply()
            panel.dismiss()
            // Once the panel and the keyboard are gone: it may show another one
            activity.window.decorView.postDelayed(command.run, AFTER_MS)
        }

        val found = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        fun list(query: String) {
            found.removeAllViews()
            val best = searchCommands(query, commands, recent).take(MOST_SHOWN)
            best.forEach { command -> found.addView(row(command.label, command.group, picture(command.icon)) { run(command) }) }
            if (query.isNotBlank() && findInDocument != null) {
                val label = activity.getString(Resources.string.editors_command_find, query.trim())
                found.addView(row(label, "", ContextCompat.getDrawable(activity, Resources.drawable.ic_editor_search)) {
                    panel.dismiss()
                    findInDocument(query.trim())
                })
            }
            if (found.childCount == 0) found.addView(TextView(activity).apply {
                setText(Resources.string.editors_command_none)
                setPaddingRelative(dp(16), dp(16), dp(16), dp(16))
            })
        }

        val field = EditText(activity).apply {
            setHint(Resources.string.editors_command_hint)
            setSingleLine()
            // Nothing is corrected on the way: the finder understands mistakes, and a keyboard that
            // is behind would move the letters
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_GO
            setCompoundDrawablesRelativeWithIntrinsicBounds(ContextCompat.getDrawable(context, Resources.drawable.ic_editor_bolt), null, null, null)
            compoundDrawablePadding = dp(8)
            doAfterTextChanged { list(it.toString()) }
            // The best one
            setOnEditorActionListener { _, _, _ ->
                found.children.firstOrNull { it.isClickable }?.performClick()
                true
            }
        }
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(field, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(12)
                marginEnd = dp(12)
            })
            addView(found)
            // As high as the screen allows, so that the list doesn't move the field
            minimumHeight = activity.resources.displayMetrics.heightPixels * 3 / 4
        }
        list("")
        panel = panels.show(activity.getString(Resources.string.editors_command), content) {}
        field.requestFocus()
        field.post { activity.getSystemService(InputMethodManager::class.java)?.showSoftInput(field, 0) }
    }

    // A drawable, or its id
    private fun picture(icon: Any?) = icon as? Drawable ?: (icon as? Int)?.let { ContextCompat.getDrawable(activity, it) }

    private fun row(label: String, group: String, icon: Drawable?, onClick: () -> Unit) = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(48)
        setPaddingRelative(dp(16), 0, dp(16), 0)
        setBackgroundResource(R.drawable.editor_tool_background)
        addView(ImageView(context).apply {
            setImageDrawable(icon)
            imageTintList = ContextCompat.getColorStateList(context, Resources.color.editors_tool_icon)
        }, LinearLayout.LayoutParams(dp(24), dp(24)))
        addView(TextView(context).apply {
            text = label
            textSize = 16f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPaddingRelative(dp(16), 0, dp(8), 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(TextView(context).apply {
            text = group
            textSize = 12f
            alpha = 0.6f
        })
        setOnClickListener { onClick() }
    }

    private fun dp(value: Int) = (value * density).toInt()

    companion object {
        private const val PREFERENCES = "lib.editors.commands"
        private const val RECENT = "recent"
        private const val MOST_RECENT = 6
        private const val MOST_SHOWN = 40
        private const val AFTER_MS = 250L

        /** The items that [fill] puts in a menu, and those of its submenus, as commands in a [group]. */
        fun ofMenu(activity: Activity, anchor: View, group: String, fill: (Menu) -> Unit): List<Command> {
            val menu = PopupMenu(activity, anchor).menu
            fill(menu)
            fun items(from: Menu, inside: String): List<Command> = (0 until from.size()).map { from.getItem(it) }.flatMap { item ->
                val label = item.title.toString()
                when {
                    !item.isVisible || !item.isEnabled -> emptyList()
                    item.hasSubMenu() -> items(item.subMenu!!, label)
                    else -> listOf(Command(label, inside, words(activity, label), { menu.performIdentifierAction(item.itemId, 0) }, item.icon))
                }
            }
            return items(menu, group)
        }

        /** The buttons of a bar that are shown and can be used, as commands in a [group]. */
        fun ofButtons(bar: ViewGroup, group: String): List<Command> = bar.children.filter { it.isVisible && it.isEnabled }.mapNotNull { button ->
            val label = button.contentDescription?.toString() ?: return@mapNotNull null
            Command(label, group, words(bar.context, label), { button.performClick() }, (button as? ImageView)?.drawable?.constantState?.newDrawable(bar.resources)?.mutate())
        }.toList()

        // Other names people use, by the name here
        private fun words(context: Context, label: String): String {
            val all = OTHER_WORDS.getOrPut(context.resources.configuration.locales[0].language) {
                context.resources.getStringArray(Resources.array.editors_command_names)
                    .zip(context.resources.getStringArray(Resources.array.editors_command_words)).toMap()
            }
            return all[label].orEmpty()
        }

        private val OTHER_WORDS = mutableMapOf<String, Map<String, String>>()
    }
}
