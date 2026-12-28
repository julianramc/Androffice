package lib.pdftools.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import lib.compose.ui.theme.colorTextSecondary
import lib.pdftools.PdfItem
import lib.pdftools.R
import lib.pdftools.Sheet

/** The colours of the files, by their places. */
private val FILE_COLORS = listOf(0xFF1D5FBF, 0xFFB4500B, 0xFF0B7A4B, 0xFFB3193B, 0xFF5548C8, 0xFF00838F, 0xFF8E6C00, 0xFFAD1480).map { Color(it) }

internal fun colorOf(index: Int): Color = FILE_COLORS[index % FILE_COLORS.size]

/**
 * All the pages as on a light table: touching one chooses it, and pressing longer takes it to
 * another place, with the other chosen ones behind it.
 */
@Composable
internal fun LightTableGrid(state: PdfToolsState, viewModel: PdfToolsViewModel, modifier: Modifier = Modifier) {
    val table = state.table
    val grid = rememberLazyGridState()
    val drag = remember(grid) { PageDrag(grid) }
    val enabled by rememberUpdatedState(!state.working)
    val sheets by rememberUpdatedState(table.sheets)
    val haptics = LocalHapticFeedback.current

    // Near an edge, what is dragged goes on beyond it
    LaunchedEffect(drag.dragged) {
        while (drag.dragged != null) {
            val step = drag.overEdge()
            if (step != 0f && grid.scrollBy(step) != 0f) drag.dragged?.let { id -> drag.placeUnder()?.let { viewModel.drag(id, it) } }
            delay(FRAME_MS)
        }
    }

    val several = state.items.size > 1
    LazyVerticalGrid(
        columns = GridCells.Adaptive(96.dp),
        state = grid,
        contentPadding = PaddingValues(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.pointerInput(Unit) {
            detectDragGesturesAfterLongPress(
                onDragStart = { at ->
                    if (enabled && drag.start(at)) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                onDrag = { change, by ->
                    change.consume()
                    drag.move(by)
                    val id = drag.dragged
                    val place = drag.placeUnder()
                    if (id != null && place != null && sheets.getOrNull(place)?.id != id) viewModel.drag(id, place)
                },
                onDragEnd = { drag.end()?.let(viewModel::drop) },
                onDragCancel = { drag.end()?.let(viewModel::drop) }
            )
        }
    ) {
        itemsIndexed(table.sheets, key = { _, sheet -> sheet.id }) { index, sheet ->
            val isDragged = drag.dragged == sheet.id
            val item = state.items.firstOrNull { it.id == sheet.item }
            PageCard(
                sheet, item, index,
                color = if (several && item != null) colorOf(state.items.indexOf(item)) else null,
                part = if (table.isCut(sheet.id)) table.parts().indexOfFirst { it.first().id == sheet.id } + 1 else null,
                isChosen = sheet.id in table.chosen,
                enabled = !state.working,
                viewModel = viewModel,
                last = table.sheets.lastIndex,
                modifier = if (isDragged) {
                    Modifier.zIndex(1f).graphicsLayer {
                        val offset = drag.offsetOf(sheet.id)
                        translationX = offset.x
                        translationY = offset.y
                        scaleX = 1.08f
                        scaleY = 1.08f
                        shadowElevation = 8.dp.toPx()
                        shape = RoundedCornerShape(8.dp)
                    }
                } else {
                    Modifier.animateItem()
                }
            )
        }
    }
}

@Composable
private fun PageCard(
    sheet: Sheet,
    item: PdfItem?,
    index: Int,
    color: Color?,
    part: Int?,
    isChosen: Boolean,
    enabled: Boolean,
    viewModel: PdfToolsViewModel,
    last: Int,
    modifier: Modifier
) {
    val name = if (sheet.isBlank) stringResource(R.string.pdf_blank_page) else stringResource(R.string.pdf_page_of, sheet.page, item?.name.orEmpty())
    val description = if (part == null) name else "$name. " + stringResource(R.string.pdf_part, part)
    val earlier = stringResource(R.string.pdf_move_earlier)
    val later = stringResource(R.string.pdf_move_later)
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colors.background)
            .clickable(enabled = enabled) { viewModel.change { it.toggled(sheet.id) } }
            .semantics(mergeDescendants = true) {
                contentDescription = description
                selected = isChosen
                // Without dragging
                customActions = listOfNotNull(
                    CustomAccessibilityAction(earlier) { viewModel.change { it.moved(sheet.id, index - 1) }; true }.takeIf { index > 0 },
                    CustomAccessibilityAction(later) { viewModel.change { it.moved(sheet.id, index + 1) }; true }.takeIf { index < last }
                )
            }
    ) {
        // Where a new PDF begins
        if (part != null) Text(
            stringResource(R.string.pdf_part, part),
            style = MaterialTheme.typography.caption,
            color = MaterialTheme.colors.onPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colors.primary).padding(vertical = 2.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(MaterialTheme.colors.onBackground.copy(alpha = 0.08f))
                .border(if (isChosen) 3.dp else 0.dp, if (isChosen) MaterialTheme.colors.primary else Color.Transparent, shape),
            contentAlignment = Alignment.Center
        ) {
            if (item != null) Thumbnail(item, sheet, viewModel.thumbnails)
            else Box(modifier = Modifier.fillMaxSize().padding(12.dp).aspectRatio(0.7f).background(Color.White))
            if (isChosen) Icon(
                painterResource(R.drawable.ic_pdf_check),
                contentDescription = null,
                tint = MaterialTheme.colors.onPrimary,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp).background(MaterialTheme.colors.primary, CircleShape).padding(2.dp)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (color != null) Box(modifier = Modifier.size(8.dp).background(color, CircleShape))
            Text((index + 1).toString(), style = MaterialTheme.typography.caption, color = MaterialTheme.colors.colorTextSecondary)
        }
    }
}

@Composable
private fun Thumbnail(item: PdfItem, sheet: Sheet, thumbnails: Thumbnails) {
    val picture by produceState<Bitmap?>(null, item.id, sheet.page, item.lock) { value = thumbnails.of(item, sheet.page) }
    picture?.let {
        Image(
            bitmap = it.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().padding(6.dp).rotate(sheet.turn.toFloat())
        )
    }
}

/** The page that is dragged over the [grid] and where the finger is. */
private class PageDrag(private val grid: LazyGridState) {

    var dragged by mutableStateOf<Int?>(null)
        private set
    private var finger by mutableStateOf(Offset.Zero)
    // From the middle of the page to the finger
    private var hold = Offset.Zero

    private val pages get() = grid.layoutInfo.visibleItemsInfo

    fun start(at: Offset): Boolean {
        val page = pages.firstOrNull { it.contains(at) } ?: return false
        dragged = page.key as Int
        finger = at
        hold = at - page.middle
        return true
    }

    fun move(by: Offset) {
        finger += by
    }

    fun end(): Int? = dragged.also { dragged = null }

    /** The place under the finger, if a page is there. */
    fun placeUnder(): Int? = pages.firstOrNull { it.contains(finger) }?.index

    /** How far the page is from its place, for it to stay under the finger. */
    fun offsetOf(id: Int): Offset = pages.firstOrNull { it.key == id }?.let { finger - hold - it.middle } ?: Offset.Zero

    /** How much to scroll for what is beyond an edge the finger is near. */
    fun overEdge(): Float {
        val height = grid.layoutInfo.viewportSize.height
        val edge = height * EDGE
        return when {
            height == 0 -> 0f
            finger.y < edge -> (finger.y - edge) * SPEED
            finger.y > height - edge -> (finger.y - height + edge) * SPEED
            else -> 0f
        }
    }

    // In the grid's coordinates, as the finger: its content begins after the padding
    private val LazyGridItemInfo.corner
        get() = Offset(offset.x.toFloat(), (offset.y - grid.layoutInfo.viewportStartOffset).toFloat())

    private val LazyGridItemInfo.middle
        get() = size.toSize().let { corner + Offset(it.width / 2, it.height / 2) }

    private fun LazyGridItemInfo.contains(at: Offset) =
        size.toSize().let { at.x >= corner.x && at.x <= corner.x + it.width && at.y >= corner.y && at.y <= corner.y + it.height }

    private companion object {
        const val EDGE = 0.12f
        const val SPEED = 0.25f
    }
}

private const val FRAME_MS = 16L
