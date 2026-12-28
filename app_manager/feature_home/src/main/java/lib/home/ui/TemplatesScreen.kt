package lib.home.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.AlertDialog
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lib.compose.ui.theme.colorTextSecondary
import lib.home.DocumentKind
import lib.home.R
import lib.home.Template
import lib.home.engine.TemplatePictures
import lib.toolkit.base.managers.templates.OwnTemplate
import java.io.InputStream

private enum class Shelf(val title: Int, val kind: DocumentKind?) {
    EVERYTHING(R.string.home_template_everything, null),
    DOCS(R.string.home_templates_docs, DocumentKind.DOCS),
    CELLS(R.string.home_templates_cells, DocumentKind.CELLS),
    SLIDES(R.string.home_templates_slides, DocumentKind.SLIDES),
    MINE(R.string.home_templates_mine, null)
}

/** The gallery: the person's own templates first, then the app's, by kind. */
@Composable
internal fun TemplatesScreen(
    mine: List<OwnTemplate>, startsWithMine: Boolean, onTemplate: (Template) -> Unit, onMine: (OwnTemplate) -> Unit,
    onRename: (OwnTemplate, String) -> Boolean, onDelete: (OwnTemplate) -> Unit
) {
    var shelf by rememberSaveable { mutableStateOf(if (startsWithMine) Shelf.MINE else Shelf.EVERYTHING) }
    val own = mine.filter { shelf.kind == null || DocumentKind.of(it.file.name) == shelf.kind }
    val ofApp = if (shelf == Shelf.MINE) emptyList() else Template.entries.filter { shelf.kind == null || it.kind == shelf.kind }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Shelf.entries.forEach { each -> ShelfChip(stringResource(each.title), each == shelf) { shelf = each } }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 148.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (shelf == Shelf.MINE && own.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = stringResource(R.string.home_templates_mine_empty),
                    modifier = Modifier.padding(top = 24.dp),
                    style = MaterialTheme.typography.body1,
                    color = MaterialTheme.colors.colorTextSecondary
                )
            }
            items(own, key = { it.file.path }) { OwnCard(it, { onMine(it) }, { name -> onRename(it, name) }, { onDelete(it) }) }
            items(ofApp, key = { it.name }) { template -> TemplateCard(template, Modifier.fillMaxWidth()) { onTemplate(template) } }
        }
    }
}

@Composable
private fun ShelfChip(text: String, isChosen: Boolean, onChoose: () -> Unit) = Text(
    text = text,
    modifier = Modifier
        .clip(RoundedCornerShape(18.dp))
        .background(if (isChosen) MaterialTheme.colors.primary else MaterialTheme.colors.onSurface.copy(alpha = 0.07f))
        .selectable(isChosen, role = Role.Tab, onClick = onChoose)
        .padding(horizontal = 16.dp, vertical = 9.dp),
    fontSize = 14.sp,
    maxLines = 1,
    color = if (isChosen) MaterialTheme.colors.onPrimary else MaterialTheme.colors.onBackground
)

@Composable
internal fun TemplateCard(template: Template, modifier: Modifier = Modifier, onBegin: () -> Unit) {
    val context = LocalContext.current
    val picture = template.picture(TemplatePictures.language(context))
    Card(stringResource(template.title), template.kind, picture, { context.assets.open(picture) }, modifier, onBegin)
}

@Composable
private fun OwnCard(template: OwnTemplate, onBegin: () -> Unit, onRename: (String) -> Boolean, onDelete: () -> Unit) {
    var isMenuShown by remember { mutableStateOf(false) }
    var asks by remember { mutableStateOf<Int?>(null) }
    Box {
        Card(
            template.name, DocumentKind.of(template.file.name), "${template.file.path} ${template.file.lastModified()}",
            template.picture?.let { { it.inputStream() } }, Modifier.fillMaxWidth(), onBegin
        ) { isMenuShown = true }
        DropdownMenu(expanded = isMenuShown, onDismissRequest = { isMenuShown = false }) {
            for (text in listOf(R.string.home_template_rename, R.string.home_template_delete)) DropdownMenuItem(onClick = {
                isMenuShown = false
                asks = text
            }) { Text(stringResource(text)) }
        }
    }
    when (asks) {
        R.string.home_template_rename -> RenameDialog(template.name, onRename) { asks = null }
        R.string.home_template_delete -> AlertDialog(
            onDismissRequest = { asks = null },
            text = { Text(stringResource(R.string.home_template_delete_ask, template.name)) },
            confirmButton = {
                TextButton(onClick = {
                    asks = null
                    onDelete()
                }) { Text(stringResource(R.string.home_template_delete)) }
            },
            dismissButton = { TextButton(onClick = { asks = null }) { Text(stringResource(android.R.string.cancel)) } }
        )
    }
}

@Composable
private fun RenameDialog(current: String, onRename: (String) -> Boolean, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(current) }
    var isTaken by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.home_template_rename)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        isTaken = false
                    },
                    label = { Text(stringResource(R.string.home_template_name)) },
                    singleLine = true,
                    isError = isTaken
                )
                if (isTaken) Text(stringResource(R.string.home_template_name_taken), color = MaterialTheme.colors.error, fontSize = 13.sp)
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                if (name == current || onRename(name)) onClose() else isTaken = true
            }) { Text(stringResource(R.string.home_template_rename)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(android.R.string.cancel)) } }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Card(
    title: String, kind: DocumentKind, key: String, picture: (() -> InputStream)?, modifier: Modifier, onBegin: () -> Unit, onMenu: (() -> Unit)? = null
) {
    val drawn by produceState(TemplatePictures.kept(key), key) { if (picture != null) value = TemplatePictures.of(key, picture) }
    val shape = RoundedCornerShape(12.dp)
    Column(modifier = modifier.clip(shape).combinedClickable(role = Role.Button, onLongClick = onMenu, onClick = onBegin)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .background(kind.color().copy(alpha = 0.12f))
                .border(1.dp, MaterialTheme.colors.onSurface.copy(alpha = 0.12f), shape),
            contentAlignment = Alignment.Center
        ) {
            drawn?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = null,
                    // The page over the colour of its kind
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp).fillMaxSize().clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)).background(Color.White),
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter
                )
            } ?: Icon(painterResource(kind.icon), contentDescription = null, tint = kind.color())
        }
        Text(
            text = title,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp),
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colors.onBackground
        )
    }
}
