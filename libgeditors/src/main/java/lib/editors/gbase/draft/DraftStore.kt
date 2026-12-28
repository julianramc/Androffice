package lib.editors.gbase.draft

import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Changes to a file that weren't saved into it: when the editor is left for another app, which may
 * end it, they are kept here instead of replacing the file nobody asked to replace.
 *
 * Drafts belong to the file's contents ([key]), so they are found again however it is opened; both
 * windows (processes) share [root]. They go when they are saved or discarded, or after [DAYS] days.
 */
class DraftStore(private val root: File, private val now: () -> Long = System::currentTimeMillis) {

    /** The document with its changes, and when it was kept (ms). */
    class Draft(val file: File, val keptAt: Long)

    /** Keeps what [write] writes (true if it did) for the file with [key], in place of its last draft. */
    fun keep(key: String, write: (File) -> Boolean): Boolean {
        if (!KEY.matches(key) || !(root.isDirectory || root.mkdirs())) return false
        val writing = File(root, "$key$WRITING")
        val kept = runCatching {
            writing.delete()
            write(writing) && writing.length() > 0 && writing.setLastModified(now()) && writing.renameTo(File(root, key))
        }.getOrDefault(false)
        if (!kept) writing.delete()
        tidy()
        return kept
    }

    fun find(key: String): Draft? =
        File(root, key).takeIf { KEY.matches(key) && it.isFile }?.let { Draft(it, it.lastModified()) }

    fun remove(key: String) {
        if (KEY.matches(key)) File(root, key).delete()
    }

    private fun tidy() {
        val drafts = root.listFiles().orEmpty().filter { KEY.matches(it.name) }.sortedByDescending { it.lastModified() }
        val oldest = now() - TimeUnit.DAYS.toMillis(DAYS.toLong())
        drafts.filterIndexed { index, file -> index >= MOST || file.lastModified() < oldest }.forEach { it.delete() }
    }

    companion object {
        const val MOST = 10
        const val DAYS = 30
        private const val WRITING = ".new"
        private val KEY = Regex("[0-9a-f]{64}")

        /** What tells a file from others: its contents. Null if it can't be read. */
        fun key(file: File): String? = runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(1 shl 16)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }
}
