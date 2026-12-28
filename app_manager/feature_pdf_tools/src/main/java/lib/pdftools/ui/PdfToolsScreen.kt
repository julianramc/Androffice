package lib.pdftools.ui

import android.graphics.Bitmap
import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.AlertDialog
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import lib.compose.ui.theme.colorTextSecondary
import lib.compose.ui.views.AppButton
import lib.compose.ui.views.AppDivider
import lib.compose.ui.views.AppTextButton
import lib.pdftools.PdfItem
import lib.pdftools.Quality
import lib.pdftools.R
import lib.pdftools.delivery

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
                Item(item, isFirst = index == 0, isLast = index == items.lastIndex, enabled = !state.working, viewModel)
                AppDivider()
            }
        }
        if (state.working) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        state.error?.let { (message, name) -> Text(stringResource(message, name), color = MaterialTheme.colors.error) }
        val saved = state.saved
        if (saved != null && !state.working && state.error == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val size = Formatter.formatShortFileSize(LocalContext.current, state.savedSize)
                Text(stringResource(R.string.pdf_saved_size, size), modifier = Modifier.weight(1f), color = MaterialTheme.colors.primary)
                AppTextButton(title = R.string.pdf_open) { onOpen(saved) }
            }
        }
        if (items.isNotEmpty()) QualityChoice(state.quality, enabled = !state.working, viewModel::setQuality)
        AppButton(
            modifier = Modifier.align(Alignment.CenterHorizontally),
            titleResId = R.string.pdf_create,
            enabled = items.isNotEmpty() && items.all { it.isValid } && !state.working,
            onClick = onCreate
        )
        AppTextButton(
            modifier = Modifier.align(Alignment.CenterHorizontally),
            title = R.string.pdf_create_share,
            enabled = items.delivery() != null && !state.working,
            onClick = viewModel::share
        )
    }

    items.firstOrNull { it.id == state.asking }?.let { item ->
        PasswordDialog(item, isWorking = state.working, onPassword = { viewModel.unlock(item, it) }, onClose = viewModel::dismissPassword)
    }
}

@Composable
private fun Item(item: PdfItem, isFirst: Boolean, isLast: Boolean, enabled: Boolean, viewModel: PdfToolsViewModel) {
    var showsPages by rememberSaveable { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumbnail(item, item.chosen?.firstOrNull() ?: 1, viewModel.thumbnails)
            Column(modifier = Modifier.weight(1f)) {
                Text(item.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                Text(
                    when {
                        item.lock?.isAuthors == true -> stringResource(R.string.pdf_locked_author)
                        item.lock != null -> stringResource(R.string.pdf_locked)
                        item.isPicture -> stringResource(R.string.pdf_picture)
                        else -> pluralStringResource(R.plurals.pdf_pages, item.pageCount, item.pageCount)
                    },
                    style = MaterialTheme.typography.body2,
                    color = if (item.lock == null) MaterialTheme.colors.colorTextSecondary else MaterialTheme.colors.error
                )
            }
        }
        if (item.lock != null) {
            val title = if (item.lock.isAuthors) R.string.pdf_enter_author_password else R.string.pdf_enter_password
            AppTextButton(title = title, enabled = enabled) { viewModel.askPassword(item) }
        }
        if (item.pageCount > 1) {
            OutlinedTextField(
                value = item.pages,
                onValueChange = { viewModel.setPages(item, it) },
                label = { Text(stringResource(if (item.isValid) R.string.pdf_pages_hint else R.string.pdf_pages_wrong, item.pageCount)) },
                isError = !item.isValid,
                enabled = enabled,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            AppTextButton(title = if (showsPages) R.string.pdf_hide_pages else R.string.pdf_show_pages) { showsPages = !showsPages }
            if (showsPages) Pages(item, enabled, viewModel)
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            if (!isFirst) AppTextButton(title = R.string.pdf_move_up, enabled = enabled) { viewModel.move(item, -1) }
            if (!isLast) AppTextButton(title = R.string.pdf_move_down, enabled = enabled) { viewModel.move(item, 1) }
            if (item.lock == null) AppTextButton(title = R.string.pdf_turn, enabled = enabled) { viewModel.turn(item) }
            AppTextButton(title = R.string.pdf_remove, enabled = enabled, textColor = MaterialTheme.colors.error) { viewModel.remove(item) }
        }
    }
}

/** Each page, to leave it out or turn it. */
@Composable
private fun Pages(item: PdfItem, enabled: Boolean, viewModel: PdfToolsViewModel) {
    Text(stringResource(R.string.pdf_pages_tap), style = MaterialTheme.typography.caption, color = MaterialTheme.colors.colorTextSecondary)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(item.pageCount, key = { it }) { index ->
            val page = index + 1
            val isIn = item.chosen?.contains(page) != false
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Thumbnail(
                    item, page, viewModel.thumbnails,
                    modifier = Modifier.clickable(enabled = enabled) { viewModel.toggle(item, page) },
                    isIn = isIn,
                    description = stringResource(if (isIn) R.string.pdf_page_in else R.string.pdf_page_out, page)
                )
                Text(
                    page.toString(),
                    style = MaterialTheme.typography.caption,
                    textDecoration = if (isIn) null else TextDecoration.LineThrough
                )
                AppTextButton(title = R.string.pdf_turn, enabled = enabled && isIn) { viewModel.turn(item, page) }
            }
        }
    }
}

@Composable
private fun Thumbnail(
    item: PdfItem,
    page: Int,
    thumbnails: Thumbnails,
    modifier: Modifier = Modifier,
    isIn: Boolean = true,
    description: String? = null
) {
    val picture by produceState<Bitmap?>(null, item.id, page, item.lock) { value = thumbnails.of(item, page) }
    Box(modifier = modifier.size(72.dp).background(MaterialTheme.colors.onBackground.copy(alpha = 0.08f)).semantics { description?.let { contentDescription = it } }) {
        picture?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = null,
                alpha = if (isIn) 1f else 0.25f,
                modifier = Modifier.fillMaxSize().padding(4.dp).rotate(item.turn(page).toFloat())
            )
        }
    }
}

@Composable
private fun QualityChoice(quality: Quality, enabled: Boolean, onChoose: (Quality) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        AppTextButton(title = stringResource(R.string.pdf_quality, stringResource(quality.title)), enabled = enabled) { isOpen = true }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            Quality.entries.forEach { choice ->
                DropdownMenuItem(onClick = {
                    isOpen = false
                    onChoose(choice)
                }) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        Text(stringResource(choice.title), color = if (choice == quality) MaterialTheme.colors.primary else MaterialTheme.colors.onBackground)
                        Text(stringResource(choice.about), style = MaterialTheme.typography.caption, color = MaterialTheme.colors.colorTextSecondary)
                    }
                }
            }
        }
    }
}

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
