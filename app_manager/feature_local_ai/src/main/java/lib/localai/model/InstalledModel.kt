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

        /** The one to use of [installed]: the one [chosen], or else the best. */
        fun active(installed: List<InstalledModel>, chosen: String?): InstalledModel? =
            installed.firstOrNull { it.id == chosen } ?: installed.lastOrNull { it.offered != null } ?: installed.lastOrNull()
    }
}
