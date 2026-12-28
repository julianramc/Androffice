package lib.home.ui

import android.text.format.DateUtils
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lib.compose.ui.theme.colorTextSecondary
import lib.home.FolderEntry
import lib.home.R

/** The folders and documents of a pinned folder, with the documents' covers. */
@Composable
internal fun FolderScreen(
    state: FolderViewModel.State,
    address: (FolderEntry) -> String,
    onOpen: (FolderEntry) -> Unit,
    onTryAgain: () -> Unit,
    menu: @Composable (FolderEntry, onClose: () -> Unit) -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        when {
            state.isFailed -> Message(stringResource(R.string.home_folder_failed)) {
                TextButton(onClick = onTryAgain) { Text(stringResource(R.string.home_try_again)) }
            }
            state.entries.isEmpty() && !state.isLoading -> Message(stringResource(R.string.home_folder_empty)) { Others(state.others) }
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 108.dp),
                // Room for the button over the end
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(state.entries, key = { it.id }) { entry -> Entry(entry, address(entry), state.coversAt, { onOpen(entry) }) { onClose -> menu(entry, onClose) } }
                if (state.others > 0) item(span = { GridItemSpan(maxLineSpan) }) { Others(state.others) }
            }
        }
        if (state.isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Entry(
    entry: FolderEntry, address: String, coversAt: Int, onOpen: () -> Unit, menu: @Composable (onClose: () -> Unit) -> Unit
) {
    var isMenuShown by remember { mutableStateOf(false) }
    if (isMenuShown) Box { menu { isMenuShown = false } }
    Column(
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).combinedClickable(
            role = Role.Button,
            onLongClickLabel = stringResource(R.string.home_more),
            onLongClick = { isMenuShown = true },
            onClick = onOpen
        ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val picture = Modifier.fillMaxWidth().aspectRatio(0.8f)
        if (entry.isFolder) {
            Box(modifier = picture, contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_home_folder), contentDescription = null, modifier = Modifier.size(72.dp), tint = MaterialTheme.colors.primary)
            }
        } else {
            DocumentCover(address, entry.name, entry.kind, version = entry.date to coversAt, modifier = picture)
        }
        Text(
            text = entry.name,
            modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 6.dp),
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colors.onBackground
        )
        if (entry.date > 0 && !entry.isFolder) {
            Text(
                text = DateUtils.formatDateTime(LocalContext.current, entry.date, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL),
                fontSize = 11.sp,
                maxLines = 1,
                color = MaterialTheme.colors.colorTextSecondary
            )
        }
    }
}

@Composable
private fun Others(count: Int) {
    if (count > 0) Text(
        text = stringResource(R.string.home_folder_others, count),
        style = MaterialTheme.typography.caption,
        color = MaterialTheme.colors.colorTextSecondary
    )
}

@Composable
private fun Message(text: String, below: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = text, textAlign = TextAlign.Center, color = MaterialTheme.colors.onBackground)
        below()
    }
}
