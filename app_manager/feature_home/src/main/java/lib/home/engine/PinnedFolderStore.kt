package lib.home.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import lib.home.FolderLook
import lib.home.PinnedFolders

/** Keeps the pinned folders and the app's access to them, which Android gives with its folder picker. */
class PinnedFolderStore(context: Context) {

    enum class Result { PINNED, FULL, NOT_ALLOWED }

    private val resolver = context.applicationContext.contentResolver
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    fun read(): PinnedFolders = PinnedFolders.decode(preferences.getString(KEY_FOLDERS, null))

    /** How folders are shown. */
    var look: FolderLook
        get() = FolderLook.decode(preferences.getString(KEY_LOOK, null))
        set(value) = preferences.edit().putString(KEY_LOOK, value.encode()).apply()

    /** Pins the folder that was picked, a tree of Android's picker. */
    fun pin(tree: Uri): Result {
        val folders = read()
        if (folders.isFull && !folders.isPinned(tree.toString())) return Result.FULL
        val readWrite = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        // Writing is kept where the app of the folder allows it, else only reading
        runCatching { resolver.takePersistableUriPermission(tree, readWrite) }
            .recoverCatching { resolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            .onFailure {
                Log.w(TAG, "can't keep the access to the folder", it)
                return Result.NOT_ALLOWED
            }
        write(folders.pinned(tree.toString(), name(tree)))
        return Result.PINNED
    }

    /** Pins a folder in a pinned one, which gives the access. */
    fun pinInside(folder: Uri, name: String): Result {
        val folders = read()
        if (folders.isFull && !folders.isPinned(folder.toString())) return Result.FULL
        write(folders.pinned(folder.toString(), name))
        return Result.PINNED
    }

    fun renamed(from: String, to: Uri, name: String) = write(read().renamed(from, to.toString(), name))

    fun unpin(uri: String) {
        val before = read()
        if (!before.isPinned(uri)) return
        val after = before.unpinned(uri)
        write(after)
        // The access goes with the last folder of the same tree
        val tree = treeOf(Uri.parse(uri)) ?: return
        if (after.list.any { treeOf(Uri.parse(it.uri)) == tree }) return
        resolver.persistedUriPermissions.filter { it.uri == tree }.forEach { permission ->
            val flags = (if (permission.isReadPermission) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0) or
                    (if (permission.isWritePermission) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)
            runCatching { resolver.releasePersistableUriPermission(tree, flags) }
        }
    }

    private fun write(folders: PinnedFolders) = preferences.edit().putString(KEY_FOLDERS, folders.encode()).apply()

    private fun treeOf(uri: Uri): Uri? = runCatching {
        DocumentsContract.buildTreeDocumentUri(uri.authority, DocumentsContract.getTreeDocumentId(uri))
    }.getOrNull()

    private fun name(tree: Uri): String = runCatching {
        val document = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        resolver.query(document, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: tree.lastPathSegment.orEmpty().substringAfterLast(':').substringAfterLast('/')

    private companion object {
        const val PREFERENCES = "pinned_folders"
        const val KEY_FOLDERS = "folders"
        const val KEY_LOOK = "look"
        val TAG: String = PinnedFolderStore::class.java.simpleName
    }
}
