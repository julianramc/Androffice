package lib.ocr.scan.ui

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.Checkbox
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.RadioButton
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import lib.compose.ui.theme.colorTextSecondary
import lib.compose.ui.views.AppButton
import lib.compose.ui.views.AppDivider
import lib.compose.ui.views.AppTextButton
import lib.ocr.R
import lib.ocr.engine.ScanFilter

@Composable
internal fun ScanScreen(
    viewModel: ScanViewModel,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onSave: () -> Unit,
    onOpen: (Uri, ScanFormat) -> Unit
) {
    val state by viewModel.state.collectAsState()
    val enabled = !state.working

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (state.pages.isEmpty()) {
            Text(stringResource(R.string.scan_description), style = MaterialTheme.typography.body2, color = MaterialTheme.colors.colorTextSecondary)
        }
        Row {
            AppTextButton(title = R.string.scan_take_photo, enabled = enabled, onClick = onCamera)
            AppTextButton(title = R.string.scan_from_gallery, enabled = enabled, onClick = onGallery)
        }
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            itemsIndexed(state.pages, key = { _, page -> page.id }) { index, page ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val picture = remember(page.preview) { page.preview.asImageBitmap() }
                    Image(picture, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(72.dp))
                    Column(modifier = Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(R.string.scan_page, index + 1))
                        Row {
                            AppTextButton(title = R.string.scan_corners, enabled = enabled) { viewModel.edit(page) }
                            AppTextButton(title = R.string.scan_turn, enabled = enabled) { viewModel.turnRight(page) }
                        }
                        Row {
                            if (index > 0) AppTextButton(title = R.string.scan_move_up, enabled = enabled) { viewModel.moveUp(page) }
                            AppTextButton(title = R.string.scan_remove, enabled = enabled, textColor = MaterialTheme.colors.error) { viewModel.remove(page) }
                        }
                    }
                }
                AppDivider()
            }
        }
        if (state.pages.isNotEmpty()) {
            Text(stringResource(R.string.scan_look), style = MaterialTheme.typography.subtitle2, modifier = Modifier.padding(top = 8.dp))
            Row {
                FilterOption(R.string.scan_filter_document, state.filter == ScanFilter.DOCUMENT, enabled) { viewModel.setFilter(ScanFilter.DOCUMENT) }
                FilterOption(R.string.scan_filter_gray, state.filter == ScanFilter.GRAY, enabled) { viewModel.setFilter(ScanFilter.GRAY) }
                FilterOption(R.string.scan_filter_color, state.filter == ScanFilter.COLOR, enabled) { viewModel.setFilter(ScanFilter.COLOR) }
            }
            Text(stringResource(R.string.scan_save_as), style = MaterialTheme.typography.subtitle2, modifier = Modifier.padding(top = 8.dp))
            Row {
                FilterOption(R.string.scan_as_pdf, state.format == ScanFormat.PDF, enabled) { viewModel.setFormat(ScanFormat.PDF) }
                FilterOption(R.string.scan_as_word, state.format == ScanFormat.WORD, enabled) { viewModel.setFormat(ScanFormat.WORD) }
                FilterOption(R.string.scan_as_excel, state.format == ScanFormat.EXCEL, enabled) { viewModel.setFormat(ScanFormat.EXCEL) }
            }
            if (state.format != ScanFormat.PDF) {
                Text(
                    stringResource(if (state.format == ScanFormat.WORD) R.string.scan_as_word_note else R.string.scan_as_excel_note),
                    style = MaterialTheme.typography.caption,
                    color = MaterialTheme.colors.colorTextSecondary,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else Row(
                modifier = Modifier.fillMaxWidth().toggleable(value = state.readText, enabled = enabled, role = Role.Checkbox, onValueChange = viewModel::setReadText),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = state.readText, onCheckedChange = null, enabled = enabled)
                Text(stringResource(R.string.scan_read_text), modifier = Modifier.padding(start = 8.dp), style = MaterialTheme.typography.body2)
            }
        }
        if (state.working) {
            val progress = state.progress
            if (progress != null) {
                Text(stringResource(R.string.scan_saving, progress.first, progress.second), style = MaterialTheme.typography.body2)
                LinearProgressIndicator(progress = progress.first.toFloat() / progress.second, modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        state.error?.let { Text(stringResource(it), color = MaterialTheme.colors.error) }
        val saved = state.saved
        if (saved != null && !state.working) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.scan_saved), modifier = Modifier.weight(1f), color = MaterialTheme.colors.primary)
                AppTextButton(title = R.string.scan_open) { onOpen(saved.first, saved.second) }
            }
        }
        AppButton(
            modifier = Modifier.align(Alignment.CenterHorizontally),
            titleResId = R.string.scan_save,
            enabled = state.pages.isNotEmpty() && enabled,
            onClick = onSave
        )
    }
}

@Composable
private fun FilterOption(label: Int, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick).padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Text(stringResource(label), style = MaterialTheme.typography.body2)
    }
}
