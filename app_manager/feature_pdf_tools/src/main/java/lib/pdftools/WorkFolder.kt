package lib.pdftools

import lib.toolkit.base.managers.utils.IncomingFile
import java.io.Closeable
import java.io.File
import java.util.UUID

/**
 * Where a screen has its copies while it's open, in the cache. They may be of private documents,
 * so what a screen left because the app was closed under it goes with the next one of its [kind].
 */
internal class WorkFolder(cache: File, kind: String) : Closeable {

    val folder: File

    init {
        val parent = File(cache, kind)
        synchronized(open) {
            parent.listFiles()?.filter { it !in open }?.forEach { it.deleteRecursively() }
            folder = File(parent, UUID.randomUUID().toString()).apply { mkdirs() }
            open += folder
        }
    }

    override fun close() {
        synchronized(open) { open -= folder }
        folder.deleteRecursively()
    }

    private companion object {
        val open = mutableSetOf<File>()
    }
}

/** What is given to another app, in the cache too: it reads it later, when its screen may be gone. */
internal object SharedFiles {

    private const val KIND = "pdf-share"
    private const val KEEP_MS = 60 * 60 * 1000L

    /** Copies of the files under their names, in place of the ones given before. */
    fun put(cache: File, files: List<Pair<File, String>>): List<File> {
        val folder = File(cache, KIND)
        val next = File(cache, "$KIND-next").apply { deleteRecursively(); mkdirs() }
        // One of them may be of the ones given before
        val names = files.map { (file, name) -> file.copyTo(IncomingFile.uniqueFile(next, IncomingFile.safeName(name))).name }
        folder.deleteRecursively()
        next.renameTo(folder)
        return names.map { File(folder, it) }
    }

    /** Those of a while ago. */
    fun forget(cache: File, now: Long = System.currentTimeMillis()) {
        val folder = File(cache, KIND)
        if (folder.lastModified() < now - KEEP_MS) folder.deleteRecursively()
    }
}

/** Whether it's a PDF, whatever it's called. Readers accept a few bytes before its signature. */
internal fun File.isPdf(): Boolean {
    val start = ByteArray(1024)
    val count = inputStream().use { it.read(start) }
    return String(start, 0, count.coerceAtLeast(0), Charsets.ISO_8859_1).contains("%PDF-")
}
