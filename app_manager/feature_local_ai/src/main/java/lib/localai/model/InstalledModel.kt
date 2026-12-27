package lib.localai.model

import java.io.File

/**
 * A model on the device: one of the app's own ([offered]), or a file of the user. [id]: how the
 * settings call it. [isChatMl]: see [TaskFile].
 */
data class InstalledModel(
    val id: String,
    val name: String,
    val file: File,
    val maxTokens: Int,
    val isChatMl: Boolean,
    val offered: AiModel?
) {
    constructor(offered: AiModel, file: File) : this(offered.name, offered.name, file, offered.maxTokens, isChatMl = true, offered)

    constructor(file: File, maxTokens: Int, isChatMl: Boolean) :
        this("$OWN/${file.name}", file.nameWithoutExtension, file, maxTokens, isChatMl, offered = null)

    companion object {
        /** The folder of the user's models, within the one of all. */
        const val OWN = "own"

        private const val MAX_NAME = 80
        private val NOT_IN_NAMES = Regex("[^\\p{L}\\p{N} ._()+-]")

        /** The name for a file of the user, which was called [name] where it comes from. */
        fun fileName(name: String?): String {
            val end = "." + TaskFile.EXTENSION
            val start = name.orEmpty().removeSuffix(end).removeSuffix(end.uppercase()).replace(NOT_IN_NAMES, "_").trim()
            return start.take(MAX_NAME - end.length).ifEmpty { "model" } + end
        }

        /** The one to use of [installed]: the one [chosen], or else the best. */
        fun active(installed: List<InstalledModel>, chosen: String?): InstalledModel? =
            installed.firstOrNull { it.id == chosen } ?: installed.lastOrNull { it.offered != null } ?: installed.lastOrNull()
    }
}
