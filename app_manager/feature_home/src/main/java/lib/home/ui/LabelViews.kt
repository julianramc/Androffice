package lib.home.ui

import android.app.Dialog
import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import lib.home.LabelColor
import lib.home.R
import lib.home.engine.DocumentLabels

internal val LabelColor.title: Int
    get() = when (this) {
        LabelColor.RED -> R.string.home_label_red
        LabelColor.ORANGE -> R.string.home_label_orange
        LabelColor.YELLOW -> R.string.home_label_yellow
        LabelColor.GREEN -> R.string.home_label_green
        LabelColor.BLUE -> R.string.home_label_blue
        LabelColor.PURPLE -> R.string.home_label_purple
    }

@Composable
internal fun LabelColor.color(): Color = Color((if (MaterialTheme.colors.isLight) light else dark) or OPAQUE)

private const val OPAQUE = 0xFF shl 24

/** The label of a document or a folder, on its picture or beside its name. */
@Composable
internal fun LabelDot(label: LabelColor?, modifier: Modifier = Modifier, size: Dp = 14.dp) {
    if (label == null) return
    val name = stringResource(label.title)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(label.color())
            .border(1.5.dp, Color.White, CircleShape)
            .semantics { contentDescription = name }
    )
}

/** The colors to choose one from, the [chosen] one marked; null, the first, is none. */
@Composable
internal fun LabelRow(colors: List<LabelColor>, chosen: LabelColor?, none: Int, modifier: Modifier = Modifier, onChoose: (LabelColor?) -> Unit) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        (listOf(null) + colors).forEach { label ->
            val name = stringResource(label?.title ?: none)
            val isChosen = label == chosen
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.RadioButton) { onChoose(label) }
                    .semantics {
                        contentDescription = name
                        selected = isChosen
                    },
                contentAlignment = Alignment.Center
            ) {
                val line = MaterialTheme.colors.onSurface.copy(alpha = if (isChosen) 0.9f else 0.35f)
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(label?.color() ?: Color.Transparent)
                        .border(if (isChosen) 2.5.dp else 1.dp, line, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (label == null) Icon(
                        painterResource(R.drawable.ic_home_no_label), contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colors.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
        }
    }
}

/** For the lists made of Android's views: the label at the end of a name, and choosing one. */
object LabelViews {

    fun show(name: TextView, address: String?) {
        val label = address?.takeIf { it.isNotEmpty() }?.let { DocumentLabels(name.context).of(it) }
        name.compoundDrawablePadding = if (label != null) (6 * name.resources.displayMetrics.density).toInt() else 0
        name.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, label?.let { dot(name, it, 10) }, null)
    }

    /** Asks for the label of what is at [address]. */
    fun choose(context: Context, address: String, onChosen: () -> Unit): Dialog {
        val labels = DocumentLabels(context)
        val colors = listOf(null) + LabelColor.entries
        val rows = object : ArrayAdapter<LabelColor?>(context, android.R.layout.simple_list_item_single_choice, colors) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                (super.getView(position, convertView, parent) as TextView).also { row ->
                    row.setText(colors[position]?.title ?: R.string.home_label_none)
                    val density = row.resources.displayMetrics.density
                    row.compoundDrawablePadding = (16 * density).toInt()
                    row.setCompoundDrawablesRelativeWithIntrinsicBounds(dot(row, colors[position], 18), null, null, null)
                }
        }
        return AlertDialog.Builder(context)
            .setTitle(R.string.home_label)
            .setSingleChoiceItems(rows, colors.indexOf(labels.of(address))) { dialog, which ->
                labels.set(address, colors[which])
                dialog.dismiss()
                onChosen()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // A ring for none
    private fun dot(row: TextView, label: LabelColor?, dp: Int) = GradientDrawable().apply {
        val density = row.resources.displayMetrics.density
        shape = GradientDrawable.OVAL
        if (label != null) setColor(label.on(row.context)) else setStroke((1.5f * density).toInt(), row.currentTextColor)
        val size = (dp * density).toInt()
        setSize(size, size)
    }

    private fun LabelColor.on(context: Context): Int {
        val isDark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        return (if (isDark) dark else light) or OPAQUE
    }
}
