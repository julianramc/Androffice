package lib.home.provider

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Point
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.webkit.MimeTypeMap
import lib.home.DocumentKind
import lib.home.R
import lib.toolkit.base.managers.covers.DocumentCovers
import lib.toolkit.base.managers.tools.LocalContentTools
import java.io.File
import java.io.FileNotFoundException

/**
 * The documents kept in this app in Android's file picker, so that any app can attach, open and save
 * them there. Off until the person turns it on ([allow]): then Android knows of it.
 */
class AndrofficeDocuments : DocumentsProvider() {

    private val tree: DocumentTree
        get() = DocumentTree(File(LocalContentTools.getDir(app)).apply { mkdirs() })

    private val app: Context get() = checkNotNull(context)

    override fun onCreate() = true

    override fun queryRoots(projection: Array<out String>?): Cursor = MatrixCursor(projection ?: ROOT).apply {
        newRow()
            .add(Root.COLUMN_ROOT_ID, ROOT_ID)
            .add(Root.COLUMN_DOCUMENT_ID, "/")
            .add(Root.COLUMN_TITLE, app.applicationInfo.loadLabel(app.packageManager))
            .add(Root.COLUMN_ICON, app.applicationInfo.icon)
            .add(Root.COLUMN_FLAGS, Root.FLAG_LOCAL_ONLY or Root.FLAG_SUPPORTS_CREATE or Root.FLAG_SUPPORTS_IS_CHILD or Root.FLAG_SUPPORTS_RECENTS or Root.FLAG_SUPPORTS_SEARCH)
    }

    override fun queryDocument(id: String, projection: Array<out String>?): Cursor = MatrixCursor(projection ?: DOCUMENT).apply { put(file(id)) }

    override fun queryChildDocuments(parent: String, projection: Array<out String>?, order: String?): Cursor = MatrixCursor(projection ?: DOCUMENT).apply {
        val tree = tree
        tree.children(parent).forEach { put(it, tree) }
        setNotificationUri(app.contentResolver, DocumentsContract.buildChildDocumentsUri(authority(app), parent))
    }

    override fun queryRecentDocuments(root: String, projection: Array<out String>?): Cursor = MatrixCursor(projection ?: DOCUMENT).apply {
        val tree = tree
        tree.latest(MOST).forEach { put(it, tree) }
    }

    override fun querySearchDocuments(root: String, query: String, projection: Array<out String>?): Cursor = MatrixCursor(projection ?: DOCUMENT).apply {
        val tree = tree
        tree.search(query, MOST).forEach { put(it, tree) }
    }

    override fun isChildDocument(parent: String, id: String) = tree.isInside(parent, id)

    override fun getDocumentType(id: String) = typeOf(file(id))

    override fun openDocument(id: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor =
        ParcelFileDescriptor.open(file(id), ParcelFileDescriptor.parseMode(mode))

    // Its first page, if the editor kept it
    override fun openDocumentThumbnail(id: String, size: Point?, signal: CancellationSignal?): AssetFileDescriptor {
        val cover = coverOf(file(id)) ?: throw FileNotFoundException(id)
        return AssetFileDescriptor(ParcelFileDescriptor.open(cover, ParcelFileDescriptor.MODE_READ_ONLY), 0, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    override fun createDocument(parent: String, type: String, name: String): String {
        val tree = tree
        val created = tree.newFile(parent, name) ?: throw FileNotFoundException(parent)
        val isMade = if (type == Document.MIME_TYPE_DIR) created.mkdir() else created.createNewFile()
        if (!isMade) throw FileNotFoundException(name)
        changed(parent)
        return tree.idOf(created)
    }

    override fun renameDocument(id: String, name: String): String {
        val tree = tree
        val file = file(id)
        val parent = tree.idOf(checkNotNull(file.parentFile))
        val renamed = tree.newFile(parent, name)
        if (id == "/" || renamed == null || !file.renameTo(renamed)) throw FileNotFoundException(id)
        changed(parent)
        return tree.idOf(renamed)
    }

    override fun deleteDocument(id: String) {
        val file = file(id)
        val parent = tree.idOf(checkNotNull(file.parentFile))
        if (id == "/" || !file.deleteRecursively()) throw FileNotFoundException(id)
        revokeDocumentPermission(id)
        changed(parent)
    }

    private fun file(id: String): File = tree.file(id) ?: throw FileNotFoundException(id)

    private fun changed(parent: String) = app.contentResolver.notifyChange(DocumentsContract.buildChildDocumentsUri(authority(app), parent), null)

    private fun coverOf(file: File): File? =
        DocumentCovers.store(app).find(DocumentCovers.addresses(app).key(file.path))?.file

    private fun typeOf(file: File): String = when {
        file.isDirectory -> Document.MIME_TYPE_DIR
        else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "application/octet-stream"
    }

    private fun MatrixCursor.put(file: File, tree: DocumentTree = this@AndrofficeDocuments.tree) {
        val id = tree.idOf(file)
        var flags = if (file.isDirectory) Document.FLAG_DIR_SUPPORTS_CREATE else Document.FLAG_SUPPORTS_WRITE
        if (id != "/") flags = flags or Document.FLAG_SUPPORTS_DELETE or Document.FLAG_SUPPORTS_RENAME
        if (file.isFile && DocumentKind.of(file.name) != DocumentKind.OTHER && coverOf(file) != null) flags = flags or Document.FLAG_SUPPORTS_THUMBNAIL
        newRow()
            .add(Document.COLUMN_DOCUMENT_ID, id)
            .add(Document.COLUMN_DISPLAY_NAME, if (id == "/") app.getString(R.string.home_provider_folder) else file.name)
            .add(Document.COLUMN_MIME_TYPE, typeOf(file))
            .add(Document.COLUMN_LAST_MODIFIED, file.lastModified())
            .add(Document.COLUMN_SIZE, if (file.isFile) file.length() else null)
            .add(Document.COLUMN_FLAGS, flags)
    }

    companion object {
        private const val ROOT_ID = "documents"
        private const val MOST = 64
        private val ROOT = arrayOf(Root.COLUMN_ROOT_ID, Root.COLUMN_DOCUMENT_ID, Root.COLUMN_TITLE, Root.COLUMN_ICON, Root.COLUMN_FLAGS)
        private val DOCUMENT = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_SIZE, Document.COLUMN_FLAGS
        )

        private fun authority(context: Context) = "${context.packageName}.documents"

        private fun component(context: Context) = ComponentName(context, AndrofficeDocuments::class.java)

        fun isAllowed(context: Context): Boolean =
            context.packageManager.getComponentEnabledSetting(component(context)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

        fun allow(context: Context, isAllowed: Boolean) {
            // Asked while it's still there
            val roots = DocumentsContract.buildRootsUri(authority(context))
            context.packageManager.setComponentEnabledSetting(
                component(context),
                if (isAllowed) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
            context.contentResolver.notifyChange(roots, null)
        }
    }
}
