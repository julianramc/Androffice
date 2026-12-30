package lib.localai.model

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.provider.Settings
import android.system.Os
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * The folder "ModelosIA" of the phone's storage: a model is there once, and all AI apps read it where
 * it is. The rules each app keeps are in docs/modelo-compartido.md of the root repository; ElectrIA
 * has the same ones.
 */
object SharedModels {

    const val FOLDER = "ModelosIA"
    const val EXTENSION = "gguf"

    /** Asks the other AI apps for the memory of their engine. */
    const val RELEASE = "modelosia.accion.LIBERAR_MOTOR"
    // What they answer
    const val NOTHING = 0
    const val RELEASED = 1
    const val BUSY = 2

    private const val PART = ".parte"
    private val IN_STORAGE = Regex("^/(?:storage/emulated|data/media|mnt/[a-z_]+/\\d+/emulated)/\\d+/(.+)$")
    private const val ANSWER_S = 8L
    private val NAME = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,120}\\.$EXTENSION")
    private val NOT_IN_NAMES = Regex("[^A-Za-z0-9._-]")

    /** Since Android 11 an app reads what another one stored if the user lets it use all files. */
    val isPossible get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    val isAllowed get() = isPossible && Environment.isExternalStorageManager()

    /** Null if it can't be used. Made if it's missing. */
    fun folder(): File? {
        if (!isAllowed) return null
        return File(Environment.getExternalStorageDirectory(), FOLDER).takeIf { it.isDirectory || it.mkdirs() }
    }

    /** Android's screens where the user allows it: this app's, and the one of all apps for phones without it. */
    fun permissionScreens(context: Context): List<Intent> = if (!isPossible) emptyList() else listOf(
        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + context.packageName)),
        Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
    )

    /** What is being copied begins with a dot and ends otherwise, so that no app takes it for a model. */
    fun isName(name: String): Boolean = NAME.matches(name)

    /** The name for a file called [name] that every app takes. */
    fun fileName(name: String?): String {
        val start = name.orEmpty().replace(Regex("(?i)\\.$EXTENSION$"), "").replace(NOT_IN_NAMES, "-").trimStart('.', '_', '-')
        return start.take(115).ifEmpty { "model" } + ".$EXTENSION"
    }

    fun isModel(file: File): Boolean = runCatching {
        file.inputStream().use { input -> ByteArray(4).let { input.read(it) == 4 && isModel(it) } }
    }.getOrDefault(false)

    /** Whether a file that starts with [bytes] is one. */
    fun isModel(bytes: ByteArray): Boolean = bytes.size >= 4 && String(bytes, 0, 4, Charsets.ISO_8859_1) == "GGUF"

    /** The models in the [folder], those of any app. */
    fun list(folder: File?): List<File> = folder?.listFiles { file -> isName(file.name) }.orEmpty().sorted().filter(::isModel)

    /** The file itself of what the user picked, if it's in the phone's storage: whichever app shows it, once open it tells where it is. */
    fun fileOf(context: Context, uri: Uri): File? {
        if (!isAllowed) return null
        return runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { opened ->
                val path = pathInStorage(Os.readlink("/proc/self/fd/${opened.fd}")) ?: return null
                File(Environment.getExternalStorageDirectory(), path).takeIf { it.isFile && it.length() == opened.statSize }
            }
        }.getOrNull()
    }

    /** Where in the phone's storage a file is, which processes see at different places. Null if it's not in there. */
    internal fun pathInStorage(path: String): String? = IN_STORAGE.find(path)?.groupValues?.get(1)?.takeUnless { it.startsWith("Android/data/") }

    /**
     * Stores what [input] has as [target]: nobody sees half of it, and one that is there stays, as
     * another app may be using it. With the [sha256] expected, anything else is refused. [app]: whose
     * copy it is. Gives the SHA-256, or null if it was refused.
     */
    fun store(input: InputStream, target: File, app: String, sha256: String? = null, onBytes: (Long) -> Unit = {}): String? {
        val part = File(target.parentFile, ".${target.name}.$app$PART")
        try {
            val sum = sum(input, part, onBytes)
            if (sha256 != null && sum != sha256 || !isModel(part) || target.exists() || !part.renameTo(target)) return null
            return sum
        } finally {
            part.delete()
        }
    }

    /**
     * Makes [target] the only copy of the app's [own] model. That one is only deleted when the other
     * was read again and is the same. False if nothing was changed.
     */
    fun move(own: File, target: File, app: String, onBytes: (Long) -> Unit = {}): Boolean {
        if (target.exists()) {
            if (target.length() != own.length() || sum(own.inputStream(), onBytes = onBytes) != sum(target.inputStream())) return false
        } else {
            val sum = store(own.inputStream(), target, app, onBytes = onBytes) ?: return false
            if (sum(target.inputStream()) != sum) {
                target.delete()
                return false
            }
        }
        return own.delete()
    }

    /** The SHA-256 of [input], which is also written into [copy], if there is one. */
    fun sum(input: InputStream, copy: File? = null, onBytes: (Long) -> Unit = {}): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val output = copy?.outputStream()
        output.use {
            input.use {
                val buffer = ByteArray(1 shl 20)
                var done = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                    output?.write(buffer, 0, read)
                    done += read
                    onBytes(done)
                }
            }
            output?.fd?.sync()
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Asks the other AI apps to free the memory of their models: two of them don't fit. Not for the
     * main thread. [BUSY] if one is answering, and keeps it.
     */
    fun releaseOthers(context: Context): Int {
        val worst = AtomicInteger(NOTHING)
        val others = context.packageManager.queryBroadcastReceivers(Intent(RELEASE), 0)
            .mapNotNull { it.activityInfo }.filter { it.packageName != context.packageName }
        if (others.isEmpty()) return NOTHING
        val thread = HandlerThread("release-others").apply { start() }
        try {
            others.forEach { other ->
                val answered = CountDownLatch(1)
                val result = object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        worst.accumulateAndGet(resultCode, ::maxOf)
                        answered.countDown()
                    }
                }
                context.sendOrderedBroadcast(
                    Intent(RELEASE).setComponent(ComponentName(other.packageName, other.name)).addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
                    null, result, Handler(thread.looper), NOTHING, null, null
                )
                // One that doesn't answer doesn't stop this one
                answered.await(ANSWER_S, TimeUnit.SECONDS)
            }
        } finally {
            thread.quitSafely()
        }
        return worst.get()
    }
}
