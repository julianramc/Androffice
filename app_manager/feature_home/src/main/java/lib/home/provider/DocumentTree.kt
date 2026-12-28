package lib.home.provider

import lib.toolkit.base.managers.utils.IncomingFile
import java.io.File

/**
 * The files under the [root] folder for other apps, each with an id: its path from there, "/" the
 * folder itself. Nothing out of the folder can be reached, nor what is hidden in it.
 */
internal class DocumentTree(root: File) {

    private val root: File = root.canonicalFile

    fun idOf(file: File): String = "/" + file.canonicalFile.relativeTo(root).invariantSeparatorsPath

    /** Null if there is none that can be shown. */
    fun file(id: String): File? {
        if (!id.startsWith("/")) return null
        val file = File(root, id.drop(1)).canonicalFile
        return file.takeIf { it.exists() && isShown(it) && idOf(it) == id }
    }

    fun children(id: String): List<File> = file(id)?.listFiles().orEmpty().filter { isShown(it.canonicalFile) }

    fun isInside(parent: String, id: String) = id.startsWith(if (parent == "/") parent else "$parent/")

    fun latest(most: Int): List<File> = files().sortedByDescending { it.lastModified() }.take(most).toList()

    fun search(text: String, most: Int): List<File> = files().filter { it.name.contains(text.trim(), ignoreCase = true) }.take(most).toList()

    /** A file that isn't there yet, in the [folder]; null if that is no folder. */
    fun newFile(folder: String, name: String): File? =
        file(folder)?.takeIf { it.isDirectory }?.let { IncomingFile.uniqueFile(it, IncomingFile.safeName(name.trimStart('.'))) }

    private fun files(): Sequence<File> = root.walkTopDown().onEnter { it == root || isShown(it) }.filter { it.isFile && isShown(it.canonicalFile) }

    private fun isShown(file: File) = file == root || file.startsWith(root) && file.relativeTo(root).path.split(File.separatorChar).none { it.startsWith('.') }
}
