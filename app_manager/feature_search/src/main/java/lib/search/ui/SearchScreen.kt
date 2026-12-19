package lib.search.ui

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Checkbox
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import lib.compose.ui.theme.colorTextSecondary
import lib.compose.ui.views.AppDivider
import lib.search.R
import lib.search.Snippet

@Composable
internal fun SearchScreen(viewModel: SearchViewModel, onOpen: (String) -> Unit) {
    val state by viewModel.state.collectAsState()

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        OutlinedTextField(
            value = state.query,
            onValueChange = { viewModel.search(it) },
            label = { Text(stringResource(R.string.search_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth().toggleable(value = state.readScans, role = Role.Checkbox, onValueChange = viewModel::setReadScans),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = state.readScans, onCheckedChange = null)
            Text(stringResource(R.string.search_read_scans), modifier = Modifier.padding(start = 8.dp), style = MaterialTheme.typography.body2)
        }
        val indexing = state.indexing
        if (indexing != null) {
            Text(stringResource(R.string.search_indexing, indexing.first, indexing.second), style = MaterialTheme.typography.caption)
            LinearProgressIndicator(progress = indexing.first.toFloat() / maxOf(1, indexing.second), modifier = Modifier.fillMaxWidth())
        } else {
            Text(pluralStringResource(R.plurals.search_indexed, state.indexed, state.indexed), style = MaterialTheme.typography.caption)
        }
        val results = state.results
        when {
            results == null -> Text(
                stringResource(R.string.search_description),
                style = MaterialTheme.typography.body2,
                color = MaterialTheme.colors.colorTextSecondary,
                modifier = Modifier.padding(top = 16.dp)
            )
            results.isEmpty() -> Text(stringResource(R.string.search_nothing), modifier = Modifier.padding(top = 16.dp))
            else -> LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                items(results, key = { it.path }) { result ->
                    Column(modifier = Modifier.fillMaxWidth().clickable { onOpen(result.path) }.padding(vertical = 8.dp)) {
                        Text(result.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis, style = MaterialTheme.typography.subtitle1)
                        Text(
                            result.folder + " · " + DateUtils.getRelativeTimeSpanString(result.modified).toString(),
                            style = MaterialTheme.typography.caption,
                            color = MaterialTheme.colors.colorTextSecondary
                        )
                        Text(highlighted(result.snippet, MaterialTheme.colors.primary), style = MaterialTheme.typography.body2, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    AppDivider()
                }
            }
        }
    }
}

private fun highlighted(snippet: Snippet, color: androidx.compose.ui.graphics.Color): AnnotatedString = buildAnnotatedString {
    append(snippet.text)
    snippet.marks.forEach { (start, end) -> addStyle(SpanStyle(fontWeight = FontWeight.Bold, color = color), start, end) }
}
