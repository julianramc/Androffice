package lib.editors.gbase.clipboard

import java.io.File
import java.util.UUID

/**
 * What was copied last in either window, whole: sdkjs' format, which doesn't fit in Android's
 * clipboard, and the pictures it names. The clipboard has its id ([put]), so that it is pasted only
 * while the clipboard still holds that copy. The windows are processes of their own that share [root].
 */
class CopyStore(private val root: File) {

    /** [pictures] are files by their names in the document [source] it was copied in. */
    class Copy(val internal: String, val source: String, val pictures: Map<String, File>) {

        /**
         * Copies the pictures into [directory], the images of [document], under names of their own there.
         * Returns the new names by the old ones; none in the document they are of.
         */
        fun bringPictures(document: String, directory: File): Map<String, String> {
            if (document == source) return emptyMap()
            return pictures.mapNotNull { (name, file) ->
                val copy = File(directory, "pasted_${UUID.randomUUID()}.${file.extension}")
                runCatching { file.copyTo(copy) }.getOrNull()?.let { name to copy.name }
            }.toMap()
        }
    }

    /** Keeps a copy instead of the last; null when it can't be written. [images] has the [pictures] it names. */
    fun put(internal: String, source: String, images: File, pictures: List<String>): String? {
        val id = UUID.randomUUID().toString()
        val folder = File(root, "$id$WRITING")
        val done = runCatching {
            check(folder.mkdirs())
            File(folder, INTERNAL).writeText(internal)
            val kept = pictures.filter { isName(it) && File(images, it).isFile }.distinct()
            kept.forEachIndexed { i, name -> File(images, name).copyTo(File(folder, pictureFile(i, name))) }
            File(folder, ABOUT).writeText((listOf(source) + kept).joinToString("\n"))
            // Whole for the other window from the moment it has its name
            check(folder.renameTo(File(root, id)))
        }.isSuccess
        root.listFiles().orEmpty().filter { !done && it == folder || done && it.name != id && !it.name.endsWith(WRITING) }
            .forEach { it.deleteRecursively() }
        return id.takeIf { done }
    }

    /** The copy with this id, if it is still the last. The id comes from the clipboard: any app can write there. */
    fun get(id: String): Copy? {
        if (!ID.matches(id)) return null
        val folder = File(root, id)
        return runCatching {
            val about = File(folder, ABOUT).readText().split("\n")
            val pictures = about.drop(1).mapIndexed { i, name -> name to File(folder, pictureFile(i, name)) }.toMap()
            Copy(File(folder, INTERNAL).readText(), about.first(), pictures)
        }.getOrNull()
    }

    private fun isName(name: String) = name.isNotBlank() && name.none { it == '/' || it == '\\' || it == '\n' } && name != ".."

    private fun pictureFile(index: Int, name: String) = "picture$index.${name.substringAfterLast('.', "png")}"

    private companion object {
        val ID = Regex("[0-9a-f-]{36}")
        const val WRITING = ".new"
        const val INTERNAL = "internal"
        const val ABOUT = "about"
    }
}
