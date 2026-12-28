package lib.toolkit.base.managers.covers

import java.io.File
import java.io.OutputStream
import kotlin.math.roundToInt

/**
 * A picture of a document's first page, and the [page] of its [pages] it was left at, from 1 (0: not
 * known). Left in a view without pages, [pages] is 0 and [page] how far down it was, of a thousand.
 */
class Cover(val file: File, val page: Int, val pages: Int) {

    val savedAt: Long get() = file.lastModified()

    /** Whether it tells where the reading was left: not for a single page or a spreadsheet. */
    val hasPlace: Boolean get() = page > 0 && pages != 1

    val progress: Float get() = progress(page, pages)

    companion object {
        private const val SHARES = 1000

        /** The [page] for how far down a view without pages is, from 0 to 1. */
        fun shareOf(progress: Float) = (progress * SHARES).roundToInt().coerceIn(0, SHARES)

        fun progress(page: Int, pages: Int): Float = when (pages) {
            0 -> page / SHARES.toFloat()
            1 -> 0f
            else -> page.toFloat() / pages
        }

        internal fun within(page: Int, pages: Int) = page.coerceIn(0, if (pages > 0) pages else SHARES)
    }
}

/**
 * The covers of the documents opened last, [most] at most, in a [directory] of the app's own. The
 * editor keeps a document's when it is left, and the app's lists show them. The place is in the
 * file's name, so both are replaced at once, and by the process of either editor window.
 */
class CoverStore(private val directory: File, private val most: Int = MOST) {

    /** The cover of the document with this [key] (DocumentAddress.key). */
    fun find(key: String): Cover? = covers().filter { it.first == key }.maxByOrNull { it.second.savedAt }?.second

    /** Keeps what [draw] writes as the document's cover; false, and nothing changes, if it can't. */
    fun keep(key: String, page: Int, pages: Int, draw: (OutputStream) -> Unit): Boolean {
        directory.mkdirs()
        val drawn = runCatching { File.createTempFile("cover", DRAWN, directory) }.getOrNull() ?: return false
        val isDrawn = runCatching { drawn.outputStream().use(draw) }.isSuccess
        val target = File(directory, "$key-${Cover.within(page, pages)}-${pages.coerceAtLeast(0)}$PICTURE")
        val before = covers().filter { it.first == key }.map { it.second.file }
        if (!isDrawn || !drawn.renameTo(target)) {
            drawn.delete()
            return false
        }
        before.filter { it != target }.forEach { it.delete() }
        covers().map { it.second }.sortedByDescending { it.savedAt }.drop(most).forEach { it.file.delete() }
        return true
    }

    /** The document has another key now: it was renamed. */
    fun move(from: String, to: String) {
        val cover = find(from)?.file ?: return
        if (from == to) return
        remove(to)
        cover.renameTo(File(directory, to + cover.name.removePrefix(from)))
        remove(from)
    }

    fun remove(key: String) = covers().filter { it.first == key }.forEach { it.second.file.delete() }

    fun clear() {
        directory.listFiles()?.forEach { it.delete() }
    }

    private fun covers(): List<Pair<String, Cover>> = directory.listFiles().orEmpty().mapNotNull { file ->
        NAME.matchEntire(file.name)?.destructured?.let { (key, page, pages) ->
            key to Cover(file, page.toIntOrNull() ?: 0, pages.toIntOrNull() ?: 0)
        }
    }

    companion object {
        const val DIRECTORY = "covers"
        private const val MOST = 120
        private const val PICTURE = ".webp"
        private const val DRAWN = ".drawn"
        private val NAME = Regex("([0-9a-f]{40})-(\\d+)-(\\d+)\\.webp")
    }
}
