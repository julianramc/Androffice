package lib.editors.gbase.ui.activities

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.content.FileProvider
import lib.toolkit.base.managers.covers.DocumentCovers
import java.io.File

/** Renames the document that is open: a file on the device, or a document of another app that allows it. */
internal class DocumentRenamer(private val context: Context) {

    sealed class Result {
        /** Where the document is now. */
        class Renamed(val uri: Uri) : Result()
        object NameTaken : Result()
        object Failed : Result()
    }

    private val addresses = DocumentCovers.addresses(context)

    fun canRename(uri: Uri): Boolean = when {
        addresses.isCopy(uri.toString()) -> false
        isDocument(uri) -> runCatching {
            context.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_FLAGS), null, null, null)?.use { cursor ->
                cursor.moveToFirst() && cursor.getInt(0) and DocumentsContract.Document.FLAG_SUPPORTS_RENAME != 0
            }
        }.getOrNull() == true
        else -> file(uri)?.let { it.canWrite() && it.parentFile?.canWrite() == true } == true
    }

    fun rename(uri: Uri, name: String): Result = runCatching {
        if (isDocument(uri)) {
            // The app of the document says where it is then, or that it's in the same place
            return@runCatching Result.Renamed(DocumentsContract.renameDocument(context.contentResolver, uri, name) ?: uri)
        }
        val file = file(uri) ?: return@runCatching Result.Failed
        val target = File(file.parentFile, name)
        // Only capitals changed: it's the same file on the phone's storage
        if (target.exists() && !target.name.equals(file.name, ignoreCase = true)) return@runCatching Result.NameTaken
        if (!file.renameTo(target)) return@runCatching Result.Failed
        MediaScannerConnection.scanFile(context, arrayOf(file.path, target.path), null, null)
        Result.Renamed(if (uri.scheme == "content") FileProvider.getUriForFile(context, "${context.packageName}.asc.provider", target) else Uri.fromFile(target))
    }.getOrElse {
        Log.w("EditorViewer", "can't rename the document", it)
        Result.Failed
    }

    private fun isDocument(uri: Uri) = uri.scheme == "content" && DocumentsContract.isDocumentUri(context, uri)

    private fun file(uri: Uri): File? = addresses.path(uri.toString())?.let(::File)?.takeIf { it.isFile }
}
