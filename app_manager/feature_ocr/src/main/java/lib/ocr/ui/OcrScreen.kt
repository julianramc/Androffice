package lib.ocr.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import lib.compose.ui.theme.colorTextSecondary
import lib.compose.ui.views.AppButton
import lib.compose.ui.views.AppTextButton
import lib.ocr.R

@Composable
internal fun OcrScreen(
    viewModel: OcrViewModel,
    canAskAi: Boolean,
    canInsert: Boolean,
    onChoose: () -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onSave: () -> Unit,
    onAskAi: (String) -> Unit,
    onInsert: (String) -> Unit
) {
    val state by viewModel.state.collectAsState()
    val text = state.text

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (text == null && !state.working) {
            Text(
                stringResource(R.string.ocr_description),
                style = MaterialTheme.typography.body2,
                color = MaterialTheme.colors.colorTextSecondary
            )
        }
        AppTextButton(title = R.string.ocr_choose, enabled = !state.working, onClick = onChoose)
        if (state.working) {
            val page = state.page
            Text(
                if (page == null) stringResource(R.string.ocr_reading) else stringResource(R.string.ocr_reading_page, page.first, page.second),
                style = MaterialTheme.typography.body2
            )
            if (page == null) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(progress = page.first.toFloat() / page.second, modifier = Modifier.fillMaxWidth())
            }
        }
        state.error?.let { (message, name) -> Text(stringResource(message, name), color = MaterialTheme.colors.error) }
        if (text != null && !state.working) {
            if (text.isEmpty()) {
                Text(stringResource(R.string.ocr_nothing), modifier = Modifier.padding(vertical = 8.dp))
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp)) {
                    SelectionContainer {
                        Text(text, modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()))
                    }
                }
                if (state.saved) Text(stringResource(R.string.ocr_saved), color = MaterialTheme.colors.primary)
                Row {
                    AppTextButton(title = R.string.ocr_copy) { onCopy(text) }
                    AppTextButton(title = R.string.ocr_share) { onShare(text) }
                    AppTextButton(title = R.string.ocr_save, onClick = onSave)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (canAskAi) AppTextButton(title = R.string.ocr_ask_ai) { onAskAi(text) }
                    if (canInsert) AppButton(titleResId = R.string.ocr_insert) { onInsert(text) }
                }
            }
        }
    }
}
