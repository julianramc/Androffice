package lib.localai.ui

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.AlertDialog
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import lib.compose.ui.theme.colorTextSecondary
import lib.compose.ui.views.AppDivider
import lib.compose.ui.views.AppTextButton
import lib.localai.R
import lib.localai.model.AiModel
import lib.localai.model.ModelState
import lib.localai.model.ModelStore

/** The models to download and delete. [onReady] is called once one is there. */
@Composable
internal fun ModelsScreen(store: ModelStore, modifier: Modifier = Modifier, onReady: () -> Unit = {}) {
    Column(modifier = modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
        Text(
            text = stringResource(R.string.ai_models_description),
            style = MaterialTheme.typography.body2,
            color = MaterialTheme.colors.colorTextSecondary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        AiModel.entries.forEach { model ->
            ModelItem(store, model, onReady)
            AppDivider()
        }
    }
}

@Composable
private fun ModelItem(store: ModelStore, model: AiModel, onReady: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<ModelState?>(null) }
    var error by remember { mutableStateOf<Int?>(null) }
    var question by remember { mutableStateOf<Question?>(null) }
    // Counts what was done here, to read the state again
    var changes by remember { mutableIntStateOf(0) }

    LaunchedEffect(changes) {
        while (true) {
            val before = state
            state = store.state(model)
            if (before is ModelState.Downloading && state == ModelState.Missing) error = R.string.ai_download_failed
            if (state == ModelState.Downloaded) {
                if (!store.finish(model)) error = R.string.ai_download_damaged
                state = store.state(model)
            }
            if (state == ModelState.Ready) onReady()
            if (state !is ModelState.Downloading) break
            delay(POLL_MS)
        }
    }

    fun download(overMetered: Boolean) {
        error = null
        scope.launch {
            store.download(model, overMetered)
            changes++
        }
    }

    fun delete() {
        // Not a failed download
        state = null
        scope.launch {
            store.delete(model)
            changes++
        }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val light = model == AiModel.LIGHT
        Text(stringResource(if (light) R.string.ai_model_light else R.string.ai_model_standard), style = MaterialTheme.typography.subtitle1)
        Text(
            stringResource(if (light) R.string.ai_model_light_info else R.string.ai_model_standard_info) + "\n" +
                stringResource(R.string.ai_model_needs, Formatter.formatShortFileSize(context, model.size), model.memoryGb),
            style = MaterialTheme.typography.body2,
            color = MaterialTheme.colors.colorTextSecondary
        )
        when (val current = state) {
            is ModelState.Downloading -> {
                LinearProgressIndicator(progress = current.bytes.toFloat() / model.size, modifier = Modifier.fillMaxWidth())
                Text(
                    if (current.waiting) stringResource(R.string.ai_download_waiting) else stringResource(
                        R.string.ai_download_progress,
                        Formatter.formatShortFileSize(context, current.bytes.coerceAtLeast(0)), Formatter.formatShortFileSize(context, model.size)
                    ),
                    style = MaterialTheme.typography.body2
                )
            }
            ModelState.Downloaded -> {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.ai_download_checking), style = MaterialTheme.typography.body2)
            }
            ModelState.Ready -> Text(stringResource(R.string.ai_model_ready), color = MaterialTheme.colors.primary, style = MaterialTheme.typography.body2)
            else -> Unit
        }
        error?.let { Text(stringResource(it), color = MaterialTheme.colors.error, style = MaterialTheme.typography.body2) }
        when (state) {
            ModelState.Missing -> AppTextButton(title = R.string.ai_download) {
                when {
                    !store.hasRoom(model) -> error = R.string.ai_no_room
                    store.isMetered -> question = Question.METERED
                    else -> download(overMetered = false)
                }
            }
            is ModelState.Downloading -> AppTextButton(title = R.string.ai_cancel, onClick = ::delete)
            ModelState.Ready -> AppTextButton(title = R.string.ai_delete, textColor = MaterialTheme.colors.error) { question = Question.DELETE }
            else -> Unit
        }
    }

    question?.let { asked ->
        val metered = asked == Question.METERED
        AlertDialog(
            onDismissRequest = { question = null },
            text = {
                Text(
                    if (metered) stringResource(R.string.ai_metered_question, Formatter.formatShortFileSize(context, model.size))
                    else stringResource(R.string.ai_delete_question)
                )
            },
            confirmButton = {
                AppTextButton(title = if (metered) R.string.ai_download else R.string.ai_delete) {
                    question = null
                    if (metered) download(overMetered = true) else delete()
                }
            },
            dismissButton = { AppTextButton(title = R.string.ai_cancel) { question = null } }
        )
    }
}

private enum class Question { METERED, DELETE }

private const val POLL_MS = 1000L
