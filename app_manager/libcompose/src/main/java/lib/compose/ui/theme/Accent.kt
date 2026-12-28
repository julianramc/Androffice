package lib.compose.ui.theme

import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * The colour of each kind of document and tool, the same as its editor has (editors_accent_* in
 * editors-android), for a light and a dark screen.
 */
enum class Accent(private val onLight: Long, private val onDark: Long) {
    DOCS(0xFF1D5FBF, 0xFF7DB2FF),
    CELLS(0xFF0B7A4B, 0xFF4FD39B),
    SLIDES(0xFFB4500B, 0xFFFFB06A),
    PDF(0xFFB3193B, 0xFFFF8FA0),
    ASSISTANT(0xFF5548C8, 0xFFB5ABFF);

    fun color(isLight: Boolean): Color = Color(if (isLight) onLight else onDark)
}

/** The app's theme with the [accent] as its main colour, and words that can be read on it. */
@Composable
fun AccentTheme(accent: Accent, content: @Composable () -> Unit) = ManagerTheme {
    val colors = MaterialTheme.colors
    MaterialTheme(
        colors = colors.copy(
            primary = accent.color(colors.isLight),
            secondary = accent.color(colors.isLight),
            onPrimary = if (colors.isLight) Color.White else Color(0xFF17171C)
        ),
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
        content = content
    )
}
