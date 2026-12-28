package lib.home.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.FloatingActionButton
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import lib.compose.ui.theme.Accent
import lib.compose.ui.theme.ManagerTheme
import lib.compose.ui.views.AppScaffold
import lib.compose.ui.views.AppTopBar
import lib.home.DocumentKind
import lib.home.FolderEntry
import lib.home.FolderOrder
import lib.home.LabelColor
import lib.home.NewName
import lib.home.PinnedFolders
import lib.home.R
import lib.home.engine.PinnedDocuments
import lib.home.vault.VaultActivity
import lib.toolkit.base.managers.covers.DocumentCovers
import lib.toolkit.base.managers.tools.DocumentShortcuts
import lib.toolkit.base.managers.utils.EditorsContract

/**
 * A folder pinned to the first screen: of the phone or of a cloud app, with no account here. Its
 * documents are opened and saved in their place.
 */
class FolderActivity : AppCompatActivity() {

    private val viewModel by viewModels<FolderViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.data ?: return finish()
        viewModel.start(uri, intent.getStringExtra(EXTRA_NAME).orEmpty())
        // Out of the pinned folder it's Android's, which shows what comes with the gesture
        val toFolderAbove = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = back()
        }
        onBackPressedDispatcher.addCallback(this, toFolderAbove)
        setContentView(ComposeView(this).apply {
            setContent {
                ManagerTheme {
                    val state by viewModel.state.collectAsState()
                    SideEffect { toFolderAbove.isEnabled = state.places.size > 1 }
                    AppScaffold(
                        modifier = Modifier.safeDrawingPadding(),
                        useTablePaddings = false,
                        topBar = {
                            AppTopBar(
                                title = state.places.lastOrNull()?.name.orEmpty(),
                                actions = { Actions(state.isPinned, state.look.isList) },
                                backListener = ::back
                            )
                        },
                        fab = { if (!state.isFailed) NewDocument() }
                    ) {
                        FolderScreen(
                            state = state,
                            address = { viewModel.uriOf(it).toString() },
                            onOpen = { entry -> if (entry.isFolder) viewModel.open(entry) else open(viewModel.uriOf(entry), entry.type) },
                            onTryAgain = viewModel::refresh,
                            onShowLabel = viewModel::showLabel
                        ) { entry, onClose -> EntryMenu(entry, onClose) }
                        Asked()
                    }
                }
            }
        })
    }

    // To the folder above, and from the pinned one out
    private fun back() {
        if (!viewModel.back()) finish()
    }

    override fun onRestart() {
        super.onRestart()
        viewModel.refresh()
    }

    // What was asked for in an entry's menu, and with which one. A name of a folder to make has none
    private var asked by mutableStateOf<Pair<Int, FolderEntry?>?>(null)

    @Composable
    private fun EntryMenu(entry: FolderEntry, onClose: () -> Unit) {
        val address = viewModel.uriOf(entry)
        val documents = remember { PinnedDocuments(this) }
        val shortcuts = remember { DocumentShortcuts(this) }
        val isPinned = documents.isPinned(address.toString())
        DropdownMenu(expanded = true, onDismissRequest = onClose) {
            LabelRow(LabelColor.entries, viewModel.state.value.labels[entry.id], R.string.home_label_none, Modifier.padding(horizontal = 6.dp)) {
                onClose()
                viewModel.label(entry, it)
            }
            @Composable
            fun item(text: Int, action: () -> Unit) = DropdownMenuItem(onClick = {
                onClose()
                action()
            }) { Text(stringResource(text)) }
            if (!entry.isFolder) {
                item(R.string.home_share) { share(address, entry) }
                item(if (isPinned) R.string.home_document_unpin else R.string.home_document_pin) { documents.set(address.toString(), !isPinned) }
                item(R.string.vault_put_this) { VaultActivity.show(this@FolderActivity, address) }
                if (shortcuts.canPin(address.toString())) item(R.string.home_document_icon) { putIcon(shortcuts, address, entry) }
            }
            if (entry.canBeRenamed) item(R.string.home_rename) { asked = R.string.home_rename to entry }
            if (entry.canBeDeleted) item(R.string.home_delete) { asked = R.string.home_delete to entry }
            if (entry.isFolder && !entry.canBeRenamed && !entry.canBeDeleted) item(R.string.home_open) { viewModel.open(entry) }
        }
    }

    @Composable
    private fun Asked() {
        val (action, entry) = asked ?: return
        val close = { asked = null }
        when {
            entry == null -> NameDialog(action, "", R.string.home_name_taken, onName = { viewModel.createFolder(it) { toast(R.string.home_change_failed) } }, close)
            action == R.string.home_rename -> {
                val name = if (entry.isFolder) entry.name else entry.name.substringBeforeLast('.').ifEmpty { entry.name }
                NameDialog(action, name, R.string.home_name_taken, onName = { typed -> rename(entry, typed) }, close)
            }
            else -> DeleteDialog(
                stringResource(if (entry.isFolder) R.string.home_delete_folder_ask else R.string.home_delete_ask, entry.name),
                onDelete = { viewModel.delete(entry) { toast(R.string.home_change_failed) } },
                close
            )
        }
    }

    // False if another one in the folder has the name
    private fun rename(entry: FolderEntry, typed: String): Boolean {
        when (val name = viewModel.nameOf(entry, typed)) {
            is NewName.Taken -> return false
            is NewName.Renamed -> viewModel.rename(entry, name.name) { toast(R.string.home_change_failed) }
            NewName.Same -> Unit
        }
        return true
    }

    private fun share(uri: Uri, entry: FolderEntry) {
        val intent = Intent(Intent.ACTION_SEND).setType(entry.type.ifEmpty { "application/octet-stream" }).putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.clipData = ClipData.newRawUri(entry.name, uri)
        startActivity(Intent.createChooser(intent, getString(R.string.home_share)))
    }

    private fun putIcon(shortcuts: DocumentShortcuts, uri: Uri, entry: FolderEntry) {
        val store = DocumentCovers.store(this)
        val cover = store.find(DocumentCovers.addresses(this).key(uri.toString()))?.let { BitmapFactory.decodeFile(it.file.path) }
        shortcuts.pin(uri.toString(), entry.name, cover, (entry.kind.accent ?: Accent.DOCS).color(isLight = true).toArgb())
    }

    @Composable
    private fun Actions(isPinned: Boolean, isList: Boolean) {
        var isMenuShown by remember { mutableStateOf(false) }
        Row {
            IconButton(onClick = { viewModel.showAsList(!isList) }) {
                Icon(
                    painter = painterResource(if (isList) R.drawable.ic_home_grid else R.drawable.ic_home_list),
                    contentDescription = stringResource(if (isList) R.string.home_as_grid else R.string.home_as_list),
                    tint = MaterialTheme.colors.primary
                )
            }
            IconButton(onClick = { isMenuShown = true }) {
                Icon(painterResource(R.drawable.ic_home_sort), stringResource(R.string.home_sort), tint = MaterialTheme.colors.primary)
                DropdownMenu(expanded = isMenuShown, onDismissRequest = { isMenuShown = false }) {
                    listOf(FolderOrder.NAME to R.string.home_sort_name, FolderOrder.DATE to R.string.home_sort_date).forEach { (order, text) ->
                        DropdownMenuItem(onClick = {
                            isMenuShown = false
                            viewModel.sort(order)
                        }) { Text(stringResource(text)) }
                    }
                }
            }
            IconButton(onClick = { asked = R.string.home_new_folder to null }) {
                Icon(painterResource(R.drawable.ic_home_folder_add), stringResource(R.string.home_new_folder), tint = MaterialTheme.colors.primary)
            }
            IconButton(onClick = { if (isPinned) unpin() else pin() }) {
                Icon(
                    painter = painterResource(R.drawable.ic_home_pin),
                    contentDescription = stringResource(if (isPinned) R.string.home_unpin else R.string.home_pin_this),
                    tint = if (isPinned) MaterialTheme.colors.primary else MaterialTheme.colors.onSurface.copy(alpha = 0.4f)
                )
            }
        }
    }

    @Composable
    private fun NewDocument() {
        var isMenuShown by remember { mutableStateOf(false) }
        Box {
            FloatingActionButton(onClick = { isMenuShown = true }, backgroundColor = MaterialTheme.colors.primary) {
                Icon(painterResource(lib.toolkit.base.R.drawable.ic_default_add), stringResource(R.string.home_new_here), tint = MaterialTheme.colors.onPrimary)
            }
            DropdownMenu(expanded = isMenuShown, onDismissRequest = { isMenuShown = false }) {
                listOf(
                    DocumentKind.DOCS to R.string.home_document,
                    DocumentKind.CELLS to R.string.home_spreadsheet,
                    DocumentKind.SLIDES to R.string.home_presentation
                ).forEach { (kind, text) ->
                    DropdownMenuItem(onClick = {
                        isMenuShown = false
                        viewModel.create(kind) { uri, type -> if (uri != null) openDocument(this@FolderActivity, uri, type, isNew = true) else toast(R.string.home_new_failed) }
                    }) {
                        Icon(painterResource(kind.icon), contentDescription = null, tint = kind.color())
                        Text(stringResource(text), modifier = Modifier.padding(start = 12.dp))
                    }
                }
                DropdownMenuItem(onClick = {
                    isMenuShown = false
                    TemplatesActivity.show(this@FolderActivity, viewModel.state.value.places.last().uri)
                }) {
                    Icon(painterResource(R.drawable.ic_home_templates), contentDescription = null, tint = MaterialTheme.colors.primary)
                    Text(stringResource(R.string.home_templates), modifier = Modifier.padding(start = 12.dp))
                }
            }
        }
    }

    private fun pin() {
        viewModel.pin()
        toast(R.string.home_pinned)
    }

    private fun unpin() {
        viewModel.unpin()
        toast(R.string.home_unpinned)
    }

    private fun open(uri: Uri, type: String) = openDocument(this, uri, type)

    private fun toast(text: Int) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    companion object {
        private const val EXTRA_NAME = "name"

        fun show(context: Context, folder: PinnedFolders.Folder) = context.startActivity(
            Intent(context, FolderActivity::class.java).setData(Uri.parse(folder.uri)).putExtra(EXTRA_NAME, folder.name)
        )

        /** Opens a document in its place, like one of another app (IncomingFileActivity). */
        fun openDocument(context: Context, uri: Uri, type: String?, isNew: Boolean = false) = context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).setClassName(context.packageName, EditorsContract.INCOMING_CLASSNAME)
                .putExtra(EditorsContract.KEY_NEW_DOCUMENT, isNew)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        )
    }
}
