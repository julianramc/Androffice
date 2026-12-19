package lib.ocr.scan.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import lib.compose.ui.theme.colorTextSecondary
import lib.compose.ui.views.AppButton
import lib.compose.ui.views.AppTextButton
import lib.ocr.R
import lib.ocr.scan.Fit
import lib.ocr.scan.Point
import lib.ocr.scan.Quad

/** The photo with the sheet's corners, to drag them where the sheet's corners are. */
@Composable
internal fun CornersScreen(page: ScanPage, picture: Bitmap, onDone: (Quad) -> Unit) {
    val image = remember(picture) { picture.asImageBitmap() }
    val toShown = picture.width.toFloat() / page.width
    var quad by remember(page.id) { mutableStateOf(page.quad.scaled(toShown)) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val fit = Fit.of(picture.width, picture.height, size.width.toFloat(), size.height.toFloat())
    val handle = with(LocalDensity.current) { 14.dp.toPx() }
    val accent = MaterialTheme.colors.primary

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(stringResource(R.string.scan_corners_description), style = MaterialTheme.typography.body2, color = MaterialTheme.colors.colorTextSecondary)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .onSizeChanged { size = it }
                .pointerInput(picture, size) {
                    var dragged: Point? = null
                    detectDragGestures(
                        onDragStart = { start -> dragged = fit.toPicture(Point(start.x, start.y)) },
                        onDragEnd = { dragged = null },
                        onDragCancel = { dragged = null }
                    ) { change, _ ->
                        val from = dragged ?: return@detectDragGestures
                        val to = fit.toPicture(Point(change.position.x, change.position.y))
                        quad = quad.moveNearest(from, to, picture.width, picture.height)
                        dragged = to
                        change.consume()
                    }
                }
        ) {
            Image(image, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            Canvas(modifier = Modifier.fillMaxSize()) {
                val corners = quad.points.map { fit.toView(it) }.map { Offset(it.x, it.y) }
                val outline = Path().apply {
                    moveTo(corners[0].x, corners[0].y)
                    corners.drop(1).forEach { lineTo(it.x, it.y) }
                    close()
                }
                drawPath(outline, accent.copy(alpha = 0.2f))
                drawPath(outline, accent, style = Stroke(width = 2.dp.toPx()))
                corners.forEach {
                    drawCircle(Color.White, radius = handle, center = it)
                    drawCircle(accent, radius = handle, center = it, style = Stroke(width = 3.dp.toPx()))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppTextButton(title = R.string.scan_whole_photo) { quad = Quad.whole(picture.width, picture.height) }
            AppButton(modifier = Modifier.padding(start = 8.dp), titleResId = R.string.scan_corners_done) { onDone(quad) }
        }
    }
}
