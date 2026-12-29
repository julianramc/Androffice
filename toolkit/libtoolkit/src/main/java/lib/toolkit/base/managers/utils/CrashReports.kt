package lib.toolkit.base.managers.utils

import java.io.File

/**
 * The reports [CrashLog] keeps in [directory], a file for each. One that was shared stays, because
 * sharing may have ended nowhere: it isn't offered again by itself, and goes when the user deletes the
 * reports or newer ones take its place.
 */
internal class CrashReports(private val directory: File) {

    /** Those not shared yet, the newest first. */
    fun pending(): List<File> = all().filterNot { it.isShared }

    /** Also the ones that were shared. */
    fun all(): List<File> =
        directory.listFiles { file -> file.name.endsWith(EXTENSION) }.orEmpty().sortedWith(compareByDescending<File> { it.time }.thenByDescending { it.name })

    /** Whether the app stopped in one of [reports]; else it had a problem and went on. */
    fun haveCrash(reports: List<File>): Boolean = reports.any { it.name.startsWith(CRASH) }

    fun write(text: String, now: Long, isCrash: Boolean) {
        directory.mkdirs()
        val name = (if (isCrash) CRASH else PROBLEM) + now
        val file = generateSequence(0) { it + 1 }.map { File(directory, name + (if (it == 0) "" else "-$it") + EXTENSION) }.first { !it.exists() }
        file.writeText(text)
        (pending() + all().filter { it.isShared }).drop(MOST).forEach { it.delete() }
    }

    fun share(reports: List<File>) {
        reports.filterNot { it.isShared }.forEach { it.renameTo(File(directory, it.name.removeSuffix(EXTENSION) + SHARED + EXTENSION)) }
    }

    fun delete() = all().forEach { it.delete() }

    private val File.isShared get() = name.endsWith(SHARED + EXTENSION)

    private val File.time get() = name.substringAfter('-').takeWhile { it.isDigit() }.toLongOrNull() ?: 0

    private companion object {
        const val CRASH = "crash-"
        const val PROBLEM = "problem-"
        const val SHARED = "-shared"
        const val EXTENSION = ".txt"
        const val MOST = 5
    }
}
