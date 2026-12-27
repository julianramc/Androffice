package lib.localai.model

import android.app.ActivityManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.concurrent.thread

/**
 * Tries a model on the GPU ([GpuTrial]) in a process of its own (see AndroidManifest.xml): on some
 * devices the GPU's driver ends the process it's used from. The app asks with [tryOut].
 */
class GpuTrialProvider : ContentProvider() {

    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val context = context ?: return null
        val file = File(extras?.getString(FILE) ?: return null)
        val model = InstalledModel(file, extras.getInt(MAX_TOKENS), extras.getBoolean(IS_CHAT_ML))
        // A driver that hangs is one that fails
        thread(isDaemon = true) {
            Thread.sleep(MAX_MS)
            Process.killProcess(Process.myPid())
        }
        val check = runBlocking { GpuTrial({ LocalModel(context, model, it) }, SystemClock::elapsedRealtime).run() }
        return Bundle().apply { putString(CHECK, check.toString()) }
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0

    companion object {
        private const val PROCESS = ":gpu"
        private const val AUTHORITY = ".localai.gpu"
        private const val FILE = "file"
        private const val MAX_TOKENS = "maxTokens"
        private const val IS_CHAT_ML = "isChatMl"
        private const val CHECK = "check"
        private const val MAX_MS = 300_000L

        /** One at a time. Takes from seconds to minutes: it loads the model twice. */
        suspend fun tryOut(context: Context, model: InstalledModel): GpuCheck = coroutineScope {
            val check = async(Dispatchers.IO) { ask(context, model) }
            try {
                check.await()
            } finally {
                // Also if this was cancelled. Its memory is needed for what comes next
                end(context)
            }
        }

        private fun ask(context: Context, model: InstalledModel): GpuCheck {
            val request = Bundle().apply {
                putString(FILE, model.file.path)
                putInt(MAX_TOKENS, model.maxTokens)
                putBoolean(IS_CHAT_ML, model.isChatMl)
            }
            // An unstable client: this process stays if the other one dies, and only gets an exception
            val answer = runCatching {
                context.contentResolver.acquireUnstableContentProviderClient(context.packageName + AUTHORITY)?.use { it.call("try", null, request) }
            }.getOrNull()
            return answer?.getString(CHECK)?.let(GpuCheck::of) ?: GpuCheck.Failed
        }

        private fun end(context: Context) {
            val name = context.packageName + PROCESS
            context.getSystemService(ActivityManager::class.java).runningAppProcesses.orEmpty()
                .filter { it.processName == name }
                .forEach { Process.killProcess(it.pid) }
        }
    }
}
