package lib.pdftools.ui

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import lib.compose.ui.theme.colorTextSecondary
import lib.compose.ui.views.AppButton
import lib.compose.ui.views.AppDivider
import lib.compose.ui.views.AppTextButton
import lib.pdftools.R

@Composable
internal fun PdfToolsScreen(
    viewModel: PdfToolsViewModel,
    onAdd: () -> Unit,
    onCreate: () -> Unit,
    onOpen: (Uri) -> Unit,
    onSign: () -> Unit,
    onUnlock: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val items = state.items

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        // The other tools, each on its own screen
        Row {
            AppTextButton(title = R.string.pdf_sign_open, enabled = !state.working, onClick = onSign)
            AppTextButton(title = R.string.pdf_unlock_open, enabled = !state.working, onClick = onUnlock)
        }
        AppDivider()
        Text(
            stringResource(R.string.pdf_tools_description),
            style = MaterialTheme.typography.body2,
            color = MaterialTheme.colors.colorTextSecondary
        )
        AppTextButton(title = R.string.pdf_add_files, enabled = !state.working, onClick = onAdd)
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                Item(item, isFirst = index == 0, enabled = !state.working, viewModel)
                AppDivider()
            }
        }
        if (state.working) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        state.error?.let { (message, name) -> Text(stringResource(message, name), color = MaterialTheme.colors.error) }
        val saved = state.saved
        if (saved != null && !state.working && state.error == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.pdf_saved), modifier = Modifier.weight(1f), color = MaterialTheme.colors.primary)
                AppTextButton(title = R.string.pdf_open) { onOpen(saved) }
            }
        }
        AppButton(
            modifier = Modifier.align(Alignment.CenterHorizontally),
            titleResId = R.string.pdf_create,
            enabled = items.isNotEmpty() && items.all { it.isValid } && !state.working,
            onClick = onCreate
        )
    }
}

@Composable
private fun Item(item: PdfItem, isFirst: Boolean, enabled: Boolean, viewModel: PdfToolsViewModel) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(item.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        Text(
            item.pageCount?.let { pluralStringResource(R.plurals.pdf_pages, it, it) } ?: stringResource(R.string.pdf_picture),
            style = MaterialTheme.typography.body2,
            color = MaterialTheme.colors.colorTextSecondary
        )
        if (item.pageCount != null && item.pageCount > 1) {
            OutlinedTextField(
                value = item.pages,
                onValueChange = { viewModel.setPages(item, it) },
                label = { Text(stringResource(if (item.isValid) R.string.pdf_pages_hint else R.string.pdf_pages_wrong, item.pageCount)) },
                isError = !item.isValid,
                enabled = enabled,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Row {
            if (!isFirst) AppTextButton(title = R.string.pdf_move_up, enabled = enabled) { viewModel.moveUp(item) }
            AppTextButton(title = R.string.pdf_remove, enabled = enabled, textColor = MaterialTheme.colors.error) { viewModel.remove(item) }
        }
    }
}
