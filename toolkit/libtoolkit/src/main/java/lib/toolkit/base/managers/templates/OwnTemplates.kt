package lib.toolkit.base.managers.templates

import android.content.Context
import lib.toolkit.base.managers.utils.IncomingFile
import java.io.File
import java.io.OutputStream

/** A document that the person saved to start others from. */
class OwnTemplate(val file: File, val picture: File?) {
    val name: String get() = file.nameWithoutExtension
    val extension: String get() = file.extension
}

/** The person's own templates: documents in a [directory] of the app's, each with a picture of its first page. */
class OwnTemplates(private val directory: File) {

    constructor(context: Context) : this(File(context.applicationContext.filesDir, DIRECTORY))

    /** The newest first. */
    fun list(): List<OwnTemplate> = directory.listFiles().orEmpty()
        .filter { it.isFile && !it.name.endsWith(PICTURE) }
        .sortedByDescending { it.lastModified() }
        .map { file -> OwnTemplate(file, pictureOf(file).takeIf { it.isFile }) }

    /** Keeps a copy of the [document], with the picture that [draw] writes if it can. */
    fun add(name: String, extension: String, document: File, draw: (OutputStream) -> Unit): OwnTemplate? = runCatching {
        val title = titleOf(name) ?: return null
        directory.mkdirs()
        val file = document.copyTo(IncomingFile.uniqueFile(directory, "$title.$extension"))
        file.setLastModified(System.currentTimeMillis())
        val picture = pictureOf(file)
        if (runCatching { picture.outputStream().use(draw) }.isFailure) picture.delete()
        OwnTemplate(file, picture.takeIf { it.isFile })
    }.getOrNull()

    /** False if there is another one with that name, or it can't have it. */
    fun rename(template: OwnTemplate, name: String): Boolean {
        val target = File(directory, "${titleOf(name) ?: return false}.${template.extension}")
        if (target.exists() || !template.file.renameTo(target)) return false
        template.picture?.renameTo(pictureOf(target))
        return true
    }

    fun remove(template: OwnTemplate) {
        template.file.delete()
        pictureOf(template.file).delete()
    }

    private fun pictureOf(file: File) = File(directory, file.name + PICTURE)

    private fun titleOf(name: String): String? = name.replace(NOT_IN_NAMES, "-").trim().take(LONGEST).ifEmpty { null }

    private companion object {
        const val DIRECTORY = "own_templates"
        const val PICTURE = ".webp"
        const val LONGEST = 80
        val NOT_IN_NAMES = Regex("[/\\\\:*?\"<>|\\p{Cntrl}]")
    }
}
