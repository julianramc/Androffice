package app.editors.manager.ui.activities.main

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.IntentCompat
import androidx.core.os.BundleCompat
import androidx.lifecycle.lifecycleScope
import app.documents.core.model.cloud.Access
import app.documents.core.model.cloud.Recent
import app.editors.manager.R
import app.editors.manager.app.App
import app.editors.manager.app.appComponent
import app.editors.manager.managers.tools.RenamedDocument
import app.editors.manager.managers.utils.EditorsUtils
import app.editors.manager.ui.activities.base.BaseAppActivity
import app.editors.manager.ui.fragments.main.CloudRecents
import app.editors.manager.ui.widgets.HomeWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.pdftools.ui.PdfToolsActivity
import lib.pdftools.ui.UnlockPdfActivity
import lib.toolkit.base.managers.covers.DocumentCovers
import lib.toolkit.base.managers.tools.FileExtensions
import lib.toolkit.base.managers.tools.LocalContentTools
import lib.toolkit.base.managers.utils.ActivitiesUtils
import lib.toolkit.base.managers.utils.CloudDocuments
import lib.toolkit.base.managers.utils.ContentResolverUtils
import lib.toolkit.base.managers.utils.EditType
import lib.toolkit.base.managers.utils.EditorWindowLocks
import lib.toolkit.base.managers.utils.EditorWindows
import lib.toolkit.base.managers.utils.EditorsContract
import lib.toolkit.base.managers.utils.IncomingFile
import java.io.File
import java.io.IOException

/**
 * Opens what other apps "open with" or "share" to this one: documents and text.
 *
 * The editor works on the file itself if the app allows writing to it; otherwise on a copy, and
 * when the editor closes the user chooses where to save the changed one. The activity stays below
 * the editor: the permission to use the file ends with it.
 */
class IncomingFileActivity : BaseAppActivity() {

    // isExport: a cloud's own document (a Google Doc) that came as a file of another format
    private class Incoming(val file: File, val extension: FileExtensions, val isExport: Boolean = false)

    // The editor was started, or the user is asked something: not again after a recreation
    private var started = false
    private var passcodeShown = false
    // The copy the editor works on, if it does; where to write it back, if that's allowed
    private var copy: Uri? = null
    private var original: Uri? = null
    // Text that is in no file yet: saved even if it wasn't changed
    private var isNew = false
    // Documents the user is asked to save, one after the other
    private var unsaved = ArrayList<Uri>()

    private val editor = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == EditorsContract.RESULT_FAILED_OPEN) fail(R.string.errors_open_document)
        else onEditorClosed(result.data)
    }

    // The document to open beside the one that is open (EditorsContract.ACTION_OPEN_BESIDE)
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) finish() else open(uri)
    }

    private val saver = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val target = result.data?.data
        if (target == null) askToSave() else save(target)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val size = ViewGroup.LayoutParams.WRAP_CONTENT
        setContentView(FrameLayout(this).apply {
            addView(ProgressBar(context), FrameLayout.LayoutParams(size, size, Gravity.CENTER))
        })
        savedInstanceState?.let { state ->
            started = state.getBoolean(STATE_STARTED)
            passcodeShown = state.getBoolean(STATE_PASSCODE)
            isNew = state.getBoolean(STATE_NEW)
            copy = BundleCompat.getParcelable(state, STATE_COPY, Uri::class.java)
            original = BundleCompat.getParcelable(state, STATE_ORIGINAL, Uri::class.java)
            unsaved = BundleCompat.getParcelableArrayList(state, STATE_UNSAVED, Uri::class.java) ?: ArrayList()
            if (state.getBoolean(STATE_ASKING)) askToSave()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_STARTED, started)
        outState.putBoolean(STATE_PASSCODE, passcodeShown)
        outState.putBoolean(STATE_NEW, isNew)
        outState.putParcelable(STATE_COPY, copy)
        outState.putParcelable(STATE_ORIGINAL, original)
        outState.putParcelableArrayList(STATE_UNSAVED, unsaved)
        outState.putBoolean(STATE_ASKING, dialog?.isShowing == true && unsaved.isNotEmpty())
    }

    override fun onStart() {
        super.onStart()
        if (App.getApp().needPasscodeToUnlock) {
            // Back from the passcode without entering it
            if (passcodeShown) finish() else PasscodeActivity.show(this)
            passcodeShown = !passcodeShown
            return
        }
        if (!started) {
            started = true
            start()
        }
    }

    override fun onDestroy() {
        dialog?.dismiss()
        super.onDestroy()
    }

    private fun start() {
        if (intent.action == EditorsContract.ACTION_OPEN_BESIDE) {
            pick()
            return
        }
        val shared = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> shared.orEmpty()
            else -> listOfNotNull(intent.data)
        }
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
        val tool = pdfTool()
        when {
            tool != null && uris.isNotEmpty() -> openTool(uris, tool)
            uris.size > 1 -> chooseDocument(uris)
            uris.size == 1 -> open(uris.first())
            !text.isNullOrBlank() -> openText(text.toString())
            else -> fail(R.string.errors_open_document)
        }
    }

    private fun pick() {
        if (EditorWindows.locks(this).choose("") == EditorWindowLocks.Choice.None) return fail(R.string.incoming_two_open)
        try {
            picker.launch(arrayOf(ActivitiesUtils.PICKER_NO_FILTER))
        } catch (_: ActivityNotFoundException) {
            fail(R.string.errors_unknown_error)
        }
    }

    // ---------------------------------------------------------------------------------
    // Opening

    // The tool chosen in Share of the other app, instead of the app itself: aliases of this activity
    private fun pdfTool(): ((List<Uri>) -> Unit)? = when (intent.component?.shortClassName?.substringAfterLast('.')) {
        SHARE_TO_UNLOCK -> { uris -> UnlockPdfActivity.show(this, uris.first()) }
        SHARE_TO_MERGE -> { uris -> PdfToolsActivity.show(this, uris) }
        else -> null
    }

    private fun openTool(uris: List<Uri>, tool: (List<Uri>) -> Unit) {
        lifecycleScope.launch {
            if (uris.any(::isPrivate)) return@launch fail(R.string.incoming_private_file)
            val files = withContext(Dispatchers.IO) {
                runCatching { uris.map { receive(it).file } }.onFailure { Log.e(TAG, "can't read the files", it) }.getOrNull()
            } ?: return@launch fail(R.string.errors_open_document)
            tool(files.map(Uri::fromFile))
            finish()
        }
    }

    // A document of the vault, which this app opened (VaultActivity): it isn't listed, and goes back there
    private val isOfVault get() = intent.getBooleanExtra(EditorsContract.KEY_PRIVATE, false) && callingActivity?.packageName == packageName

    private fun open(uri: Uri) {
        if (isOfVault) {
            // Its name was made safe there
            showEditor(uri, FileExtensions.fromExtension(uri.lastPathSegment.orEmpty().substringAfterLast('.').lowercase()))
            return
        }
        lifecycleScope.launch {
            if (isPrivate(uri)) return@launch fail(R.string.incoming_private_file)
            val incoming = withContext(Dispatchers.IO) {
                runCatching { receive(uri) }.onFailure { Log.e(TAG, "can't read the file", it) }.getOrNull()
            } ?: return@launch fail(R.string.errors_open_document)

            remember(uri, incoming.file.name)

            // An exported document can't take the file back: the user chooses where to save it
            val isWritable = isWritable(uri) && !incoming.isExport
            if (isWritable && withContext(Dispatchers.IO) { displayName(uri) } == incoming.file.name) {
                // The editor reads the format from the name, so the original is used only if it tells
                incoming.file.delete()
                showEditor(uri, incoming.extension)
            } else {
                original = uri.takeIf { isWritable }
                openCopy(incoming)
            }
        }
    }

    // Listed on the first screen to go on with, if it can be opened again: a file on the device, or a
    // document picked or in a pinned folder of another app
    private suspend fun remember(uri: Uri, name: String) = withContext(Dispatchers.IO) {
        runCatching {
            val file = DocumentCovers.addresses(this@IncomingFileActivity).path(uri.toString())?.let(::File)?.takeIf { it.canRead() }
            val clouds = CloudRecents(this@IncomingFileActivity)
            if (file != null) {
                appComponent.recentDataSource.insertOrUpdate(Recent(path = file.path, name = file.name, size = file.length()))
            } else if (contentResolver.persistedUriPermissions.isNotEmpty() && clouds.keepsAccess(uri)) {
                clouds.add(uri, name)
            }
        }.onFailure { Log.w(TAG, "can't list the document", it) }
    }

    private fun openText(text: String) {
        isNew = true
        lifecycleScope.launch {
            val incoming = withContext(Dispatchers.IO) {
                runCatching {
                    val title = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.takeIf { it.isNotBlank() }
                        ?: getString(R.string.incoming_shared_text)
                    // A subject isn't a file name: its slashes and dots mean nothing
                    val name = IncomingFile.fileName(title.replace('/', '-').replace('.', ' '), FileExtensions.TXT)
                    val file = File(IncomingFile.newFolder(inbox()), name)
                    file.writeText(text)
                    Incoming(file, FileExtensions.TXT)
                }.getOrNull()
            }
            if (incoming != null) openCopy(incoming) else fail(R.string.errors_open_document)
        }
    }

    private fun openCopy(incoming: Incoming) {
        val uri = ContentResolverUtils.getFileUri(this, incoming.file)
        copy = uri
        showEditor(uri, incoming.extension)
    }

    private fun showEditor(uri: Uri, extension: FileExtensions) {
        val editorIntent = EditorsUtils.getLocalEditorIntent(
            context = this,
            uri = uri,
            extension = extension.extension,
            editType = EditType.Edit(initialView = !isNew && !intent.getBooleanExtra(EditorsContract.KEY_NEW_DOCUMENT, false)),
            access = Access.None
        ) ?: return fail(R.string.incoming_unsupported)
        editorIntent.putExtra(EditorsContract.KEY_KEEP_SCREEN_ON, appComponent.preference.keepScreenOn)
        editorIntent.putExtra(EditorsContract.KEY_EXTERNAL_FILE, true)
        editorIntent.putExtra(EditorsContract.KEY_PRIVATE, isOfVault)
        EditorsUtils.chooseWindow(this, editorIntent)?.let { return fail(it) }
        editor.launch(editorIntent)
    }

    // ---------------------------------------------------------------------------------
    // Several documents: one is opened, or all are saved in the app's folder

    private fun chooseDocument(uris: List<Uri>) {
        lifecycleScope.launch {
            val names = withContext(Dispatchers.IO) { uris.map { IncomingFile.safeName(displayName(it)) } }
            showDialog(
                AlertDialog.Builder(this@IncomingFileActivity)
                    .setTitle(R.string.incoming_documents)
                    .setItems(names.toTypedArray()) { _, position -> open(uris[position]) }
                    .setPositiveButton(R.string.incoming_save_all) { _, _ -> saveAll(uris) }
                    .setNegativeButton(android.R.string.cancel) { _, _ -> finish() }
                    .setOnCancelListener { finish() }
            )
        }
    }

    private fun saveAll(uris: List<Uri>) {
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                uris.filterNot(::isPrivate).count { uri ->
                    runCatching {
                        val folder = LocalContentTools(applicationContext).createRootDir()
                        val incoming = receive(uri)
                        incoming.file.copyTo(IncomingFile.uniqueFile(folder, incoming.file.name))
                        incoming.file.delete()
                    }.onFailure { Log.e(TAG, "can't save the file", it) }.isSuccess
                }
            }
            toast(getString(R.string.incoming_saved_all, saved, uris.size))
            finish()
        }
    }

    // ---------------------------------------------------------------------------------
    // Saving what the editor changed

    private fun onEditorClosed(result: Intent?) {
        if (isOfVault) {
            setResult(RESULT_OK, result)
            return finish()
        }
        val changed = copy?.takeIf { isNew || result?.getBooleanExtra(EditorsContract.EXTRA_IS_MODIFIED, false) == true }
        val copies = result?.let {
            IntentCompat.getParcelableArrayListExtra(it, EditorsContract.EXTRA_SAVED_FILES, Uri::class.java)
        }.orEmpty()
        val renamed = RenamedDocument.of(result)
        lifecycleScope.launch {
            renamed?.follow(applicationContext, appComponent.recentDataSource)
            // Its cover may be another one
            HomeWidget.update(applicationContext)
            val target = original
            val isWritten = changed != null && target != null && write(changed, target)
            unsaved = ArrayList(listOfNotNull(changed.takeUnless { isWritten }) + copies)
            askToSave()
        }
    }

    private fun askToSave() {
        val document = unsaved.firstOrNull() ?: return finish()
        showDialog(
            AlertDialog.Builder(this)
                .setTitle(getString(R.string.incoming_save_title, displayName(document)))
                .setMessage(R.string.incoming_save_message)
                .setPositiveButton(R.string.incoming_save_choose) { _, _ -> chooseFolder(document) }
                .setNegativeButton(R.string.incoming_discard) { _, _ ->
                    unsaved.remove(document)
                    askToSave()
                }
                .setCancelable(false)
        )
    }

    private fun chooseFolder(document: Uri) {
        val name = displayName(document)
        val type = FileExtensions.fromExtension(name.substringAfterLast('.', "")).mimeType
        try {
            saver.launch(
                Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(type.ifEmpty { "application/octet-stream" })
                    .putExtra(Intent.EXTRA_TITLE, name)
            )
        } catch (_: ActivityNotFoundException) {
            fail(R.string.errors_unknown_error)
        }
    }

    private fun save(target: Uri) {
        val document = unsaved.firstOrNull() ?: return finish()
        lifecycleScope.launch {
            if (write(document, target)) {
                // Listed to open again, like the documents picked from clouds
                CloudRecents(this@IncomingFileActivity).add(target)
                toast(getString(R.string.incoming_saved))
                unsaved.remove(document)
            } else {
                toast(getString(R.string.incoming_save_failed))
            }
            askToSave()
        }
    }

    private suspend fun write(source: Uri, target: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val input = contentResolver.openInputStream(source) ?: throw IOException("no input")
            input.use {
                val output = contentResolver.openOutputStream(target, "wt") ?: throw IOException("no output")
                output.use { input.copyTo(it) }
            }
        }.onFailure { Log.e(TAG, "can't write the document", it) }.isSuccess
    }

    // ---------------------------------------------------------------------------------
    // The other app's file

    private fun inbox() = File(cacheDir, "incoming")

    private fun isPrivate(uri: Uri): Boolean = runCatching {
        val folders = listOfNotNull(dataDir, createDeviceProtectedStorageContext().dataDir, getExternalFilesDir(null)?.parentFile)
        IncomingFile.isPrivate(uri.scheme, uri.authority, uri.path, folders, "$packageName.asc.provider")
    }.getOrDefault(true)

    // Copies the file under a name that tells its format
    private fun receive(uri: Uri): Incoming {
        val folder = IncomingFile.newFolder(inbox())
        val received = File(folder, "received")
        val exportType = if (isVirtual(uri)) {
            CloudDocuments.exportType(contentResolver.getStreamTypes(uri, "*/*")?.toList()) ?: throw IOException("no format")
        } else {
            null
        }
        val input = if (exportType != null) {
            contentResolver.openTypedAssetFileDescriptor(uri, exportType, null)?.createInputStream()
        } else {
            contentResolver.openInputStream(uri)
        } ?: throw IOException("no input")
        input.use { received.outputStream().use { output -> input.copyTo(output) } }
        val name = displayName(uri)
        val types = listOf(exportType, contentResolver.getType(uri), intent.type)
        val type = types.firstOrNull { FileExtensions.fromMime(it.orEmpty()) != FileExtensions.UNKNOWN }
        // An export is in the format asked for, whatever its name says
        val extension = exportType?.let { FileExtensions.fromMime(it) }?.takeIf { it != FileExtensions.UNKNOWN }
            ?: IncomingFile.extension(name, type, received)
        val file = File(folder, if (extension == FileExtensions.UNKNOWN) IncomingFile.safeName(name) else IncomingFile.fileName(name, extension))
        if (!received.renameTo(file)) throw IOException("can't rename")
        return Incoming(file, extension, isExport = exportType != null)
    }

    // A document with no file of its own, like a Google Doc: the cloud app gives it in other formats
    private fun isVirtual(uri: Uri): Boolean = DocumentsContract.isDocumentUri(this, uri) && runCatching {
        contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_FLAGS), null, null, null)?.use { cursor ->
            cursor.moveToFirst() && (cursor.getInt(0) and DocumentsContract.Document.FLAG_VIRTUAL_DOCUMENT) != 0
        }
    }.getOrNull() == true

    private fun displayName(uri: Uri): String = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty()

    private fun isWritable(uri: Uri): Boolean =
        uri.scheme == ContentResolver.SCHEME_CONTENT && checkUriPermission(
            uri, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        ) == PackageManager.PERMISSION_GRANTED

    // ---------------------------------------------------------------------------------

    private var dialog: AlertDialog? = null

    private fun showDialog(builder: AlertDialog.Builder) {
        if (!isFinishing) dialog = builder.show()
    }

    private fun toast(text: String) = Toast.makeText(applicationContext, text, Toast.LENGTH_LONG).show()

    private fun fail(message: Int) {
        toast(getString(message))
        finish()
    }

    companion object {
        private val TAG = IncomingFileActivity::class.java.simpleName
        private const val SHARE_TO_UNLOCK = "UnlockPdfShareActivity"
        private const val SHARE_TO_MERGE = "MergePdfShareActivity"
        private const val STATE_STARTED = "started"
        private const val STATE_PASSCODE = "passcode"
        private const val STATE_NEW = "new"
        private const val STATE_COPY = "copy"
        private const val STATE_ORIGINAL = "original"
        private const val STATE_UNSAVED = "unsaved"
        private const val STATE_ASKING = "asking"

        /** Opens a document this app was given access to, such as one picked by the user. */
        fun show(context: Context, uri: Uri) {
            context.startActivity(Intent(context, IncomingFileActivity::class.java).setAction(Intent.ACTION_VIEW).setData(uri))
        }
    }
}
