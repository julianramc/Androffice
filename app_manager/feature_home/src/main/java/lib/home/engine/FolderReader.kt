package lib.home.engine

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import lib.home.FolderEntry
import lib.home.newName
import lib.toolkit.base.managers.utils.FileUtils
import java.io.IOException
import java.io.InputStream
import java.util.Locale

/** What is in the folders pinned from Android's picker, in the phone or a cloud app. */
class FolderReader(context: Context) {

    private val context = context.applicationContext
    private val resolver: ContentResolver = this.context.contentResolver

    /** [isLoading]: a cloud app gave what it has and is getting the rest. */
    class Listing(val entries: List<FolderEntry>, val isLoading: Boolean)

    /** The documents and folders in a [folder], a tree or a document in a tree. */
    fun list(folder: Uri): Listing {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, idOf(folder))
        val cursor = resolver.query(children, COLUMNS, null, null, null) ?: throw IOException("no answer")
        return cursor.use {
            val entries = buildList {
                while (cursor.moveToNext()) {
                    add(
                        FolderEntry(
                            id = cursor.getString(0) ?: continue,
                            name = cursor.getString(1).orEmpty(),
                            type = cursor.getString(2).orEmpty(),
                            date = if (cursor.isNull(3)) 0 else cursor.getLong(3),
                            size = if (cursor.isNull(4)) 0 else cursor.getLong(4),
                            canBeRenamed = cursor.getInt(5) and Document.FLAG_SUPPORTS_RENAME != 0,
                            canBeDeleted = cursor.getInt(5) and Document.FLAG_SUPPORTS_DELETE != 0
                        )
                    )
                }
            }
            Listing(entries, cursor.extras?.getBoolean(DocumentsContract.EXTRA_LOADING) == true)
        }
    }

    fun uriOf(folder: Uri, entry: FolderEntry): Uri = DocumentsContract.buildDocumentUriUsingTree(folder, entry.id)

    /** An empty document in the [folder], whose [others] have their names; or one like the [template]. */
    fun create(
        folder: Uri, name: String, extension: String, type: String, others: List<String>, template: () -> InputStream = { empty(extension) }
    ): Uri {
        val parent = DocumentsContract.buildDocumentUriUsingTree(folder, idOf(folder))
        val created = DocumentsContract.createDocument(resolver, parent, type, newName(name, extension, others)) ?: throw IOException("not created")
        runCatching { write(created, template) }.onFailure {
            // Nothing half made stays in the folder
            runCatching { DocumentsContract.deleteDocument(resolver, created) }
            throw it
        }
        return created
    }

    fun createFolder(folder: Uri, name: String) {
        val parent = DocumentsContract.buildDocumentUriUsingTree(folder, idOf(folder))
        DocumentsContract.createDocument(resolver, parent, FolderEntry.FOLDER, name) ?: throw IOException("not created")
    }

    /** Where the document or folder is with its new [name]. */
    fun rename(document: Uri, name: String): Uri = DocumentsContract.renameDocument(resolver, document, name) ?: document

    fun delete(document: Uri) {
        if (!DocumentsContract.deleteDocument(resolver, document)) throw IOException("not deleted")
    }

    fun write(document: Uri, template: () -> InputStream) {
        val output = resolver.openOutputStream(document, "wt") ?: throw IOException("no output")
        output.use { template().use { input -> input.copyTo(it) } }
    }

    private fun empty(extension: String): InputStream =
        context.assets.open("templates/" + FileUtils.getTemplates(context, Locale.getDefault().language, ".$extension"))

    private fun idOf(folder: Uri): String =
        if (DocumentsContract.isDocumentUri(context, folder)) DocumentsContract.getDocumentId(folder) else DocumentsContract.getTreeDocumentId(folder)

    private companion object {
        val COLUMNS = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_SIZE,
            Document.COLUMN_FLAGS
        )
    }
}
