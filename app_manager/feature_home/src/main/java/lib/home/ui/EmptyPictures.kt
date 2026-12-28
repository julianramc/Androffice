package lib.home.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import lib.compose.ui.theme.Accent

/** The pictures of screens with nothing yet, in the app's own colors; drawn on 160 x 120. */
@Composable
internal fun FirstDocumentsPicture(modifier: Modifier = Modifier) {
    val isLight = MaterialTheme.colors.isLight
    val paper = if (isLight) Color.White else MaterialTheme.colors.surface
    Canvas(modifier = modifier.size(width = 160.dp, height = 120.dp)) {
        sheet(paper, Accent.SLIDES.color(isLight), left = 24f, top = 24f, turn = -10f) { color ->
            // A slide with its bars
            block(color.copy(alpha = 0.25f), 10f, 14f, 36f, 24f)
            for ((x, high) in listOf(14f to 8f, 24f to 14f, 34f to 18f)) block(color, x, 36f - high, 7f, high)
            line(color.copy(alpha = 0.35f), 10f, 48f, 24f)
        }
        sheet(paper, Accent.CELLS.color(isLight), left = 80f, top = 24f, turn = 10f) { color ->
            for (row in 0..3) for (column in 0..2) {
                block(color.copy(alpha = if (row == 0) 0.9f else 0.22f), 9f + column * 13f, 14f + row * 11f, 11f, 9f)
            }
        }
        sheet(paper, Accent.DOCS.color(isLight), left = 52f, top = 14f, turn = 0f) { color ->
            line(color, 10f, 16f, 24f)
            for ((at, long) in listOf(26f to 36f, 34f to 36f, 42f to 30f, 50f to 36f, 58f to 20f)) line(color.copy(alpha = 0.35f), 10f, at, long)
        }
    }
}

@Composable
internal fun EmptyFolderPicture(modifier: Modifier = Modifier) {
    val isLight = MaterialTheme.colors.isLight
    val paper = if (isLight) Color.White else MaterialTheme.colors.surface
    val folder = MaterialTheme.colors.primary
    Canvas(modifier = modifier.size(width = 160.dp, height = 120.dp)) {
        val unit = size.width / 160f
        block(folder.copy(alpha = 0.45f), 30f, 30f, 42f, 20f, 6f)
        block(folder.copy(alpha = 0.45f), 30f, 38f, 100f, 66f, 6f)
        sheet(paper, Accent.DOCS.color(isLight), left = 54f, top = 12f, turn = 4f) { color ->
            for ((at, long) in listOf(14f to 24f, 22f to 36f, 30f to 30f)) line(color.copy(alpha = 0.4f), 10f, at, long)
        }
        // Its front, open a little
        drawPath(Path().apply {
            moveTo(20f * unit, 58f * unit)
            lineTo(140f * unit, 58f * unit)
            lineTo(130f * unit, 104f * unit)
            lineTo(30f * unit, 104f * unit)
            close()
        }, folder.copy(alpha = 0.95f))
    }
}

private fun DrawScope.block(color: Color, x: Float, y: Float, width: Float, height: Float, corner: Float = 1.5f) {
    val unit = size.width / 160f
    drawRoundRect(color, Offset(x * unit, y * unit), Size(width * unit, height * unit), CornerRadius(corner * unit))
}

private fun DrawScope.line(color: Color, x: Float, y: Float, long: Float) = block(color, x, y, long, 3f)

// A page of 56 x 72 with what is [drawn] on it, in the place given
private fun DrawScope.sheet(paper: Color, accent: Color, left: Float, top: Float, turn: Float, drawn: DrawScope.(Color) -> Unit) {
    val unit = size.width / 160f
    rotate(turn, Offset((left + 28f) * unit, (top + 36f) * unit)) {
        drawContext.transform.translate(left * unit, top * unit)
        val area = Size(56f * unit, 72f * unit)
        drawRoundRect(Color.Black.copy(alpha = 0.10f), Offset(0f, 2f * unit), area, CornerRadius(6f * unit))
        drawRoundRect(paper, Offset.Zero, area, CornerRadius(6f * unit))
        drawRoundRect(accent.copy(alpha = 0.55f), Offset.Zero, area, CornerRadius(6f * unit), style = Stroke(1.5f * unit))
        drawn(accent)
        drawContext.transform.translate(-left * unit, -top * unit)
    }
}
