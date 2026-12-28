package lib.convert.ui

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.RadioButton
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import lib.compose.ui.theme.colorTextSecondary
import lib.compose.ui.views.AppButton
import lib.compose.ui.views.AppTextButton
import lib.convert.R
import lib.convert.Target
import lib.convert.Way

@Composable
internal fun ConvertScreen(
    viewModel: ConvertViewModel,
    onChoose: () -> Unit,
    onConvert: () -> Unit,
    onSave: () -> Unit,
    onOpen: (Uri, String) -> Unit
) {
    val state by viewModel.state.collectAsState()

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).verticalScroll(rememberScrollState())) {
        Text(stringResource(R.string.convert_description), style = MaterialTheme.typography.body2, color = MaterialTheme.colors.colorTextSecondary)
        AppTextButton(title = R.string.convert_choose, enabled = !state.working, onClick = onChoose)
        state.name?.let { Text(it, style = MaterialTheme.typography.subtitle1, maxLines = 1, overflow = TextOverflow.MiddleEllipsis) }
        if (state.targets.isNotEmpty()) {
            Text(stringResource(R.string.convert_to), style = MaterialTheme.typography.subtitle2, modifier = Modifier.padding(top = 8.dp))
            state.targets.forEach { target ->
                Row(
                    modifier = Modifier.fillMaxWidth().selectable(
                        selected = target == state.target,
                        enabled = !state.working,
                        role = Role.RadioButton,
                        onClick = { viewModel.setTarget(target) }
                    ).padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = target == state.target, onClick = null, enabled = !state.working)
                    Text(label(target), modifier = Modifier.padding(start = 8.dp))
                }
            }
            state.target?.let { target ->
                note(target)?.let { Text(stringResource(it), style = MaterialTheme.typography.caption, color = MaterialTheme.colors.colorTextSecondary) }
            }
            AppButton(
                modifier = Modifier.padding(top = 8.dp).align(Alignment.CenterHorizontally),
                titleResId = R.string.convert_action,
                enabled = state.target != null && !state.working && state.converted == null,
                onClick = onConvert
            )
        }
        if (state.working) {
            val progress = state.progress
            if (progress != null) {
                Text(stringResource(R.string.convert_page_progress, progress.first, progress.second), style = MaterialTheme.typography.body2)
                LinearProgressIndicator(progress = progress.first.toFloat() / progress.second, modifier = Modifier.fillMaxWidth())
            } else {
                Text(stringResource(R.string.convert_working), style = MaterialTheme.typography.body2)
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        state.error?.let { Text(stringResource(it), color = MaterialTheme.colors.error, modifier = Modifier.padding(vertical = 8.dp)) }
        state.pictures?.let { Text(pluralStringResource(R.plurals.convert_pictures_saved, it, it), color = MaterialTheme.colors.primary) }
        val converted = state.converted
        if (converted != null && !state.working) {
            val saved = state.saved
            if (saved == null) {
                Text(stringResource(R.string.convert_ready, converted.name), color = MaterialTheme.colors.primary, modifier = Modifier.padding(vertical = 8.dp))
                AppButton(modifier = Modifier.align(Alignment.CenterHorizontally), titleResId = R.string.convert_save, onClick = onSave)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.convert_saved), modifier = Modifier.weight(1f), color = MaterialTheme.colors.primary)
                    if (converted.extension != "txt") AppTextButton(title = R.string.convert_open) { onOpen(saved, converted.extension) }
                }
            }
        }
    }
}

@Composable
private fun label(target: Target): String = when (target.way) {
    Way.EDITOR -> target.format.uppercase()
    Way.PDF_TO_WORD -> stringResource(R.string.convert_pdf_word)
    Way.PDF_TO_EXCEL -> stringResource(R.string.convert_pdf_excel)
    Way.PDF_TO_TEXT -> stringResource(R.string.convert_pdf_text)
    Way.PDF_TO_PICTURES -> stringResource(R.string.convert_pdf_pictures)
}

private fun note(target: Target): Int? = when (target.way) {
    Way.PDF_TO_WORD -> R.string.convert_pdf_word_note
    Way.PDF_TO_EXCEL -> R.string.convert_pdf_excel_note
    Way.PDF_TO_PICTURES -> R.string.convert_pdf_pictures_note
    Way.EDITOR -> if (target.format == "csv") R.string.convert_csv_note else null
    Way.PDF_TO_TEXT -> null
}
