package app.editors.manager.managers.tools

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import app.documents.core.database.datasource.RecentDataSource
import app.documents.core.model.cloud.Recent
import app.editors.manager.ui.fragments.main.CloudRecents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lib.home.engine.DocumentLabels
import lib.home.engine.PinnedDocuments
import lib.toolkit.base.managers.covers.DocumentCovers
import lib.toolkit.base.managers.utils.EditorsContract
import java.io.File

/** A document that got another name, in the editor or in its folder: it stays in the lists of the ones opened, with its new name. */
class RenamedDocument(private val from: String, private val to: Uri) {

    suspend fun follow(context: Context, recents: RecentDataSource) = withContext(Dispatchers.IO) {
        runCatching {
            PinnedDocuments(context).follow(from, to.toString())
            DocumentLabels(context).follow(from, to.toString())
            val addresses = DocumentCovers.addresses(context)
            DocumentCovers.store(context).move(addresses.key(from), addresses.key(to.toString()))
            val file = addresses.path(to.toString())?.let(::File)
            val old = addresses.path(from)
            if (file != null && old != null) recents.getRecentList().firstOrNull { it.isLocal && addresses.path(it.path) == old }?.let { recent ->
                recents.deleteRecent(recent)
                recents.insertOrUpdate(Recent(path = file.path, name = file.name, size = recent.size, date = recent.date))
            }
            val name = file?.name ?: context.contentResolver.query(to, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            if (name != null) CloudRecents(context).renamed(Uri.parse(from), to, name)
        }.onFailure { Log.w("RenamedDocument", "can't follow the document", it) }
    }

    companion object {
        /** The renamed document of an editor's [result]; null if it has the name it had. */
        fun of(result: Intent?): RenamedDocument? {
            val from = result?.getStringExtra(EditorsContract.EXTRA_RENAMED_FROM) ?: return null
            return RenamedDocument(from, result.data ?: return null)
        }
    }
}
