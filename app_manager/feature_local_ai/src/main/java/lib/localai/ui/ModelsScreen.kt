package lib.localai.ui

import android.app.ActivityManager
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.AlertDialog
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.RadioButton
import androidx.compose.material.RadioButtonDefaults
import androidx.compose.material.Switch
import androidx.compose.material.SwitchDefaults
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import lib.compose.ui.theme.colorTextSecondary
import lib.compose.ui.views.AppDivider
import lib.compose.ui.views.AppTextButton
import lib.localai.R
import lib.localai.model.AiModel
import lib.localai.model.GpuCheck
import lib.localai.model.InstalledModel
import lib.localai.model.ModelState
import lib.localai.model.ModelStore
import lib.localai.model.PhoneMemory
import lib.localai.model.Place
import lib.localai.model.SharedModels

/** The models to download, load, choose and delete, and what runs them. [onImport]: picks a file. */
@Composable
internal fun ModelsScreen(viewModel: ModelsViewModel, onImport: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsState()
    val scroll = rememberScrollState()
    // What comes out of the GPU's switch is below it, at the end of the screen
    var followsGpu by remember { mutableStateOf(false) }
    LaunchedEffect(followsGpu, scroll.maxValue) { if (followsGpu) scroll.scrollTo(scroll.maxValue) }

    // The models may have changed meanwhile: in another app, or with the permission in Android's settings
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    fun followGpu(change: () -> Unit) {
        followsGpu = true
        change()
    }

    Column(modifier = modifier.verticalScroll(scroll).padding(vertical = 8.dp)) {
        Text(
            text = stringResource(R.string.ai_models_description),
            style = MaterialTheme.typography.body2,
            color = MaterialTheme.colors.colorTextSecondary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        val memory = rememberMemory()
        MemoryItem(memory)
        AppDivider()
        val installed = state.installed.orEmpty()
        // Those that only this app uses are for phones with less memory, unless they are there already
        val offered = remember(memory.gigabytes, installed) {
            AiModel.entries.reversed().filter { model ->
                if (model.isShared) viewModel.store.hasEngine && memory.fit(model.memoryGb, model.size) != PhoneMemory.Fit.TOO_LARGE
                else !viewModel.store.hasEngine || memory.gigabytes < AiModel.GEMMA_E2B.memoryGb || installed.any { it.offered == model }
            }
        }
        val best = remember(memory, offered) { offered[memory.best(offered.map { it.memoryGb to it.size })] }
        if (viewModel.store.hasEngine && SharedModels.isPossible && !state.canShare) {
            ShareItem()
            AppDivider()
        }
        offered.forEach { model ->
            key(model) {
                OfferedModel(
                    fit = memory.fit(model.memoryGb, model.size),
                    isBest = model == best,
                    store = viewModel.store,
                    model = model,
                    isActive = state.active?.offered == model,
                    onChoose = { state.installed?.firstOrNull { it.offered == model }?.let(viewModel::choose) },
                    onChanged = viewModel::refresh,
                    place = { state.installed?.firstOrNull { it.offered == model }?.let { PlaceItem(it, state, viewModel::share) } },
                    isShared = state.places[model.name].let { it == Place.SHARED || it == Place.TWICE }
                )
                AppDivider()
            }
        }
        state.installed.orEmpty().filter { it.offered == null }.forEach { model ->
            key(model.id) { OwnModel(model, state, viewModel::share, { viewModel.choose(model) }, { viewModel.delete(model) }) }
            AppDivider()
        }
        ImportItem(state, onImport, viewModel::cancelImport)
        AppDivider()
        GpuItem(state, onUse = { followGpu { viewModel.useGpu(it) } }, onTryAgain = { followGpu { viewModel.tryGpu(again = true) } })
    }
}

@Composable
private fun OfferedModel(
    fit: PhoneMemory.Fit,
    isBest: Boolean,
    store: ModelStore,
    model: AiModel,
    isActive: Boolean,
    onChoose: () -> Unit,
    onChanged: () -> Unit,
    place: @Composable () -> Unit,
    isShared: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<ModelState?>(null) }
    var error by remember { mutableStateOf<Int?>(null) }
    var question by remember { mutableStateOf<Question?>(null) }
    // Counts what was done here, to read the state again
    var changes by remember { mutableIntStateOf(0) }
    var isBroken by remember { mutableStateOf(false) }

    // It also becomes active if its file is loaded instead of downloaded
    LaunchedEffect(changes, isActive, isShared) {
        while (true) {
            val before = state
            state = store.state(model)
            isBroken = store.isBroken(model)
            if (before is ModelState.Downloading && state == ModelState.Missing) error = R.string.ai_download_failed
            if (state == ModelState.Downloaded) {
                if (!store.finish(model)) error = R.string.ai_download_damaged
                state = store.state(model)
            }
            if (state == ModelState.Ready && !isActive && before != ModelState.Ready) onChanged()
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
            onChanged()
        }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ModelTitle(name(model), isActive, onChoose.takeIf { state == ModelState.Ready })
        Text(
            stringResource(
                when (model) {
                    AiModel.LIGHT -> R.string.ai_model_light_info
                    AiModel.STANDARD -> R.string.ai_model_standard_info
                    AiModel.GEMMA_E2B -> R.string.ai_model_e2b_info
                    AiModel.GEMMA_E4B -> R.string.ai_model_e4b_info
                }
            ) + "\n" +
                stringResource(if (model.isShared) R.string.ai_model_needs_once else R.string.ai_model_needs, Formatter.formatShortFileSize(context, model.size), model.memoryGb),
            style = MaterialTheme.typography.body2,
            color = MaterialTheme.colors.colorTextSecondary
        )
        FitText(fit, isBest)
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
            ModelState.Ready -> {
                ReadyText(isActive)
                place()
            }
            else -> if (isBroken) ErrorText(R.string.ai_model_broken)
        }
        error?.let { ErrorText(it) }
        when (state) {
            ModelState.Missing -> if (isBroken) {
                AppTextButton(title = R.string.ai_delete, textColor = MaterialTheme.colors.error) { question = Question.DELETE }
            } else AppTextButton(title = R.string.ai_download) {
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
        QuestionDialog(
            text = if (metered) stringResource(R.string.ai_metered_question, Formatter.formatShortFileSize(context, model.size))
            else stringResource(if (isShared || isBroken) R.string.ai_delete_shared_question else R.string.ai_delete_question),
            confirm = if (metered) R.string.ai_download else R.string.ai_delete,
            onConfirm = { if (metered) download(overMetered = true) else delete() },
            onClose = { question = null }
        )
    }
}

// How full the phone's memory is, read again now and then: what it has free changes with every app
@Composable
private fun rememberMemory(): PhoneMemory {
    val context = LocalContext.current
    fun read() = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        .let { PhoneMemory(it.totalMem, it.availMem) }
    val memory by produceState(remember { read() }) {
        while (true) {
            delay(MEMORY_MS)
            value = read()
        }
    }
    return memory
}

@Composable
private fun MemoryItem(memory: PhoneMemory) {
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.ai_memory, memory.gigabytes, Formatter.formatShortFileSize(LocalContext.current, memory.freeBytes)),
            style = MaterialTheme.typography.body2
        )
        LinearProgressIndicator(progress = memory.used, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun FitText(fit: PhoneMemory.Fit, isBest: Boolean) = Text(
    stringResource(
        when {
            isBest && fit == PhoneMemory.Fit.GOOD -> R.string.ai_memory_best
            fit == PhoneMemory.Fit.GOOD -> R.string.ai_memory_good
            fit == PhoneMemory.Fit.TIGHT -> R.string.ai_memory_tight
            else -> R.string.ai_memory_too_large
        }
    ),
    style = MaterialTheme.typography.body2,
    color = if (fit == PhoneMemory.Fit.GOOD) MaterialTheme.colors.primary else MaterialTheme.colors.error
)

@Composable
private fun OwnModel(
    model: InstalledModel, state: ModelsState, onShare: (InstalledModel) -> Unit, onChoose: () -> Unit, onDelete: () -> Unit
) {
    val isActive = state.active == model
    var asks by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ModelTitle(model.name, isActive, onChoose)
        Text(
            stringResource(
                R.string.ai_own_model_info,
                Formatter.formatShortFileSize(LocalContext.current, model.file.length()), model.maxTokens / TOKENS_PER_WORD / 100 * 100
            ),
            style = MaterialTheme.typography.body2,
            color = MaterialTheme.colors.colorTextSecondary
        )
        ReadyText(isActive)
        PlaceItem(model, state, onShare)
        AppTextButton(title = R.string.ai_delete, textColor = MaterialTheme.colors.error) { asks = true }
    }
    if (asks) QuestionDialog(stringResource(if (model.isShared) R.string.ai_delete_shared_question else R.string.ai_delete_own_question), R.string.ai_delete, onDelete) { asks = false }
}

/** A model for all AI apps of the phone, instead of one in each. */
@Composable
private fun ShareItem() {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.ai_share_title), style = MaterialTheme.typography.subtitle1)
        Text(
            stringResource(R.string.ai_share_description, SharedModels.FOLDER),
            style = MaterialTheme.typography.body2, color = MaterialTheme.colors.colorTextSecondary
        )
        AppTextButton(title = R.string.ai_share_allow) {
            SharedModels.permissionScreens(context).any { screen -> runCatching { context.startActivity(screen) }.isSuccess }
        }
    }
}

/** Where the model is, and how there is only one of it. */
@Composable
private fun PlaceItem(model: InstalledModel, state: ModelsState, onShare: (InstalledModel) -> Unit) {
    if (!model.isGguf || !state.canShare) return
    val place = state.places[model.id] ?: return
    val sharing = state.sharing
    val text = when (place) {
        Place.SHARED -> R.string.ai_place_shared
        Place.TWICE -> R.string.ai_place_twice
        Place.OWN -> R.string.ai_place_own
    }
    Text(stringResource(text, SharedModels.FOLDER), style = MaterialTheme.typography.body2, color = MaterialTheme.colors.colorTextSecondary)
    if (place == Place.SHARED) return
    if (sharing != null) {
        LinearProgressIndicator(progress = sharing, modifier = Modifier.fillMaxWidth())
        return
    }
    state.shareError?.let { ErrorText(it) }
    AppTextButton(title = if (place == Place.TWICE) R.string.ai_place_delete_copy else R.string.ai_place_share) { onShare(model) }
}

@Composable
private fun ImportItem(state: ModelsState, onImport: () -> Unit, onCancel: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.ai_own_model), style = MaterialTheme.typography.subtitle1)
        Text(stringResource(R.string.ai_own_model_description), style = MaterialTheme.typography.body2, color = MaterialTheme.colors.colorTextSecondary)
        state.importError?.let { ErrorText(it) }
        if (state.importing) {
            val progress = state.progress
            if (progress == null) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            else LinearProgressIndicator(progress = progress, modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.ai_importing), style = MaterialTheme.typography.body2)
            AppTextButton(title = R.string.ai_cancel, onClick = onCancel)
        } else {
            AppTextButton(title = R.string.ai_import, onClick = onImport)
        }
    }
}

@Composable
private fun GpuItem(state: ModelsState, onUse: (Boolean) -> Unit, onTryAgain: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(state.gpu, role = Role.Switch, onValueChange = onUse)
        ) {
            Text(stringResource(R.string.ai_gpu), style = MaterialTheme.typography.subtitle1, modifier = Modifier.weight(1f))
            Switch(checked = state.gpu, onCheckedChange = null, colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colors.primary))
        }
        Text(stringResource(R.string.ai_gpu_description), style = MaterialTheme.typography.body2, color = MaterialTheme.colors.colorTextSecondary)
        val check = state.check
        when {
            !state.gpu || state.active == null -> Unit
            state.isTrying -> {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.ai_gpu_trying), style = MaterialTheme.typography.body2)
            }
            check is GpuCheck.Works -> Text(gpuResult(check), style = MaterialTheme.typography.body2, color = MaterialTheme.colors.primary)
            check == GpuCheck.Failed -> {
                Text(stringResource(R.string.ai_gpu_failed), style = MaterialTheme.typography.body2, color = MaterialTheme.colors.colorTextSecondary)
                AppTextButton(title = R.string.ai_try_again, onClick = onTryAgain)
            }
        }
    }
}

@Composable
private fun gpuResult(check: GpuCheck.Works): String {
    val cpuMs = check.cpuMs ?: return stringResource(R.string.ai_gpu_works)
    return stringResource(if (check.isWorthIt) R.string.ai_gpu_faster else R.string.ai_gpu_slower, check.gpuMs / 1000f, cpuMs / 1000f)
}

// Can be chosen with [onChoose], if it's there
@Composable
private fun ModelTitle(name: String, isActive: Boolean, onChoose: (() -> Unit)?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = if (onChoose == null) Modifier else {
            Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(isActive, role = Role.RadioButton, onClick = onChoose)
        }
    ) {
        if (onChoose != null) {
            RadioButton(selected = isActive, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colors.primary))
        }
        Text(name, style = MaterialTheme.typography.subtitle1)
    }
}

@Composable
private fun ReadyText(isActive: Boolean) = Text(
    stringResource(if (isActive) R.string.ai_model_in_use else R.string.ai_model_ready),
    color = MaterialTheme.colors.primary,
    style = MaterialTheme.typography.body2
)

@Composable
private fun ErrorText(error: Int) = Text(stringResource(error), color = MaterialTheme.colors.error, style = MaterialTheme.typography.body2)

@Composable
private fun QuestionDialog(text: String, confirm: Int, onConfirm: () -> Unit, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    text = { Text(text) },
    confirmButton = {
        AppTextButton(title = confirm) {
            onClose()
            onConfirm()
        }
    },
    dismissButton = { AppTextButton(title = R.string.ai_cancel, onClick = onClose) }
)

@Composable
internal fun name(model: InstalledModel): String = model.offered?.let { name(it) } ?: model.name

@Composable
private fun name(model: AiModel) = model.title ?: stringResource(if (model == AiModel.LIGHT) R.string.ai_model_light else R.string.ai_model_standard)

private enum class Question { METERED, DELETE }

private const val POLL_MS = 1000L
private const val MEMORY_MS = 3000L
// With room for the answer
private const val TOKENS_PER_WORD = 2
