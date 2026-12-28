package lib.pdftools.ui

import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.AlertDialog
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.LocalContentAlpha
import androidx.compose.material.LocalContentColor
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.RadioButton
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import lib.compose.ui.theme.colorTextSecondary
import lib.compose.ui.views.AppButton
import lib.compose.ui.views.AppDivider
import lib.compose.ui.views.AppTextButton
import lib.pdftools.PageRanges
import lib.pdftools.PdfItem
import lib.pdftools.Quality
import lib.pdftools.R

@Composable
internal fun PdfToolsScreen(
    viewModel: PdfToolsViewModel,
    onAdd: () -> Unit,
    onCreate: (count: Int) -> Unit,
    onOpen: (Uri) -> Unit,
    onSign: () -> Unit,
    onUnlock: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val items = state.items
    var protects by remember { mutableStateOf(false) }

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        // The other tools, each on its own screen
        Row {
            AppTextButton(title = R.string.pdf_sign_open, enabled = !state.working, onClick = onSign)
            AppTextButton(title = R.string.pdf_unlock_open, enabled = !state.working, onClick = onUnlock)
        }
        AppDivider()
        if (items.isEmpty()) {
            Text(
                stringResource(R.string.pdf_tools_description),
                modifier = Modifier.padding(vertical = 8.dp),
                style = MaterialTheme.typography.body2,
                color = MaterialTheme.colors.colorTextSecondary
            )
        }
        Files(state, onAdd, viewModel)
        LightTableGrid(state, viewModel, modifier = Modifier.weight(1f).fillMaxWidth())
        if (state.table.sheets.isNotEmpty()) PageActions(state, viewModel)
        if (state.working) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        state.error?.let { (message, name) -> Text(stringResource(message, name), color = MaterialTheme.colors.error) }
        val saved = state.saved
        if (saved != null && !state.working && state.error == null) SavedLine(saved, onOpen)
        if (items.isNotEmpty()) {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                QualityChoice(state, viewModel)
                AppTextButton(
                    title = if (state.isProtected) R.string.pdf_protected else R.string.pdf_protect,
                    enabled = !state.working
                ) { protects = true }
            }
        }
        val count = state.table.parts().size
        AppButton(
            modifier = Modifier.align(Alignment.CenterHorizontally),
            title = if (count > 1) pluralStringResource(R.plurals.pdf_create_several, count, count) else stringResource(R.string.pdf_create),
            enabled = state.isReady && !state.working,
            onClick = { onCreate(count) }
        )
        AppTextButton(
            modifier = Modifier.align(Alignment.CenterHorizontally),
            title = R.string.pdf_create_share,
            enabled = state.table.delivery(items) != null && !state.working,
            onClick = viewModel::share
        )
    }

    items.firstOrNull { it.id == state.asking }?.let { item ->
        PasswordDialog(item, isWorking = state.working, onPassword = { viewModel.unlock(item, it) }, onClose = viewModel::dismissPassword)
    }
    if (protects) ProtectDialog(state.isProtected, onPassword = viewModel::protect, onClose = { protects = false })
}

/** The files, each with the colour its pages have on the table: touching one chooses its pages. */
@Composable
private fun Files(state: PdfToolsState, onAdd: () -> Unit, viewModel: PdfToolsViewModel) {
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
        AppTextButton(title = R.string.pdf_add_files, enabled = !state.working, onClick = onAdd)
        state.items.forEachIndexed { index, item -> FileChip(item, colorOf(index), enabled = !state.working, viewModel) }
    }
    // What keeps a file from being used is told in words
    state.items.firstOrNull { it.lock != null }?.let { item ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${item.name}: " + stringResource(if (item.lock?.isAuthors == true) R.string.pdf_locked_author else R.string.pdf_locked),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.body2,
                color = MaterialTheme.colors.error
            )
            val title = if (item.lock?.isAuthors == true) R.string.pdf_enter_author_password else R.string.pdf_enter_password
            AppTextButton(title = title, enabled = !state.working) { viewModel.askPassword(item) }
        }
    }
}

@Composable
private fun FileChip(item: PdfItem, color: Color, enabled: Boolean, viewModel: PdfToolsViewModel) {
    Row(
        modifier = Modifier
            .padding(end = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colors.onBackground.copy(alpha = 0.08f))
            .clickable(enabled = enabled) { if (item.lock == null) viewModel.change { it.fileChosen(item.id) } else viewModel.askPassword(item) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (item.lock == null) {
            Box(modifier = Modifier.padding(start = 12.dp).size(10.dp).background(color, CircleShape))
        } else {
            Icon(painterResource(R.drawable.ic_pdf_lock), contentDescription = null, tint = MaterialTheme.colors.error, modifier = Modifier.padding(start = 8.dp).size(16.dp))
        }
        Column(modifier = Modifier.padding(horizontal = 8.dp).widthIn(max = 160.dp)) {
            Text(item.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis, style = MaterialTheme.typography.body2)
            // How many a locked one has isn't known
            if (item.lock == null) Text(
                if (item.isPicture) stringResource(R.string.pdf_picture) else pluralStringResource(R.plurals.pdf_pages, item.pageCount, item.pageCount),
                style = MaterialTheme.typography.caption,
                color = MaterialTheme.colors.colorTextSecondary
            )
        }
        IconButton(enabled = enabled, onClick = { viewModel.remove(item) }) {
            Icon(painterResource(R.drawable.ic_pdf_close), contentDescription = stringResource(R.string.pdf_remove_file, item.name), modifier = Modifier.size(18.dp))
        }
    }
}

/** What to do with the pages that are chosen, or how to choose them. */
@Composable
private fun PageActions(state: PdfToolsState, viewModel: PdfToolsViewModel) {
    val table = state.table
    val enabled = !state.working
    val hasChosen = table.chosen.isNotEmpty()
    var picks by remember { mutableStateOf(false) }

    Text(
        if (hasChosen) pluralStringResource(R.plurals.pdf_chosen, table.chosen.size, table.chosen.size) else stringResource(R.string.pdf_table_hint),
        style = MaterialTheme.typography.caption,
        color = MaterialTheme.colors.colorTextSecondary
    )
    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
        PageAction(R.drawable.ic_pdf_undo, R.string.pdf_undo, enabled && state.canUndo, viewModel::undo)
        PageAction(R.drawable.ic_pdf_turn, R.string.pdf_turn, enabled) { viewModel.change { it.turned() } }
        PageAction(R.drawable.ic_pdf_delete, R.string.pdf_take_out, enabled && hasChosen) { viewModel.change { it.withoutChosen() } }
        PageAction(R.drawable.ic_pdf_blank, R.string.pdf_blank, enabled) { viewModel.change { it.withBlank() } }
        PageAction(R.drawable.ic_pdf_cut, R.string.pdf_split, enabled && hasChosen) { viewModel.change { it.cut() } }
        PageAction(R.drawable.ic_pdf_check, if (hasChosen) R.string.pdf_choose_none else R.string.pdf_choose_pages, enabled) {
            if (hasChosen) viewModel.change { it.noneChosen() } else picks = true
        }
    }
    if (picks) PagesDialog(state.items.filter { it.lock == null && !it.isPicture }, onPages = { item, pages -> viewModel.change { it.fileChosen(item, pages) } }, onAll = { viewModel.change { it.allChosen() } }, onClose = { picks = false })
}

@Composable
private fun PageAction(icon: Int, title: Int, enabled: Boolean, onClick: () -> Unit) {
    TextButton(enabled = enabled, onClick = onClick) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(22.dp))
            Text(stringResource(title), style = MaterialTheme.typography.caption, color = LocalContentColor.current.copy(alpha = LocalContentAlpha.current))
        }
    }
}

/** Choosing pages by their numbers, for long files. */
@Composable
private fun PagesDialog(items: List<PdfItem>, onPages: (Int, Set<Int>) -> Unit, onAll: () -> Unit, onClose: () -> Unit) {
    var selected by remember { mutableStateOf(items.firstOrNull()?.id) }
    var text by rememberSaveable { mutableStateOf("") }
    val item = items.firstOrNull { it.id == selected }
    val pages = item?.let { PageRanges.parse(text, it.pageCount) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.pdf_choose_pages)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (items.size > 1) items.forEach { file ->
                    Row(modifier = Modifier.fillMaxWidth().clickable { selected = file.id }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = file.id == selected, onClick = { selected = file.id })
                        Text(file.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                    }
                }
                if (item != null) OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(if (pages != null) R.string.pdf_pages_hint else R.string.pdf_pages_wrong, item.pageCount)) },
                    isError = pages == null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            AppTextButton(title = R.string.pdf_choose_action, enabled = pages != null) {
                onPages(item!!.id, pages!!)
                onClose()
            }
        },
        dismissButton = {
            AppTextButton(title = R.string.pdf_choose_all) {
                onAll()
                onClose()
            }
        }
    )
}

@Composable
private fun SavedLine(saved: Saved, onOpen: (Uri) -> Unit) {
    val context = LocalContext.current
    val size = Formatter.formatShortFileSize(context, saved.size)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                if (saved.count > 1) pluralStringResource(R.plurals.pdf_saved_several, saved.count, saved.count, size) else stringResource(R.string.pdf_saved_size, size),
                color = MaterialTheme.colors.primary
            )
            Quality.saving(saved.before, saved.size)?.let {
                Text(stringResource(R.string.pdf_saving, Formatter.formatShortFileSize(context, saved.before), it), style = MaterialTheme.typography.caption)
            }
        }
        AppTextButton(title = R.string.pdf_open) { onOpen(saved.uri) }
    }
}

/** Each quality with what the new PDF takes with it, tried when the menu opens. */
@Composable
private fun QualityChoice(state: PdfToolsState, viewModel: PdfToolsViewModel) {
    var isOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Box {
        val size = state.sizes[state.quality]?.let { " (${Formatter.formatShortFileSize(context, it)})" }.orEmpty()
        AppTextButton(title = stringResource(R.string.pdf_quality, stringResource(state.quality.title)) + size, enabled = !state.working) {
            isOpen = true
            viewModel.measure()
        }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            val original = state.sizes[Quality.ORIGINAL]
            Quality.entries.forEach { choice ->
                DropdownMenuItem(onClick = {
                    isOpen = false
                    viewModel.setQuality(choice)
                }) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        Text(stringResource(choice.title), color = if (choice == state.quality) MaterialTheme.colors.primary else MaterialTheme.colors.onBackground)
                        Text(stringResource(choice.about), style = MaterialTheme.typography.caption, color = MaterialTheme.colors.colorTextSecondary)
                        val tried = state.sizes[choice]
                        val less = if (tried != null && original != null) Quality.saving(original, tried) else null
                        if (state.isReady) Text(
                            when {
                                tried == null -> stringResource(R.string.pdf_measuring)
                                less != null -> stringResource(R.string.pdf_size_less, Formatter.formatShortFileSize(context, tried), less)
                                else -> Formatter.formatShortFileSize(context, tried)
                            },
                            style = MaterialTheme.typography.caption,
                            color = if (less != null) MaterialTheme.colors.primary else MaterialTheme.colors.onBackground
                        )
                    }
                }
            }
        }
    }
}

/** The password the new PDF will have, twice. */
@Composable
private fun ProtectDialog(isProtected: Boolean, onPassword: (String) -> Unit, onClose: () -> Unit) {
    // Not saveable: they must not be written anywhere
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val isSame = password == again
    val canKeep = password.isNotEmpty() && isSame
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.pdf_protect)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.pdf_protect_about))
                PasswordField(password, R.string.pdf_unlock_password, isError = false, ImeAction.Next) { password = it }
                PasswordField(again, R.string.pdf_password_again, isError = !isSame && again.isNotEmpty(), ImeAction.Done) { again = it }
                if (!isSame && again.isNotEmpty()) Text(stringResource(R.string.pdf_password_other), color = MaterialTheme.colors.error)
            }
        },
        confirmButton = {
            AppTextButton(title = R.string.pdf_protect_action, enabled = canKeep) {
                onPassword(password)
                onClose()
            }
        },
        dismissButton = {
            AppTextButton(title = if (isProtected) R.string.pdf_unlock_action else R.string.pdf_sign_cancel) {
                if (isProtected) onPassword("")
                onClose()
            }
        }
    )
}

@Composable
private fun PasswordField(value: String, label: Int, isError: Boolean, action: ImeAction, onChange: (String) -> Unit) = OutlinedTextField(
    value = value,
    onValueChange = onChange,
    label = { Text(stringResource(label)) },
    singleLine = true,
    isError = isError,
    visualTransformation = PasswordVisualTransformation(),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = action),
    modifier = Modifier.fillMaxWidth()
)

@Composable
private fun PasswordDialog(item: PdfItem, isWorking: Boolean, onPassword: (String) -> Unit, onClose: () -> Unit) {
    // Not saveable: it must not be written anywhere
    var password by remember(item.id) { mutableStateOf("") }
    val canOpen = password.isNotEmpty() && !isWorking
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.pdf_enter_password)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(if (item.lock?.isAuthors == true) R.string.pdf_password_author else R.string.pdf_password_needed, item.name))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.pdf_unlock_password)) },
                    singleLine = true,
                    isError = item.lock?.isWrong == true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (canOpen) onPassword(password) }),
                    modifier = Modifier.fillMaxWidth()
                )
                if (item.lock?.isWrong == true && !isWorking) Text(stringResource(R.string.pdf_unlock_wrong), color = MaterialTheme.colors.error)
                if (isWorking) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { AppTextButton(title = R.string.pdf_open, enabled = canOpen) { onPassword(password) } },
        dismissButton = { AppTextButton(title = R.string.pdf_sign_cancel, onClick = onClose) }
    )
}

private val Quality.title
    get() = when (this) {
        Quality.ORIGINAL -> R.string.pdf_quality_original
        Quality.BALANCED -> R.string.pdf_quality_balanced
        Quality.LIGHT -> R.string.pdf_quality_light
    }

private val Quality.about
    get() = when (this) {
        Quality.ORIGINAL -> R.string.pdf_quality_original_about
        Quality.BALANCED -> R.string.pdf_quality_balanced_about
        Quality.LIGHT -> R.string.pdf_quality_light_about
    }
