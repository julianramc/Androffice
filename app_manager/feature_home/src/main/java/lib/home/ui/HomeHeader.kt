package lib.home.ui

import android.text.format.DateUtils
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lib.compose.ui.theme.Accent
import lib.compose.ui.theme.colorTextSecondary
import lib.home.DocumentKind
import lib.home.LabelColor
import lib.home.PinnedFolders
import lib.home.R
import lib.home.Template
import lib.toolkit.base.managers.covers.Cover
import kotlin.math.roundToInt

/** A document to go on with; [page] of [pages] is where it was left, 0 where that's not known. */
data class WorkItem(
    val address: String,
    val name: String,
    val openedAt: Long,
    val page: Int = 0,
    val pages: Int = 0,
    val coverAt: Long = 0,
    val isPinned: Boolean = false,
    /** Whether the phone's home screen can have an icon of it. */
    val canBeIcon: Boolean = false,
    val label: LabelColor? = null
)

data class HomeState(
    val documents: List<WorkItem> = emptyList(),
    val folders: List<PinnedFolders.Folder> = emptyList(),
    /** Whether documents are listed below the header. */
    val hasRecent: Boolean = false,
    /** The labels of the documents that were opened, and the one whose documents are shown (null for any). */
    val labels: List<LabelColor> = emptyList(),
    val label: LabelColor? = null
)

enum class HomeAction {
    DOCUMENT,
    SPREADSHEET,
    PRESENTATION,
    AI_ASSISTANT,
    SCAN,
    PDF_TOOLS,
    SEARCH_ALL,
    VOICE_NOTE,
    OPEN
}

interface HomeListener {
    fun onDocument(document: WorkItem)
    fun onPin(document: WorkItem, pinned: Boolean)
    fun onIcon(document: WorkItem)
    fun onAction(action: HomeAction)
    fun onTemplate(template: Template)
    fun onTemplates()
    fun onFolder(folder: PinnedFolders.Folder)
    fun onPinFolder()
    fun onUnpin(folder: PinnedFolders.Folder)
    fun onVault()
    fun onPutInVault(document: WorkItem)
    fun onLabel(document: WorkItem, label: LabelColor?)
    /** Only the documents with the label from now on; with any for null. */
    fun onShowLabel(label: LabelColor?)
}

/** The first screen above its list: what to go on with, new documents and tools, and the pinned folders. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun HomeHeader(state: HomeState, listener: HomeListener) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).semantics { testTagsAsResourceId = true }) {
        if (state.documents.isNotEmpty()) {
            Title(R.string.home_continue)
            if (state.labels.isNotEmpty()) LabelRow(
                state.labels, state.label, R.string.home_label_all, Modifier.padding(start = 10.dp, end = 10.dp, bottom = 6.dp), listener::onShowLabel
            )
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(state.documents, key = { it.address }) { DocumentCard(it, listener) }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 28.dp, bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                FirstDocumentsPicture()
                Text(
                    text = stringResource(R.string.home_empty),
                    style = MaterialTheme.typography.body1,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colors.onBackground
                )
            }
        }
        Title(R.string.home_new)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HomeAction.entries.forEach { action -> ActionTile(action) { listener.onAction(action) } }
        }
        Title(R.string.home_templates, R.string.home_templates_all, listener::onTemplates)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(FIRST_TEMPLATES, key = { it.name }) { template -> TemplateCard(template, Modifier.width(116.dp)) { listener.onTemplate(template) } }
        }
        Title(R.string.home_folders)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.folders, key = { it.uri }) { folder ->
                FolderChip(folder, onOpen = { listener.onFolder(folder) }, onUnpin = { listener.onUnpin(folder) })
            }
            item { PinChip(listener::onPinFolder) }
            item { Chip(R.drawable.ic_home_lock, stringResource(R.string.vault_title), Modifier.clickable(role = Role.Button, onClick = listener::onVault)) }
        }
        if (state.folders.isEmpty()) {
            Text(
                text = stringResource(R.string.home_pin_hint),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.caption,
                color = MaterialTheme.colors.colorTextSecondary
            )
        }
        if (state.hasRecent) Title(R.string.home_recent)
    }
}

// One of each kind and the most used
private val FIRST_TEMPLATES =
    listOf(Template.RESUME, Template.BUDGET, Template.PITCH, Template.INVOICE, Template.LETTER, Template.SCHEDULE, Template.REPORT, Template.LOADS)

@Composable
private fun Title(text: Int, action: Int? = null, onAction: () -> Unit = {}) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(
        text = stringResource(text),
        modifier = Modifier.weight(1f).padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 10.dp).semantics { heading() },
        fontSize = 16.sp,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colors.onBackground
    )
    if (action != null) Text(
        text = stringResource(action),
        modifier = Modifier
            .padding(top = 10.dp, end = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onAction)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        fontSize = 14.sp,
        color = MaterialTheme.colors.primary
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocumentCard(document: WorkItem, listener: HomeListener) {
    var isMenuShown by remember { mutableStateOf(false) }
    val kind = DocumentKind.of(document.name)
    val progress = Cover.progress(document.page, document.pages)
    val hasPlace = progress > 0
    val place = when {
        !hasPlace -> ago(document.openedAt)
        document.pages > 0 -> stringResource(R.string.home_page_of, document.page, document.pages)
        else -> stringResource(R.string.home_read_part, (progress * 100).roundToInt())
    }
    Column(
        modifier = Modifier
            .width(132.dp)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                role = Role.Button, onLongClickLabel = stringResource(R.string.home_more), onLongClick = { isMenuShown = true }, onClick = { listener.onDocument(document) }
            )
    ) {
        Box {
            DocumentCover(
                address = document.address,
                name = document.name,
                kind = kind,
                version = document.coverAt,
                modifier = Modifier.width(132.dp).height(168.dp)
            )
            if (document.isPinned) Icon(
                painter = painterResource(R.drawable.ic_home_pin),
                contentDescription = stringResource(R.string.home_document_pinned),
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(12.dp)).background(kind.color()).padding(4.dp).size(16.dp),
                tint = Color.White
            )
            LabelDot(document.label, Modifier.align(Alignment.TopStart).padding(8.dp))
        }
        DocumentMenu(document, listener, isMenuShown) { isMenuShown = false }
        // Kept also where there is none, so that the cards' names are level
        LinearProgressIndicator(
            progress = progress,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(3.dp).clip(RoundedCornerShape(2.dp)),
            color = kind.color(),
            backgroundColor = if (hasPlace) kind.color().copy(alpha = 0.18f) else Color.Transparent
        )
        Text(
            text = document.name.substringBeforeLast('.').ifEmpty { document.name },
            modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 6.dp),
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colors.onBackground
        )
        Text(
            text = place,
            modifier = Modifier.padding(start = 2.dp, end = 2.dp, bottom = 4.dp),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colors.colorTextSecondary
        )
    }
}

@Composable
private fun DocumentMenu(document: WorkItem, listener: HomeListener, isShown: Boolean, onClose: () -> Unit) {
    DropdownMenu(expanded = isShown, onDismissRequest = onClose) {
        LabelRow(LabelColor.entries, document.label, R.string.home_label_none, Modifier.padding(horizontal = 6.dp)) {
            onClose()
            listener.onLabel(document, it)
        }
        DropdownMenuItem(onClick = {
            onClose()
            listener.onPin(document, !document.isPinned)
        }) { Text(stringResource(if (document.isPinned) R.string.home_document_unpin else R.string.home_document_pin)) }
        if (document.canBeIcon) DropdownMenuItem(onClick = {
            onClose()
            listener.onIcon(document)
        }) { Text(stringResource(R.string.home_document_icon)) }
        DropdownMenuItem(onClick = {
            onClose()
            listener.onPutInVault(document)
        }) { Text(stringResource(R.string.vault_put_this)) }
    }
}

@Composable
private fun ActionTile(action: HomeAction, onClick: () -> Unit) {
    val (text, icon, accent) = when (action) {
        HomeAction.DOCUMENT -> Triple(R.string.home_document, R.drawable.ic_home_docs, Accent.DOCS)
        HomeAction.SPREADSHEET -> Triple(R.string.home_spreadsheet, R.drawable.ic_home_cells, Accent.CELLS)
        HomeAction.PRESENTATION -> Triple(R.string.home_presentation, R.drawable.ic_home_slides, Accent.SLIDES)
        HomeAction.AI_ASSISTANT -> Triple(R.string.home_ai_assistant, R.drawable.ic_action_ai, Accent.ASSISTANT)
        HomeAction.SCAN -> Triple(R.string.home_scan, R.drawable.ic_home_scan, Accent.PDF)
        HomeAction.PDF_TOOLS -> Triple(R.string.home_pdf_tools, R.drawable.ic_home_pdf, Accent.PDF)
        HomeAction.SEARCH_ALL -> Triple(R.string.home_search_all, R.drawable.ic_action_search_docs, Accent.DOCS)
        HomeAction.VOICE_NOTE -> Triple(R.string.home_voice_note, R.drawable.ic_action_voice_note, Accent.ASSISTANT)
        HomeAction.OPEN -> Triple(R.string.home_open, R.drawable.ic_home_open, Accent.ASSISTANT)
    }
    val color = accent.color(MaterialTheme.colors.isLight)
    Column(
        modifier = Modifier
            .widthIn(min = 88.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = 0.10f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = color)
        Text(text = stringResource(text), fontSize = 13.sp, maxLines = 1, color = MaterialTheme.colors.onBackground)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderChip(folder: PinnedFolders.Folder, onOpen: () -> Unit, onUnpin: () -> Unit) {
    var isMenuShown by remember { mutableStateOf(false) }
    val unpin = stringResource(R.string.home_unpin)
    Chip(
        icon = R.drawable.ic_home_folder,
        text = folder.name,
        modifier = Modifier.combinedClickable(role = Role.Button, onLongClickLabel = unpin, onLongClick = { isMenuShown = true }, onClick = onOpen)
    )
    DropdownMenu(expanded = isMenuShown, onDismissRequest = { isMenuShown = false }) {
        DropdownMenuItem(onClick = {
            isMenuShown = false
            onUnpin()
        }) { Text(unpin) }
    }
}

@Composable
private fun PinChip(onPin: () -> Unit) =
    Chip(R.drawable.ic_home_folder_add, stringResource(R.string.home_pin_folder), Modifier.clickable(role = Role.Button, onClick = onPin))

@Composable
private fun Chip(icon: Int, text: String, modifier: Modifier) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colors.onSurface.copy(alpha = 0.06f))
            .then(modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) { contentDescription = text },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(22.dp), tint = MaterialTheme.colors.primary)
        Text(
            text = text,
            modifier = Modifier.widthIn(max = 180.dp),
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colors.onBackground
        )
    }
}

internal fun ago(time: Long): String =
    DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()
