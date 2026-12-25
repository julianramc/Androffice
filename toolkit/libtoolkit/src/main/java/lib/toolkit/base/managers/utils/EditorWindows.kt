package lib.toolkit.base.managers.utils

import android.content.Context
import android.content.Intent
import java.io.File
import java.io.RandomAccessFile
import java.net.URLDecoder
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException

/**
 * The windows documents are edited in, one in each: the engine has one document in a process, so
 * the second window's activities run in another process (android:process in the editors'
 * manifests), with files of their own.
 */
enum class EditorWindow(val key: String) {
    FIRST("first"), SECOND("second");

    /** The activity of an editor ([EditorsContract.EDITOR_DOCUMENTS], ...) for this window. */
    fun className(editor: String): String = if (this == FIRST) editor else SECOND_ACTIVITIES[editor] ?: editor

    private companion object {
        val SECOND_ACTIVITIES = mapOf(
            EditorsContract.EDITOR_DOCUMENTS to EditorsContract.EDITOR_DOCUMENTS_SECOND,
            EditorsContract.EDITOR_CELLS to EditorsContract.EDITOR_CELLS_SECOND,
            EditorsContract.EDITOR_SLIDES to EditorsContract.EDITOR_SLIDES_SECOND,
            EditorsContract.PDF to EditorsContract.PDF_SECOND
        )
    }
}

/**
 * Which windows have a document, as all processes see it: each holds the lock of a file in
 * [folder] while it has one. The system lets go of it if the process ends in any way.
 */
class EditorWindowLocks(private val folder: File) {

    sealed class Choice {
        data class Free(val window: EditorWindow) : Choice()
        object AlreadyOpen : Choice()
        object None : Choice()
    }

    private class Held(val channel: FileChannel, val lock: FileLock, val owners: MutableSet<Any>)

    private fun lockFile(window: EditorWindow) = File(folder, "${window.key}.lock")
    private fun nameFile(window: EditorWindow) = File(folder, "${window.key}.document")

    /** The window has the [document] (its address) now, by its activity ([owner]); false if another process has it. */
    fun hold(window: EditorWindow, owner: Any, document: String): Boolean = synchronized(held) {
        folder.mkdirs()
        val path = lockFile(window).absolutePath
        val own = held[path]
        if (own != null) {
            own.owners += owner
        } else {
            val channel = RandomAccessFile(path, "rw").channel
            val lock = channel.lockNow()
            if (lock == null) {
                channel.close()
                return false
            }
            held[path] = Held(channel, lock, mutableSetOf(owner))
        }
        nameFile(window).writeText(address(document))
        true
    }

    /** The [owner] has no document any more. */
    fun release(window: EditorWindow, owner: Any) {
        synchronized(held) {
            val path = lockFile(window).absolutePath
            val own = held[path] ?: return
            own.owners -= owner
            if (own.owners.isNotEmpty()) return
            held -= path
            nameFile(window).delete()
            own.lock.release()
            own.channel.close()
        }
    }

    fun isOpen(window: EditorWindow): Boolean = synchronized(held) {
        val file = lockFile(window)
        // This process' own: opening and closing the file again would let go of its lock
        if (file.absolutePath in held) return true
        if (!file.exists()) return false
        RandomAccessFile(file, "rw").channel.use { channel ->
            val lock = channel.lockNow() ?: return true
            lock.release()
            false
        }
    }

    /** The address of the window's document, null without one. */
    fun documentIn(window: EditorWindow): String? =
        if (isOpen(window)) runCatching { nameFile(window).readText() }.getOrNull() else null

    /** Where the [document] opens: in a window without one, the first if it can be. "" for one without an address. */
    fun choose(document: String): Choice {
        if (document.isNotEmpty() && EditorWindow.entries.any { documentIn(it) == address(document) }) return Choice.AlreadyOpen
        return EditorWindow.entries.firstOrNull { !isOpen(it) }?.let { Choice.Free(it) } ?: Choice.None
    }

    private fun FileChannel.lockNow(): FileLock? = try {
        tryLock()
    } catch (_: OverlappingFileLockException) {
        null
    }

    companion object {
        // By their files' paths, for the whole process
        private val held = mutableMapOf<String, Held>()

        private const val STORAGE = "/storage/emulated/0/"
        private val DOCUMENT = Regex("content://com\\.android\\.(externalstorage|providers\\.downloads)\\.documents/(?:tree/[^/]+/)?document/([^/?#]+)")

        /** The path of the phone's file at a [uri], the same for the file and for Android's file picker; other uris as they are. */
        fun address(uri: String): String {
            val document = DOCUMENT.matchEntire(uri)
            val path = when {
                uri.startsWith("file://") -> decode(uri.removePrefix("file://"))
                document != null -> {
                    val (volume, name) = decode(document.groupValues[2]).split(':', limit = 2).takeIf { it.size == 2 } ?: return uri
                    when {
                        volume == "raw" -> name
                        document.groupValues[1] != "externalstorage" -> return uri
                        volume == "primary" -> STORAGE + name
                        else -> "/storage/$volume/$name"
                    }
                }
                else -> return uri
            }
            return if (path.startsWith("/sdcard/")) STORAGE + path.removePrefix("/sdcard/") else path
        }

        // Of a uri: + is a plus sign there
        private fun decode(text: String): String =
            runCatching { URLDecoder.decode(text.replace("+", "%2B"), "UTF-8") }.getOrDefault(text)
    }
}

object EditorWindows {

    fun locks(context: Context) = EditorWindowLocks(File(context.filesDir, "editor-windows"))

    /** Sends the [intent] for an editor to a window without a document; it isn't changed if there is none ([EditorWindowLocks.Choice.Free] otherwise). */
    fun choose(context: Context, intent: Intent): EditorWindowLocks.Choice {
        val choice = locks(context).choose(intent.data?.toString().orEmpty())
        val editor = intent.component?.className
        if (choice is EditorWindowLocks.Choice.Free && editor != null) intent.setClassName(context, choice.window.className(editor))
        return choice
    }
}
