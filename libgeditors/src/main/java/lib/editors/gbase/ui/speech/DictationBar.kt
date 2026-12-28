package lib.editors.gbase.ui.speech

import android.content.Context
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.TooltipCompat
import androidx.core.view.isVisible
import lib.editors.gbase.R
import lib.editors.gbase.ui.activities.Accessibility
import java.util.Locale
import lib.editors.resources.R as Resources

/** What is heard while dictating, below the document: the words as they are understood, and its buttons. */
internal class DictationBar(private val context: Context, private val actions: Actions) {

    interface Actions {
        fun listenOrPause()
        fun chooseLanguage(anchor: View)
        fun stop()
    }

    private val density = context.resources.displayMetrics.density
    private val mic = button(Resources.drawable.ic_editor_mic, Resources.string.editors_dictate) { actions.listenOrPause() }
    private val heard = TextView(context).apply {
        textSize = 16f
        isSingleLine = true
        // The last words are the ones to see
        ellipsize = TextUtils.TruncateAt.START
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        Accessibility.live(this)
    }
    private val language = TextView(context).apply {
        gravity = Gravity.CENTER
        textSize = 14f
        minWidth = dp(52)
        minHeight = dp(48)
        setBackgroundResource(R.drawable.editor_tool_background)
        setOnClickListener { actions.chooseLanguage(it) }
    }

    val view: View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val background = TypedValue()
        context.theme.resolveAttribute(android.R.attr.colorBackground, background, true)
        setBackgroundColor(background.data)
        elevation = 4 * density
        isVisible = false
        setPaddingRelative(dp(4), 0, dp(4), 0)
        addView(mic)
        addView(heard)
        addView(language)
        addView(button(Resources.drawable.ic_editor_close, Resources.string.editors_dictate_stop) { actions.stop() })
        Accessibility.pane(this, context.getString(Resources.string.editors_dictate))
    }

    /** [text]: what is heard, or what it waits for ([isHint]). */
    fun show(isListening: Boolean, text: String, isHint: Boolean, tag: String) {
        view.isVisible = true
        heard.text = text
        heard.alpha = if (isHint) HINT_ALPHA else 1f
        mic.contentDescription = context.getString(if (isListening) Resources.string.editors_dictate_pause else Resources.string.editors_dictate_go_on)
        TooltipCompat.setTooltipText(mic, mic.contentDescription)
        mic.isActivated = isListening
        if (!isListening) loudness(0f)
        val locale = Locale.forLanguageTag(tag)
        language.text = tag.uppercase(Locale.ROOT)
        language.contentDescription = "${context.getString(Resources.string.editors_dictate_language)}: ${locale.getDisplayName(locale)}"
    }

    /** How loud it's heard, from 0 to 1: the microphone grows with the voice. */
    fun loudness(level: Float) {
        mic.animate().scaleX(1 + level * GROWTH).scaleY(1 + level * GROWTH).setDuration(LOUDNESS_MS)
    }

    fun hide() {
        view.isVisible = false
    }

    private fun dp(value: Int) = (value * density).toInt()

    private fun button(icon: Int, description: Int, onClick: (View) -> Unit) = ImageButton(context).apply {
        layoutParams = LinearLayout.LayoutParams(dp(52), dp(48))
        setImageResource(icon)
        contentDescription = context.getString(description)
        TooltipCompat.setTooltipText(this, contentDescription)
        setPaddingRelative(dp(12), dp(12), dp(12), dp(12))
        scaleType = ImageView.ScaleType.FIT_CENTER
        setBackgroundResource(R.drawable.editor_tool_background)
        setOnClickListener(onClick)
    }

    private companion object {
        const val HINT_ALPHA = 0.6f
        const val GROWTH = 0.35f
        const val LOUDNESS_MS = 90L
    }
}
