package lib.home.vault

import android.app.Application
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.AlertDialog
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.FloatingActionButton
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import lib.compose.ui.theme.ManagerTheme
import lib.compose.ui.views.AppScaffold
import lib.compose.ui.views.AppTopBar
import lib.home.DocumentKind
import lib.home.R
import lib.home.ui.DeleteDialog
import lib.home.ui.NameDialog
import lib.toolkit.base.managers.tools.FileExtensions
import lib.toolkit.base.managers.tools.renamed
import lib.toolkit.base.managers.utils.EditorsContract
import java.io.File

/**
 * The vault: documents that only open with its password or the fingerprint. The screen can't be
 * captured, and it closes when it's left.
 */
class VaultActivity : AppCompatActivity() {

    private val viewModel by viewModels<VaultViewModel>()
    private val fingerprint by lazy { VaultFingerprint(this) }

    private var asked by mutableStateOf<Pair<Int, Vault.Entry?>?>(null)
    private var isFingerprintOn by mutableStateOf(false)
    // Documents to put in once it's open
    private var waiting: List<Uri> = emptyList()
    private var savedOut: Vault.Entry? = null

    private val picker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> if (uris.isNotEmpty()) put(uris) }

    private val editor = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { viewModel.giveBack() }

    private val saver = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val entry = savedOut
        savedOut = null
        result.data?.data?.let { target -> entry?.let { viewModel.saveOut(it, target) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        isFingerprintOn = fingerprint.isOn
        if (savedInstanceState == null) {
            waiting = listOfNotNull(intent.data)
            if (viewModel.state.value.phase == VaultViewModel.Phase.CLOSED && fingerprint.isOn) openWithFingerprint()
        }
        setContentView(ComposeView(this).apply {
            setContent {
                ManagerTheme {
                    val state by viewModel.state.collectAsState()
                    LaunchedEffect(state.phase) { if (state.phase == VaultViewModel.Phase.OPEN && waiting.isNotEmpty()) put(waiting) }
                    LaunchedEffect(state.message) {
                        state.message?.let {
                            Toast.makeText(this@VaultActivity, it, Toast.LENGTH_LONG).show()
                            viewModel.told()
                        }
                    }
                    AppScaffold(
                        modifier = Modifier.safeDrawingPadding(),
                        useTablePaddings = false,
                        topBar = {
                            AppTopBar(title = stringResource(R.string.vault_title), actions = { if (state.phase == VaultViewModel.Phase.OPEN) Actions() }, backListener = ::finish)
                        },
                        fab = { if (state.phase == VaultViewModel.Phase.OPEN) Add() }
                    ) {
                        when (state.phase) {
                            VaultViewModel.Phase.NEW -> NewVault(state.isWorking, viewModel::create)
                            VaultViewModel.Phase.CLOSED -> ClosedVault(
                                state.isWorking, state.isWrong, viewModel::open, viewModel::forgetWrong, if (isFingerprintOn) ::openWithFingerprint else null
                            )
                            VaultViewModel.Phase.OPEN -> OpenVault(state, ::open) { entry, onClose -> EntryMenu(entry, onClose) }
                        }
                        Asked(state)
                    }
                }
            }
        })
    }

    override fun onStart() {
        super.onStart()
        viewModel.cameBack()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) viewModel.left()
    }

    private fun openWithFingerprint() = fingerprint.open(this) { key ->
        isFingerprintOn = fingerprint.isOn
        if (key != null) viewModel.open(key)
    }

    private fun put(uris: List<Uri>) {
        waiting = emptyList()
        viewModel.put(uris)
    }

    private fun open(entry: Vault.Entry) {
        if (DocumentKind.of(entry.name) == DocumentKind.OTHER) return viewModel.tell(R.string.vault_not_opened)
        viewModel.take(entry) { file ->
            editor.launch(
                Intent(Intent.ACTION_VIEW, uriOf(file)).setClassName(packageName, EditorsContract.INCOMING_CLASSNAME).putExtra(EditorsContract.KEY_PRIVATE, true)
            )
        }
    }

    private fun share(entry: Vault.Entry) = viewModel.share(entry) { file ->
        val uri = uriOf(file)
        val intent = Intent(Intent.ACTION_SEND).setType(typeOf(entry.name)).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.clipData = ClipData.newRawUri(entry.name, uri)
        startActivity(Intent.createChooser(intent, getString(R.string.home_share)))
    }

    private fun saveOut(entry: Vault.Entry) {
        savedOut = entry
        saver.launch(
            Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(typeOf(entry.name)).putExtra(Intent.EXTRA_TITLE, entry.name)
        )
    }

    private fun uriOf(file: File) = FileProvider.getUriForFile(this, "$packageName.asc.provider", file)

    private fun typeOf(name: String) = FileExtensions.fromExtension(name.substringAfterLast('.', "").lowercase()).mimeType.ifEmpty { "application/octet-stream" }

    @Composable
    private fun Actions() {
        var isMenuShown by remember { mutableStateOf(false) }
        Row {
            IconButton(onClick = viewModel::close) {
                Icon(painterResource(R.drawable.ic_home_lock), stringResource(R.string.vault_close), tint = MaterialTheme.colors.primary)
            }
            IconButton(onClick = { isMenuShown = true }) {
                Icon(painterResource(R.drawable.ic_home_more), stringResource(R.string.home_more), tint = MaterialTheme.colors.primary)
                DropdownMenu(expanded = isMenuShown, onDismissRequest = { isMenuShown = false }) {
                    if (fingerprint.isAvailable) DropdownMenuItem(onClick = {
                        isMenuShown = false
                        turnFingerprint(!isFingerprintOn)
                    }) { Text(stringResource(if (isFingerprintOn) R.string.vault_fingerprint_off else R.string.vault_fingerprint_on)) }
                    DropdownMenuItem(onClick = {
                        isMenuShown = false
                        asked = R.string.vault_password_change to null
                    }) { Text(stringResource(R.string.vault_password_change)) }
                }
            }
        }
    }

    private fun turnFingerprint(on: Boolean) {
        if (!on) {
            fingerprint.turnOff()
            isFingerprintOn = false
            return
        }
        viewModel.forFingerprint { key ->
            fingerprint.turnOn(this, key) { isDone ->
                isFingerprintOn = isDone
                viewModel.tell(if (isDone) R.string.vault_fingerprint_ready else R.string.vault_fingerprint_failed)
            }
        }
    }

    @Composable
    private fun Add() = FloatingActionButton(onClick = { picker.launch(arrayOf("*/*")) }, backgroundColor = MaterialTheme.colors.primary) {
        Icon(painterResource(lib.toolkit.base.R.drawable.ic_default_add), stringResource(R.string.vault_put), tint = MaterialTheme.colors.onPrimary)
    }

    @Composable
    private fun EntryMenu(entry: Vault.Entry, onClose: () -> Unit) {
        DropdownMenu(expanded = true, onDismissRequest = onClose) {
            @Composable
            fun item(text: Int, action: () -> Unit) = DropdownMenuItem(onClick = {
                onClose()
                action()
            }) { Text(stringResource(text)) }
            item(R.string.home_share) { share(entry) }
            item(R.string.vault_save_out) { saveOut(entry) }
            item(R.string.home_rename) { asked = R.string.home_rename to entry }
            item(R.string.home_delete) { asked = R.string.home_delete to entry }
        }
    }

    @Composable
    private fun Asked(state: VaultViewModel.State) {
        if (state.left.isNotEmpty()) AlertDialog(
            onDismissRequest = { viewModel.settleLeft(deletes = false) },
            text = { Text(pluralStringResource(R.plurals.vault_left_ask, state.left.size, state.left.size)) },
            confirmButton = { TextButton(onClick = { viewModel.settleLeft(deletes = true) }) { Text(stringResource(R.string.home_delete), color = MaterialTheme.colors.error) } },
            dismissButton = { TextButton(onClick = { viewModel.settleLeft(deletes = false) }) { Text(stringResource(R.string.vault_left_keep)) } }
        )
        val (action, entry) = asked ?: return
        val close = { asked = null }
        when {
            entry == null -> NewPasswordDialog(onPassword = viewModel::changePassword, onClose = close)
            action == R.string.home_rename -> NameDialog(
                action, entry.name.substringBeforeLast('.').ifEmpty { entry.name }, R.string.home_name_taken,
                onName = { typed -> renamed(entry.name, typed)?.let { viewModel.rename(entry, it) } ?: true }, onClose = close
            )
            else -> DeleteDialog(stringResource(R.string.vault_delete_ask, entry.name), onDelete = { viewModel.remove(entry) }, onClose = close)
        }
    }

    companion object {
        /** When the app begins: what was shared from the vault some time ago goes. */
        fun clear(application: Application) = VaultViewModel.clearSoon(application)

        /** [document]: one to put in once it's open. */
        fun show(context: Context, document: Uri? = null) = context.startActivity(
            Intent(context, VaultActivity::class.java).setData(document).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        )
    }
}
