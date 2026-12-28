package lib.editors.gbase.draft

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * What documents were before they were saved over, on this device only: each save keeps the file it
 * replaces, so that it can be brought back.
 *
 * The versions of a document are found by its contents, as [DraftStore]'s drafts: they stay with a
 * file that was renamed, moved or downloaded again. A document's folder in [root] has its versions,
 * named by the time they were replaced and their extension, and an empty file named after the
 * contents it has now. All of it runs on one thread at a time.
 */
class VersionStore(
    private val root: File, private val maxBytes: Long = MAX_BYTES, private val now: () -> Long = System::currentTimeMillis
) {

    /** The file as it was until [replacedAt] (ms). */
    data class Version(val file: File, val replacedAt: Long) {
        val size get() = file.length()
    }

    /**
     * [before] is being replaced by [after]. Saves soon after each other keep one version, the first:
     * what the document was when the work on it began; [always] keeps this one too. Returns whether
     * [before] is kept.
     */
    fun keep(before: File, after: File, extension: String, always: Boolean = false): Boolean {
        val old = DraftStore.key(before) ?: return false
        val new = DraftStore.key(after) ?: return false
        if (old == new || before.length() == 0L) return false
        val folder = folderOf(old) ?: File(root, old).takeIf { it.isDirectory || it.mkdirs() } ?: return false
        val time = now()
        val last = versionsIn(folder).firstOrNull()
        val soon = !always && last != null && time - last.replacedAt in 0 until TimeUnit.MINUTES.toMillis(MINUTES_APART)
        val kept = !soon && before.length() <= maxBytes / 2 && runCatching {
            val copy = File(folder, "$time.${extension.lowercase().filter(Char::isLetterOrDigit).ifEmpty { "bin" }}")
            before.copyTo(copy, overwrite = true)
            true
        }.getOrDefault(false)
        setCurrent(folder, new)
        tidy(folder)
        return kept
    }

    /** The versions of the document that has [file]'s contents now, the newest first. */
    fun of(file: File): List<Version> = DraftStore.key(file)?.let(::folderOf)?.let(::versionsIn).orEmpty()

    /** Forgets the versions of the document that has [file]'s contents now. */
    fun forget(file: File) {
        DraftStore.key(file)?.let(::folderOf)?.deleteRecursively()
    }

    // Two documents that became the same have the versions of the one saved last
    private fun folderOf(key: String): File? = folders().filter { File(it, key + CURRENT).isFile }.maxByOrNull { File(it, key + CURRENT).lastModified() }

    private fun folders() = root.listFiles().orEmpty().filter { it.isDirectory }

    private fun setCurrent(folder: File, key: String) {
        folder.listFiles().orEmpty().filter { it.name.endsWith(CURRENT) }.forEach { it.delete() }
        runCatching { File(folder, key + CURRENT).apply { createNewFile() }.setLastModified(now()) }
    }

    private fun versionsIn(folder: File) = folder.listFiles().orEmpty().mapNotNull { file ->
        file.name.substringBefore('.').toLongOrNull()?.takeIf { !file.name.endsWith(CURRENT) }?.let { Version(file, it) }
    }.sortedByDescending { it.replacedAt }

    private fun tidy(saved: File) {
        val oldest = now() - TimeUnit.DAYS.toMillis(DAYS)
        val all = folders().flatMap { folder ->
            versionsIn(folder).filterIndexed { index, version ->
                (index < MOST && version.replacedAt >= oldest).also { if (!it) version.file.delete() }
            }
        }.sortedByDescending { it.replacedAt }
        var bytes = 0L
        for (version in all) {
            bytes += version.size
            if (bytes > maxBytes) version.file.delete()
        }
        folders().filter { it != saved && versionsIn(it).isEmpty() }.forEach { it.deleteRecursively() }
    }

    companion object {
        /** Of each document. */
        const val MOST = 20
        const val DAYS = 60L
        const val MINUTES_APART = 10L
        const val MAX_BYTES = 300L * 1024 * 1024
        private const val CURRENT = ".now"
    }
}
