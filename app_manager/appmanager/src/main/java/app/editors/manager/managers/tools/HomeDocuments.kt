package app.editors.manager.managers.tools

import android.content.Context
import android.net.Uri
import app.documents.core.database.datasource.RecentDataSource
import app.editors.manager.ui.fragments.main.CloudRecents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lib.home.OpenedDocument
import lib.home.continueWith
import lib.home.engine.PinnedDocuments
import lib.home.engine.PinnedFolderStore
import lib.home.ui.HomeState
import lib.home.ui.WorkItem
import lib.toolkit.base.managers.covers.DocumentCovers
import lib.toolkit.base.managers.tools.DocumentShortcuts
import java.io.File

/** What the first screen shows: the documents opened last, of the device and of cloud apps, and the pinned folders. */
class HomeDocuments(context: Context, private val recents: RecentDataSource) {

    private val context = context.applicationContext

    suspend fun read(): HomeState = withContext(Dispatchers.IO) {
        val addresses = DocumentCovers.addresses(context)
        val covers = DocumentCovers.store(context)
        val clouds = CloudRecents(context)
        val pinned = PinnedDocuments(context).read()
        val shortcuts = DocumentShortcuts(context)
        val local = recents.getRecentList().filter { it.isLocal }
        val opened = local.filter { exists(it.path, clouds) }.map { OpenedDocument(it.path, it.name, it.date) } +
                clouds.read().entries.filter { exists(it.uri, clouds) }.map { OpenedDocument(it.uri, it.name, it.time) }
        HomeState(
            documents = continueWith(opened, pinned = pinned, key = addresses::key).map { document ->
                val cover = covers.find(addresses.key(document.address))
                WorkItem(
                    address = document.address,
                    name = document.name,
                    openedAt = document.openedAt,
                    page = cover?.page ?: 0,
                    pages = cover?.pages ?: 0,
                    coverAt = cover?.savedAt ?: 0,
                    isPinned = addresses.key(document.address) in pinned,
                    canBeIcon = shortcuts.canPin(document.address)
                )
            },
            folders = PinnedFolderStore(context).read().list
        )
    }

    private fun exists(address: String, clouds: CloudRecents) =
        if (address.startsWith("content:")) clouds.canRead(Uri.parse(address)) else File(address).exists()
}
