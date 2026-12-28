package app.editors.manager.ui.fragments.main

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import app.editors.manager.R
import app.editors.manager.ui.activities.main.IncomingFileActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.toolkit.base.managers.tools.FileExtensions
import lib.toolkit.base.managers.utils.ActivitiesUtils
import lib.toolkit.base.managers.utils.CloudDocuments
import lib.toolkit.base.managers.utils.RecentCloudFiles
import java.io.File
import java.io.IOException

/**
 * Opens a document of Google Drive, OneDrive or another app with Android's file picker, in which the
 * installed cloud apps show their files, and saves copies of documents there. It needs no account in
 * this app and no OAuth keys, and the editor saves to the picked document. The app keeps its access
 * to the picked documents, so they are listed to open again. Create it with the [fragment], as it
 * registers for results.
 */
class CloudFilePicker(private val fragment: Fragment, private val onMessage: (message: Int) -> Unit) {

    private val context: Context get() = fragment.requireContext()

    private val picker = fragment.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { opened(it) }
    }

    // The local file whose copy is being saved
    private var copyOf: File? = null

    private val saver = fragment.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val file = copyOf
        copyOf = null
        val target = result.data?.data
        if (file != null && target != null) saveCopy(file, target)
    }

    /** Lets the user open a document they opened before, or pick one. */
    fun open() {
        val recents = CloudRecents(context).read().entries
        if (recents.isEmpty()) return pick()
        val names = recents.map { entry -> label(entry) }
        AlertDialog.Builder(context)
            .setTitle(R.string.cloud_recent_title)
            .setItems(names.toTypedArray()) { _, position -> reopen(recents[position]) }
            .setPositiveButton(R.string.cloud_recent_pick) { _, _ -> pick() }
            .setNeutralButton(R.string.cloud_recent_clear) { _, _ ->
                CloudRecents(context).clear()
                onMessage(R.string.cloud_recent_cleared)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** Lets the user save a copy of [file] in Google Drive, OneDrive or another app. */
    fun saveCopyOf(file: File) {
        copyOf = file
        val type = FileExtensions.fromExtension(file.extension).mimeType.ifEmpty { "application/octet-stream" }
        try {
            saver.launch(
                Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(type)
                    .putExtra(Intent.EXTRA_TITLE, file.name)
            )
            Toast.makeText(context, R.string.cloud_save_hint, Toast.LENGTH_LONG).show()
        } catch (_: ActivityNotFoundException) {
            copyOf = null
            onMessage(R.string.errors_unknown_error)
        }
    }

    private fun pick() {
        try {
            picker.launch(arrayOf(ActivitiesUtils.PICKER_NO_FILTER))
            Toast.makeText(context, R.string.cloud_picker_hint, Toast.LENGTH_LONG).show()
        } catch (_: ActivityNotFoundException) {
            onMessage(R.string.errors_unknown_error)
        }
    }

    private fun opened(uri: Uri) {
        CloudRecents(context).add(uri)
        IncomingFileActivity.show(context, uri)
    }

    private fun reopen(entry: RecentCloudFiles.Entry) {
        val uri = Uri.parse(entry.uri)
        val store = CloudRecents(context)
        if (store.canRead(uri)) {
            store.add(uri, entry.name)
            IncomingFileActivity.show(context, uri)
        } else {
            store.remove(uri)
            onMessage(R.string.cloud_recent_gone)
            pick()
        }
    }

    private fun saveCopy(file: File, target: Uri) {
        val appContext = context.applicationContext
        fragment.lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val output = appContext.contentResolver.openOutputStream(target, "wt") ?: throw IOException("no output")
                    output.use { file.inputStream().use { input -> input.copyTo(it) } }
                }.onFailure { Log.e(TAG, "can't save the copy", it) }.isSuccess
            }
            if (saved) CloudRecents(appContext).add(target, file.name)
            onMessage(if (saved) R.string.cloud_save_done else R.string.incoming_save_failed)
        }
    }

    private fun label(entry: RecentCloudFiles.Entry): String {
        val app = when (CloudDocuments.app(Uri.parse(entry.uri).authority)) {
            CloudDocuments.App.GOOGLE_DRIVE -> R.string.storage_select_google_drive
            CloudDocuments.App.ONEDRIVE -> R.string.storage_select_one_drive
            CloudDocuments.App.DROPBOX -> R.string.storage_select_drop_box
            CloudDocuments.App.OTHER -> null
        }
        return if (app == null) entry.name else "${entry.name} · ${context.getString(app)}"
    }

    private companion object {
        val TAG: String = CloudFilePicker::class.java.simpleName
    }
}

/**
 * The cloud documents the user picked, newest first. The app keeps its access to each while it is
 * listed, and gives it back when it leaves the list: Android allows an app only so many.
 */
class CloudRecents(context: Context) {

    private val context = context.applicationContext
    private val preferences = this.context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    fun read(): RecentCloudFiles = RecentCloudFiles.decode(preferences.getString(KEY_RECENT, null))

    fun add(uri: Uri, name: String? = null) {
        keepAccess(uri)
        val before = read()
        val after = before.opened(uri.toString(), name ?: displayName(uri), System.currentTimeMillis())
        write(before, after)
    }

    /** The document [from] is now [to], after renaming it in the editor. */
    fun renamed(from: Uri, to: Uri, name: String) {
        val before = read()
        if (before.entries.none { it.uri == from.toString() }) return
        keepAccess(to)
        write(before, before.renamed(from.toString(), to.toString(), name))
    }

    fun remove(uri: Uri) {
        val before = read()
        write(before, before.removed(uri.toString()))
    }

    fun clear() {
        val before = read()
        write(before, RecentCloudFiles())
    }

    /** Its own access or the one of its pinned folder. */
    fun canRead(uri: Uri): Boolean = PackageManager.PERMISSION_GRANTED ==
            context.checkUriPermission(uri, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_READ_URI_PERMISSION)

    /** Whether the access lasts: the document was picked, or it's in a pinned folder. */
    fun keepsAccess(uri: Uri): Boolean {
        val kept = context.contentResolver.persistedUriPermissions
        if (kept.any { it.uri == uri }) return true
        val tree = runCatching { DocumentsContract.buildTreeDocumentUri(uri.authority, DocumentsContract.getTreeDocumentId(uri)) }.getOrNull()
        return tree != null && kept.any { it.uri == tree }
    }

    private fun write(before: RecentCloudFiles, after: RecentCloudFiles) {
        preferences.edit().putString(KEY_RECENT, after.encode()).apply()
        val kept = after.entries.map { it.uri }.toSet()
        before.entries.filter { it.uri !in kept }.forEach { releaseAccess(Uri.parse(it.uri)) }
    }

    // Writing is kept where the cloud allows it, else only reading
    private fun keepAccess(uri: Uri) {
        val resolver = context.contentResolver
        val readWrite = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { resolver.takePersistableUriPermission(uri, readWrite) }
            .recoverCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            .onFailure { Log.w(TAG, "can't keep the access", it) }
    }

    private fun releaseAccess(uri: Uri) {
        val resolver = context.contentResolver
        resolver.persistedUriPermissions.filter { it.uri == uri }.forEach { permission ->
            val flags = (if (permission.isReadPermission) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0) or
                    (if (permission.isWritePermission) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)
            runCatching { resolver.releasePersistableUriPermission(uri, flags) }
        }
    }

    private fun displayName(uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty()

    private companion object {
        const val PREFERENCES = "cloud_documents"
        const val KEY_RECENT = "recent"
        val TAG: String = CloudRecents::class.java.simpleName
    }
}
