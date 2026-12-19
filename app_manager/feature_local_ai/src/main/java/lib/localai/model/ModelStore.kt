package lib.localai.model

import android.app.DownloadManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import lib.localai.R
import java.io.File

internal sealed interface ModelState {
    data object Missing : ModelState
    /** [waiting]: for the network or Wi-Fi. */
    data class Downloading(val bytes: Long, val waiting: Boolean) : ModelState
    /** The download is there, but not checked yet (see [ModelStore.finish]). */
    data object Downloaded : ModelState
    data object Ready : ModelState
}

/** The models on the device. Android's download manager downloads them, also while the app is closed. */
internal class ModelStore(context: Context) {

    private val context = context.applicationContext
    private val downloads = context.getSystemService(DownloadManager::class.java)

    // Null while the shared storage isn't there
    private val folder get() = context.getExternalFilesDir(FOLDER)

    fun file(model: AiModel): File = File(folder, model.fileName)

    private fun part(model: AiModel) = File(folder, model.fileName + PART)

    /** The best model that is there. */
    fun ready(): AiModel? = AiModel.entries.lastOrNull { file(it).length() == it.size }

    val isMetered get() = context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered

    fun hasRoom(model: AiModel) = (folder?.usableSpace ?: 0) > model.size + SPARE_BYTES

    suspend fun state(model: AiModel): ModelState = withContext(Dispatchers.IO) {
        if (file(model).length() == model.size) return@withContext ModelState.Ready
        val download = find(model) ?: return@withContext ModelState.Missing
        when (download.status) {
            DownloadManager.STATUS_SUCCESSFUL -> ModelState.Downloaded
            DownloadManager.STATUS_FAILED -> {
                delete(model)
                ModelState.Missing
            }
            else -> ModelState.Downloading(download.bytes, download.status != DownloadManager.STATUS_RUNNING)
        }
    }

    suspend fun download(model: AiModel, overMetered: Boolean) {
        delete(model)
        withContext(Dispatchers.IO) {
            downloads.enqueue(
                DownloadManager.Request(Uri.parse(model.url))
                    .setTitle(context.getString(R.string.ai_download_title))
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                    .setAllowedOverMetered(overMetered)
                    .setAllowedOverRoaming(false)
                    .setDestinationInExternalFilesDir(context, FOLDER, model.fileName + PART)
            )
        }
    }

    /** Checks the download; false if it was damaged, and is gone. */
    suspend fun finish(model: AiModel): Boolean = withContext(Dispatchers.IO) {
        checking.withLock {
            if (file(model).length() == model.size) return@withLock true
            val accepted = AiModel.accept(part(model), file(model), model.size, model.sha256)
            find(model)?.let { downloads.remove(it.id) }
            accepted
        }
    }

    suspend fun delete(model: AiModel) {
        withContext(Dispatchers.IO) {
            find(model)?.let { downloads.remove(it.id) }
            part(model).delete()
            file(model).delete()
        }
    }

    private class Download(val id: Long, val status: Int, val bytes: Long)

    private fun find(model: AiModel): Download? = downloads.query(DownloadManager.Query())?.use { cursor ->
        val uri = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_URI)
        while (cursor.moveToNext()) {
            if (cursor.getString(uri) != model.url) continue
            return@use Download(
                cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)),
                cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            )
        }
        null
    }

    private companion object {
        // Left out of backups (the app's backup_rules.xml and data_extraction_rules.xml)
        const val FOLDER = "models"
        const val PART = ".part"
        const val SPARE_BYTES = 300_000_000L
        val checking = Mutex()
    }
}
