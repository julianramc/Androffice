package lib.localai.model

import android.app.DownloadManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import lib.localai.R
import java.io.File
import java.io.InputStream

internal sealed interface ModelState {
    data object Missing : ModelState
    /** [waiting]: for the network or Wi-Fi. */
    data class Downloading(val bytes: Long, val waiting: Boolean) : ModelState
    /** The download is there, but not checked yet (see [ModelStore.finish]). */
    data object Downloaded : ModelState
    data object Ready : ModelState
}

/** What came out of loading a file of the user. */
internal enum class ImportResult { DONE, NOT_A_MODEL, NO_ROOM, FAILED }

/**
 * The models on the device: the app's own, which Android's download manager downloads, also while the
 * app is closed, and files of the user.
 */
internal class ModelStore(context: Context) {

    private val context = context.applicationContext
    private val downloads = context.getSystemService(DownloadManager::class.java)

    // Null while the shared storage isn't there
    private val folder get() = context.getExternalFilesDir(FOLDER)

    val settings = AiSettings(File(context.filesDir, "ai.properties"), "${Build.VERSION.INCREMENTAL} $LIBRARY")

    fun file(model: AiModel): File = File(folder, model.fileName)

    private val ownFolder get() = File(folder, InstalledModel.OWN)

    private fun part(model: AiModel) = File(folder, model.fileName + PART)

    /** The models that are there, the user's own ones last. */
    suspend fun installed(): List<InstalledModel> = withContext(Dispatchers.IO) {
        val offered = AiModel.entries.filter { file(it).length() == it.size }.map { InstalledModel(it, file(it)) }
        val own = ownFolder.listFiles { file -> file.extension == TaskFile.EXTENSION }.orEmpty().sorted()
            .mapNotNull { file -> TaskFile.read(file)?.let { InstalledModel(file, it.maxTokens, it.isChatMl) } }
        offered + own
    }

    /** The model to use, if there is one. */
    suspend fun active(): InstalledModel? = InstalledModel.active(installed(), settings.chosen)

    /** How the model does on this device's GPU: it's tried once, or [again]. */
    suspend fun checkGpu(model: InstalledModel, again: Boolean = false): GpuCheck = tryingGpu.withLock {
        val known = if (again) null else withContext(Dispatchers.IO) { settings.check(model.id) }
        known ?: GpuTrialProvider.tryOut(context, model).also { check ->
            withContext(Dispatchers.IO) { settings.save(model.id, check) }
            Log.i("ModelStore", "GPU with ${model.id}: $check")
        }
    }

    /** Whether the model's file is as it was when it came. Reads all of it. */
    fun isIntact(model: InstalledModel): Boolean =
        model.offered?.let { AiModel.isIntact(model.file, it.size, it.sha256) } ?: (TaskFile.read(model.file) != null)

    val isMetered get() = context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered

    /** For a model of that [size], and what MediaPipe prepares from it when it's used first: as much again. */
    fun hasRoom(size: Long) = (folder?.usableSpace ?: 0) > 2 * size + SPARE_BYTES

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
            forget(model.name, file(model))
        }
    }

    suspend fun delete(model: InstalledModel) {
        if (model.offered != null) delete(model.offered) else withContext(Dispatchers.IO) { forget(model.id, model.file) }
    }

    private fun forget(id: String, file: File) {
        file.delete()
        settings.forget(id)
        // What MediaPipe prepares from a model to load it faster can be as large as the model
        context.cacheDir.listFiles { cached -> cached.name.startsWith(file.name) }.orEmpty().forEach { it.deleteRecursively() }
    }

    /**
     * Copies the model the user picked, and chooses it. [onProgress] gets how much is done, from 0
     * to 1, or null if nobody knows.
     */
    suspend fun import(uri: Uri, onProgress: (Float?) -> Unit): ImportResult = withContext(Dispatchers.IO) {
        val (name, size) = describe(uri)
        if (!hasRoom(size ?: 0)) return@withContext ImportResult.NO_ROOM
        val target = File(ownFolder, InstalledModel.fileName(name))
        val part = File(ownFolder, target.name + PART)
        try {
            ownFolder.mkdirs()
            // Copies that were cut off with the app
            ownFolder.listFiles { file -> file.name.endsWith(PART) }.orEmpty().forEach { it.delete() }
            val isModel = context.contentResolver.openInputStream(uri)!!.use { input -> copy(input, part, size, onProgress) }
            if (!isModel) return@withContext ImportResult.NOT_A_MODEL
            onProgress(null)
            // One of the app's own, downloaded elsewhere
            val offered = AiModel.entries.firstOrNull { AiModel.isIntact(part, it.size, it.sha256) }
            if (offered == null && TaskFile.read(part) == null) return@withContext ImportResult.NOT_A_MODEL
            if (offered != null) delete(offered) else forget("${InstalledModel.OWN}/${target.name}", target)
            if (!part.renameTo(offered?.let(::file) ?: target)) return@withContext ImportResult.FAILED
            settings.chosen = offered?.name ?: "${InstalledModel.OWN}/${target.name}"
            ImportResult.DONE
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("ModelStore", "import", e)
            if (AssistantError.of(e, isModelThere = true) { true } == AssistantError.NO_ROOM) ImportResult.NO_ROOM else ImportResult.FAILED
        } finally {
            part.delete()
        }
    }

    // False if the file can't be a model, which its first bytes tell
    private suspend fun copy(input: InputStream, target: File, size: Long?, onProgress: (Float?) -> Unit): Boolean {
        target.outputStream().use { output ->
            val buffer = ByteArray(1 shl 20)
            var copied = 0L
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = input.readNBytesInto(buffer)
                if (copied == 0L && !TaskFile.mayStartWith(buffer.copyOf(minOf(read, 8)))) return false
                output.write(buffer, 0, read)
                copied += read
                onProgress(size?.takeIf { it > 0 }?.let { copied.toFloat() / it })
                if (read < buffer.size) return true
            }
        }
    }

    // Fills the buffer, unless the file ends before: providers may give less at a time
    private fun InputStream.readNBytesInto(buffer: ByteArray): Int {
        var filled = 0
        while (filled < buffer.size) {
            val read = read(buffer, filled, buffer.size - filled)
            if (read < 0) break
            filled += read
        }
        return filled
    }

    private fun describe(uri: Uri): Pair<String?, Long?> = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val name = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val size = cursor.getColumnIndex(OpenableColumns.SIZE)
            Pair(
                if (name < 0) null else cursor.getString(name),
                if (size < 0 || cursor.isNull(size)) null else cursor.getLong(size)
            )
        }
    }.getOrNull() ?: Pair(uri.lastPathSegment, null)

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
        // Another version may use the GPU better
        const val LIBRARY = "tasks-genai 0.10.35"
        val checking = Mutex()
        val tryingGpu = Mutex()
    }
}
