package lib.localai.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedButton
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import lib.compose.ui.theme.colorTextSecondary
import lib.compose.ui.views.AppTextButton
import lib.compose.ui.views.AppTopBar
import lib.localai.R
import lib.localai.text.AssistantTask
import java.util.Locale

@Composable
internal fun AssistantPanel(
    viewModel: AssistantViewModel,
    document: String,
    isSelection: Boolean,
    isEditable: Boolean,
    onCopy: (String) -> Unit,
    onInsert: (String) -> Unit,
    onClose: () -> Unit
) {
    var ready by remember { mutableStateOf(viewModel.store.ready() != null) }
    // The document stays visible above; a tap on it closes the panel
    Box(modifier = Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose)) {
        Surface(
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
            color = MaterialTheme.colors.background,
            elevation = 16.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding()
                .widthIn(max = 640.dp)
                .fillMaxHeight(PANEL_HEIGHT)
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
        ) {
            Column {
                AppTopBar(title = R.string.ai_assistant, isClose = true, elevation = 0.dp, backListener = onClose)
                if (ready) {
                    Tasks(viewModel, document, isSelection, isEditable, onCopy, onInsert)
                } else {
                    ModelsScreen(viewModel.store) { ready = true }
                }
            }
        }
    }
}

@Composable
private fun Tasks(
    viewModel: AssistantViewModel,
    document: String,
    isSelection: Boolean,
    isEditable: Boolean,
    onCopy: (String) -> Unit,
    onInsert: (String) -> Unit
) {
    val state by viewModel.state.collectAsState()
    val focus = LocalFocusManager.current
    var question by rememberSaveable { mutableStateOf("") }
    var choosesLanguage by remember { mutableStateOf(false) }

    fun run(task: AssistantTask, argument: String = "") {
        focus.clearFocus()
        viewModel.run(task, document, argument)
    }

    fun ask() {
        if (question.isNotBlank() && !state.running) run(AssistantTask.ASK, question)
    }

    Column(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(if (isSelection) R.string.ai_about_selection else R.string.ai_about_document),
            style = MaterialTheme.typography.body2,
            color = MaterialTheme.colors.colorTextSecondary
        )
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TaskButton(R.string.ai_summarize, !state.running) { run(AssistantTask.SUMMARIZE) }
            TaskButton(R.string.ai_correct, !state.running) { run(AssistantTask.CORRECT) }
            Box {
                TaskButton(R.string.ai_translate, !state.running) { choosesLanguage = true }
                DropdownMenu(expanded = choosesLanguage, onDismissRequest = { choosesLanguage = false }) {
                    LANGUAGES.forEach { code ->
                        DropdownMenuItem(onClick = {
                            choosesLanguage = false
                            run(AssistantTask.TRANSLATE, code)
                        }) {
                            Text(Locale.forLanguageTag(code).displayLanguage.replaceFirstChar { it.titlecase() })
                        }
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = question,
                onValueChange = { question = it },
                placeholder = { Text(stringResource(R.string.ai_question_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { ask() }),
                modifier = Modifier.weight(1f)
            )
            AppTextButton(title = R.string.ai_ask, enabled = question.isNotBlank() && !state.running, onClick = ::ask)
        }
        if (state.running) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (state.parts > 1) stringResource(R.string.ai_working_part, state.part, state.parts) else stringResource(R.string.ai_working),
                    style = MaterialTheme.typography.body2,
                    modifier = Modifier.weight(1f)
                )
                AppTextButton(title = R.string.ai_stop, onClick = viewModel::stop)
            }
        }
        state.error?.let { Text(stringResource(it), color = MaterialTheme.colors.error) }
        Box(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            SelectionContainer { Text(state.text, style = MaterialTheme.typography.body1) }
        }
        if (state.text.isNotEmpty() && !state.running) {
            Text(
                stringResource(R.string.ai_check_result),
                style = MaterialTheme.typography.caption,
                color = MaterialTheme.colors.colorTextSecondary
            )
            Row {
                AppTextButton(title = R.string.ai_copy) { onCopy(state.text) }
                if (isEditable && state.task?.canInsert(isSelection) == true) {
                    AppTextButton(title = if (isSelection) R.string.ai_replace else R.string.ai_insert) { onInsert(state.text) }
                }
            }
        }
    }
}

@Composable
private fun TaskButton(title: Int, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled) { Text(stringResource(title)) }
}

private const val PANEL_HEIGHT = 0.85f
private val LANGUAGES = listOf("en", "es", "fr", "de", "it", "pt", "zh", "ja", "ko", "ru", "ar")
