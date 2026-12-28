package lib.home.ui

import android.content.Context
import android.content.Intent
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import lib.compose.ui.theme.ManagerTheme
import lib.compose.ui.views.AppScaffold
import lib.compose.ui.views.AppTopBar
import lib.home.DocumentKind
import lib.home.FolderOrder
import lib.home.PinnedFolders
import lib.home.R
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
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = back()
        })
        setContentView(ComposeView(this).apply {
            setContent {
                ManagerTheme {
                    val state by viewModel.state.collectAsState()
                    AppScaffold(
                        modifier = Modifier.safeDrawingPadding(),
                        useTablePaddings = false,
                        topBar = {
                            AppTopBar(
                                title = state.places.lastOrNull()?.name.orEmpty(),
                                actions = { Actions(state.isPinned) },
                                backListener = ::back
                            )
                        },
                        fab = { if (!state.isFailed) NewDocument() }
                    ) {
                        FolderScreen(
                            state = state,
                            address = { viewModel.uriOf(it).toString() },
                            onOpen = { entry -> if (entry.isFolder) viewModel.open(entry) else open(viewModel.uriOf(entry), entry.type) },
                            onTryAgain = viewModel::refresh
                        )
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

    @Composable
    private fun Actions(isPinned: Boolean) {
        var isMenuShown by remember { mutableStateOf(false) }
        Row {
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
