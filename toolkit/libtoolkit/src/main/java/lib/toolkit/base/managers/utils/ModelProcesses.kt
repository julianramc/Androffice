package lib.toolkit.base.managers.utils

/**
 * The processes in which the AI's models work, by what follows the package in their names. They have
 * nothing on the screen, and the app goes on if one ends by itself: it says so where it was used.
 */
object ModelProcesses {

    const val WORK = ":ai"
    const val GPU_TRIAL = ":gpu"

    fun isOne(name: String?): Boolean = name != null && ':' in name && ":" + name.substringAfter(':') in setOf(WORK, GPU_TRIAL)
}
