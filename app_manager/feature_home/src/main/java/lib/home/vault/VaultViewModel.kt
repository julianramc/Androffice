package lib.home.vault

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.home.R
import lib.home.engine.DocumentChanges
import lib.toolkit.base.managers.utils.EditorsContract
import lib.toolkit.base.managers.utils.IncomingFile
import java.io.File
import java.io.IOException

/** The vault while its screen is there: its key goes with it. */
internal class VaultViewModel(application: Application) : AndroidViewModel(application) {

    enum class Phase { NEW, CLOSED, OPEN }

    /** [message]: a text to tell once. [left]: documents that were put in and are still where they were. */
    data class State(
        val phase: Phase,
        val entries: List<Vault.Entry> = emptyList(),
        val isWorking: Boolean = false,
        val isWrong: Boolean = false,
        val message: Int? = null,
        val left: List<Uri> = emptyList()
    )

    private val vault = vault(application)
    private val desk = desk(application)
    private val shownState = MutableStateFlow(State(if (vault.exists) Phase.CLOSED else Phase.NEW))
    private var key: Vault.Key? = null
    private var isDocumentOpen = false
    private var leftAt = 0L

    val state: StateFlow<State> = shownState.asStateFlow()

    fun create(password: String) = work {
        opened(vault.create(password.toCharArray()))
    }

    fun open(password: String) = work {
        val opened = vault.open(password.toCharArray())
        if (opened == null) shownState.update { it.copy(isWrong = true) } else opened(opened)
    }

    fun open(key: Vault.Key) = work { opened(key) }

    fun forgetWrong() = shownState.update { it.copy(isWrong = false) }

    fun changePassword(password: String) = withKey {
        vault.changePassword(it, password.toCharArray())
        tell(R.string.vault_password_changed)
    }

    /** What opens the vault, to seal it for the fingerprint. */
    fun forFingerprint(use: (Vault.Key) -> Unit) = key?.let(use)

    /** Puts copies of the documents in. */
    fun put(uris: List<Uri>) = withKey { key ->
        val context = getApplication<Application>()
        val put = uris.filter { uri ->
            val copy = File(IncomingFile.newFolder(File(folder(context), "incoming")), "document")
            runCatching {
                val input = context.contentResolver.openInputStream(uri) ?: throw IOException("no input")
                input.use { copy.outputStream().use { output -> it.copyTo(output) } }
                vault.add(key, copy, IncomingFile.safeName(nameOf(uri)))
            }.onFailure { Log.w(TAG, "can't put the document in", it) }.also { copy.delete() }.isSuccess
        }
        list(key)
        shownState.update { it.copy(left = put.filter(::canBeDeleted), message = R.string.vault_put_failed.takeIf { put.size < uris.size }) }
    }

    /** Deletes the documents that were put in from where they were, or leaves them. */
    fun settleLeft(deletes: Boolean) {
        val left = shownState.value.left
        shownState.update { it.copy(left = emptyList()) }
        if (deletes) work {
            val resolver = getApplication<Application>().contentResolver
            val isDone = left.map { uri ->
                val isDeleted = fileOf(uri)?.delete() ?: runCatching { DocumentsContract.deleteDocument(resolver, uri) }.getOrDefault(false)
                // The app's lists don't show it any more
                if (isDeleted) DocumentChanges.onDeleted(getApplication(), fileOf(uri)?.path ?: uri.toString())
                isDeleted
            }.all { it }
            tell(if (isDone) R.string.vault_left_deleted else R.string.vault_left_failed)
        }
    }

    fun take(entry: Vault.Entry, onFile: (File) -> Unit) = withKey { key ->
        val file = desk.take(key, entry)
        isDocumentOpen = true
        withContext(Dispatchers.Main) { onFile(file) }
    }

    /** The editor closed the document. */
    fun giveBack() {
        isDocumentOpen = false
        withKey { key ->
            desk.giveBack(key)
            list(key)
        }
    }

    fun share(entry: Vault.Entry, onFile: (File) -> Unit) = withKey { key ->
        val file = desk.share(key, entry)
        withContext(Dispatchers.Main) { onFile(file) }
    }

    fun saveOut(entry: Vault.Entry, target: Uri) = withKey { key ->
        val output = getApplication<Application>().contentResolver.openOutputStream(target, "wt") ?: throw IOException("no output")
        output.use { vault.read(key, entry.id, it) }
        tell(R.string.vault_saved_out)
    }

    /** False if another one has the name. */
    fun rename(entry: Vault.Entry, name: String): Boolean {
        if (shownState.value.entries.any { it.id != entry.id && it.name.equals(name, ignoreCase = true) }) return false
        withKey { key ->
            vault.rename(key, entry.id, IncomingFile.safeName(name))
            list(key)
        }
        return true
    }

    fun remove(entry: Vault.Entry) = withKey { key ->
        vault.remove(entry.id)
        list(key)
    }

    fun told() = shownState.update { it.copy(message = null) }

    fun tell(text: Int) = shownState.update { it.copy(message = text) }

    fun left() {
        leftAt = SystemClock.elapsedRealtime()
    }

    /** Back on the screen: it closes by itself after a while, unless a document of it was being edited. */
    fun cameBack() {
        if (!isDocumentOpen && leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > STAYS_OPEN_MS) close()
        leftAt = 0
    }

    fun close() {
        key?.bytes?.fill(0)
        key = null
        shownState.value = State(if (vault.exists) Phase.CLOSED else Phase.NEW)
    }

    override fun onCleared() {
        close()
        clearSoon(getApplication())
    }

    private fun opened(opened: Vault.Key) {
        key = opened
        // What was open when the app ended the last time
        desk.giveBack(opened)
        list(opened)
        shownState.update { it.copy(phase = Phase.OPEN, isWrong = false) }
    }

    private fun list(key: Vault.Key) = shownState.update { it.copy(entries = vault.list(key)) }

    private fun withKey(what: suspend (Vault.Key) -> Unit) {
        val key = key ?: return
        work { what(key) }
    }

    private fun work(what: suspend () -> Unit) {
        viewModelScope.launch {
            shownState.update { it.copy(isWorking = true) }
            withContext(Dispatchers.IO) {
                runCatching { what() }.onFailure {
                    Log.e(TAG, "the vault couldn't do it", it)
                    tell(R.string.vault_failed)
                }
            }
            shownState.update { it.copy(isWorking = false) }
        }
    }

    private fun nameOf(uri: Uri): String {
        val resolver = getApplication<Application>().contentResolver
        return runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: uri.lastPathSegment.orEmpty()
    }

    private fun canBeDeleted(uri: Uri): Boolean = runCatching {
        val context = getApplication<Application>()
        // Whether a file can go isn't always known before (it doesn't have to be writable): what happened is told
        fileOf(uri)?.let { return@runCatching it.exists() }
        DocumentsContract.isDocumentUri(context, uri) &&
            context.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_FLAGS), null, null, null)?.use {
                it.moveToFirst() && it.getInt(0) and DocumentsContract.Document.FLAG_SUPPORTS_DELETE != 0
            } == true
    }.getOrDefault(false)

    // One of the phone, not a document of another app
    private fun fileOf(uri: Uri): File? = if (uri.scheme == "file") uri.path?.let(::File) else null

    companion object {
        private const val TAG = "Vault"
        private const val STAYS_OPEN_MS = 60_000L

        private val cleaning = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private fun folder(application: Application) = File(application.cacheDir, EditorsContract.PRIVATE_FOLDER)
        private fun vault(application: Application) = Vault(File(application.filesDir, "vault"))
        private fun desk(application: Application) = VaultDesk(vault(application), folder(application))

        /** What was shared some time ago goes. What was left open stays until the vault takes it back. */
        fun clearSoon(application: Application) {
            cleaning.launch { runCatching { desk(application).clearShared() } }
        }
    }
}
