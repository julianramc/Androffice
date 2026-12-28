package lib.localai.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import lib.compose.ui.theme.colorTextSecondary
import lib.compose.ui.views.AppTextButton
import lib.compose.ui.views.AppTopBar
import lib.localai.R
import lib.localai.model.AssistantError
import lib.localai.model.Engine
import lib.localai.model.InstalledModel
import lib.localai.text.AssistantTask
import lib.localai.text.DocumentKind
import lib.localai.text.Markdown
import java.util.Locale

@Composable
internal fun AssistantPanel(
    viewModel: AssistantViewModel,
    models: ModelsViewModel,
    document: String,
    kind: DocumentKind,
    isSelection: Boolean,
    isEditable: Boolean,
    onImport: () -> Unit,
    onCopy: (String) -> Unit,
    onInsert: (String) -> Unit,
    onClose: () -> Unit
) {
    val modelsState by models.state.collectAsState()
    var choosesModel by rememberSaveable { mutableStateOf(false) }
    val active = modelsState.active
    // Nothing for the moment it takes to look for the models
    val isLooking = modelsState.installed == null

    fun showModels() {
        viewModel.release()
        // The GPU may have failed since
        models.refresh()
        choosesModel = true
    }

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
                if (choosesModel && active != null) {
                    AppTopBar(title = R.string.ai_title, elevation = 0.dp) { choosesModel = false }
                } else {
                    AppTopBar(title = R.string.ai_assistant, isClose = true, elevation = 0.dp, actions = { LocalBadge() }, backListener = onClose)
                }
                when {
                    isLooking -> Unit
                    active == null || choosesModel -> ModelsScreen(models, onImport)
                    else -> Tasks(viewModel, active, document, kind, isSelection, isEditable, ::showModels, onCopy, onInsert)
                }
            }
        }
    }
}

@Composable
private fun Tasks(
    viewModel: AssistantViewModel,
    model: InstalledModel,
    document: String,
    kind: DocumentKind,
    isSelection: Boolean,
    isEditable: Boolean,
    onShowModels: () -> Unit,
    onCopy: (String) -> Unit,
    onInsert: (String) -> Unit
) {
    val state by viewModel.state.collectAsState()
    val focus = LocalFocusManager.current
    var question by rememberSaveable { mutableStateOf("") }
    var choosesLanguage by remember { mutableStateOf(false) }
    // The changes of a correction that the user doesn't want, by their number
    var leftOut by remember(state.revision) { mutableStateOf(emptySet<Int>()) }

    fun run(task: AssistantTask, argument: String = "") {
        focus.clearFocus()
        viewModel.run(task, document, argument)
    }

    fun ask() {
        if (question.isNotBlank() && !state.running) run(AssistantTask.ASK, question)
    }

    Column(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (isSelection) R.string.ai_about_selection else R.string.ai_about_document),
                style = MaterialTheme.typography.body2,
                color = MaterialTheme.colors.colorTextSecondary,
                modifier = Modifier.weight(1f)
            )
            AppTextButton(title = stringResource(R.string.ai_model_button, name(model)), onClick = onShowModels)
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistantTask.of(kind).forEach { task ->
                Box {
                    TaskChip(task, isChosen = state.task == task, enabled = !state.running) { if (task == AssistantTask.TRANSLATE) choosesLanguage = true else run(task) }
                    if (task == AssistantTask.TRANSLATE) DropdownMenu(expanded = choosesLanguage, onDismissRequest = { choosesLanguage = false }) {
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
                    when {
                        state.phase == Phase.TRYING_GPU -> stringResource(R.string.ai_gpu_trying)
                        state.phase == Phase.LOADING -> stringResource(R.string.ai_loading)
                        state.parts > 1 -> stringResource(R.string.ai_working_part, state.part, state.parts)
                        else -> stringResource(R.string.ai_working)
                    },
                    style = MaterialTheme.typography.body2,
                    modifier = Modifier.weight(1f)
                )
                AppTextButton(title = R.string.ai_stop, onClick = viewModel::stop)
            }
        }
        state.error?.let { error ->
            Text(stringResource(message(error)), color = MaterialTheme.colors.error)
            if (error in OF_THE_MODEL) {
                AppTextButton(title = R.string.ai_see_models, onClick = onShowModels)
            }
        }
        val revision = state.revision
        val scroll = rememberScrollState()
        // What is being written stays in sight, unless one scrolled up to read
        LaunchedEffect(state.text) {
            if (state.running && scroll.maxValue - scroll.value < FOLLOWED_PIXELS) scroll.scrollTo(scroll.maxValue)
        }
        Column(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            state.question?.let { Asked(it) }
            when {
                revision != null -> RevisionView(revision, leftOut::contains) { leftOut = if (it in leftOut) leftOut - it else leftOut + it }
                state.task == AssistantTask.TRANSLATE && state.done != null -> SelectionContainer { BeforeAndAfter(document, state.text) }
                state.task?.hasMarks == true -> SelectionContainer { MarkdownView(state.text, isGrowing = state.running, onCopy) }
                else -> SelectionContainer { Text(state.text, style = MaterialTheme.typography.body1) }
            }
        }
        if (state.text.isNotEmpty() && !state.running) {
            val result = revision?.result { it !in leftOut } ?: if (state.task?.hasMarks == true) Markdown.withoutMarks(state.text) else state.text
            val done = state.done?.let {
                stringResource(if (it.engine == Engine.GPU) R.string.ai_done_gpu else R.string.ai_done_processor, it.ms / 1000f)
            }
            Text(
                listOfNotNull(stringResource(R.string.ai_check_result), done).joinToString(" "),
                style = MaterialTheme.typography.caption,
                color = MaterialTheme.colors.colorTextSecondary
            )
            Row {
                AppTextButton(title = R.string.ai_copy) { onCopy(result) }
                if (isEditable && state.canInsert(isSelection)) {
                    AppTextButton(title = if (isSelection) R.string.ai_replace else R.string.ai_insert, enabled = revision == null || result != document) {
                        onInsert(result)
                    }
                }
            }
        }
    }
}

private fun message(error: AssistantError) = when (error) {
    AssistantError.MEMORY -> R.string.ai_error_memory
    AssistantError.NO_ROOM -> R.string.ai_error_room
    AssistantError.MODEL_MISSING -> R.string.ai_error_missing
    AssistantError.MODEL_DAMAGED -> R.string.ai_error_damaged
    AssistantError.NO_TEXT -> R.string.ai_error_no_text
    AssistantError.CLOSED -> R.string.ai_error_closed
    AssistantError.OTHER -> R.string.ai_error
}

/** Says that nothing leaves the device: the panel has no Internet to use. */
@Composable
private fun LocalBadge() {
    val color = if (MaterialTheme.colors.isLight) LOCAL else LOCAL_DARK
    Row(
        modifier = Modifier.padding(end = 12.dp).background(color.copy(alpha = 0.14f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(R.drawable.ic_ai_local), contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Text(stringResource(R.string.ai_local), color = color, style = MaterialTheme.typography.caption.copy(fontWeight = FontWeight.Bold))
    }
}

@Composable
private fun TaskChip(task: AssistantTask, isChosen: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val color = MaterialTheme.colors.primary
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = if (isChosen) 0.22f else 0.10f))
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled || isChosen) 1f else 0.5f)
            .heightIn(min = 40.dp)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isChosen) Icon(painterResource(R.drawable.ic_ai_done), contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Text(stringResource(task.title), color = color, style = MaterialTheme.typography.body2.copy(fontWeight = FontWeight.Medium), maxLines = 1)
    }
}

/** The question, as one's own message. */
@Composable
private fun Asked(question: String) = Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
    Text(
        question,
        style = MaterialTheme.typography.body1,
        color = MaterialTheme.colors.onPrimary,
        modifier = Modifier
            .padding(start = 48.dp)
            .background(MaterialTheme.colors.primary, RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    )
}

private val AssistantTask.title
    get() = when (this) {
        AssistantTask.SUMMARIZE -> R.string.ai_summarize
        AssistantTask.ASK -> R.string.ai_ask
        AssistantTask.CORRECT -> R.string.ai_correct
        AssistantTask.TRANSLATE -> R.string.ai_translate
        AssistantTask.FACTS -> R.string.ai_facts
        AssistantTask.EXPLAIN -> R.string.ai_explain
        AssistantTask.INSIGHTS -> R.string.ai_insights
        AssistantTask.QUESTIONS -> R.string.ai_questions
    }

private val LOCAL = Color(0xFF0B7A4B)
private val LOCAL_DARK = Color(0xFF4FD39B)
private const val FOLLOWED_PIXELS = 400
private const val PANEL_HEIGHT = 0.85f
// Another one, or the same one again, may help
private val OF_THE_MODEL =
    setOf(AssistantError.MODEL_DAMAGED, AssistantError.MODEL_MISSING, AssistantError.MEMORY, AssistantError.CLOSED)
private val LANGUAGES = listOf("en", "es", "fr", "de", "it", "pt", "zh", "ja", "ko", "ru", "ar")
