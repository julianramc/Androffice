package lib.editors.gbase.ui.speech

import android.content.Context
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
import lib.editors.resources.R as Resources

/** The buttons while a document is read aloud, below it. */
internal class ReadAloudBar(private val context: Context, private val actions: Actions) {

    interface Actions {
        fun playOrPause()
        fun previous()
        fun next()
        fun chooseSpeed(anchor: View)
        fun chooseVoice(anchor: View)
        fun stop()
    }

    private val density = context.resources.displayMetrics.density
    private lateinit var play: ImageButton
    private lateinit var speed: TextView

    val view: View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        val background = TypedValue()
        context.theme.resolveAttribute(android.R.attr.colorBackground, background, true)
        setBackgroundColor(background.data)
        elevation = 4 * density
        isVisible = false
        addView(button(Resources.drawable.ic_editor_voice, Resources.string.editors_read_aloud_voice) { actions.chooseVoice(it) })
        addView(button(Resources.drawable.ic_editor_skip_previous, Resources.string.editors_read_aloud_previous) { actions.previous() })
        play = button(Resources.drawable.ic_editor_play, Resources.string.editors_read_aloud_play) { actions.playOrPause() }
        addView(play)
        addView(button(Resources.drawable.ic_editor_skip_next, Resources.string.editors_read_aloud_next) { actions.next() })
        speed = TextView(context).apply {
            gravity = Gravity.CENTER
            textSize = 16f
            minWidth = dp(56)
            minHeight = dp(48)
            setBackgroundResource(R.drawable.editor_tool_background)
            setOnClickListener { actions.chooseSpeed(it) }
        }
        addView(speed)
        addView(button(Resources.drawable.ic_editor_close, Resources.string.editors_read_aloud_stop) { actions.stop() })
        Accessibility.pane(this, context.getString(Resources.string.editors_read_aloud))
    }

    fun update(isPlaying: Boolean, rate: String) {
        view.isVisible = true
        val label = if (isPlaying) Resources.string.editors_read_aloud_pause else Resources.string.editors_read_aloud_play
        play.setImageResource(if (isPlaying) Resources.drawable.ic_editor_pause else Resources.drawable.ic_editor_play)
        play.contentDescription = context.getString(label)
        TooltipCompat.setTooltipText(play, play.contentDescription)
        speed.text = rate
        speed.contentDescription = "${context.getString(Resources.string.editors_read_aloud_speed)}: $rate"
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
}
