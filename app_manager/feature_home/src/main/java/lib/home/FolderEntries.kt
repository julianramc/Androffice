package lib.home

import lib.toolkit.base.managers.tools.renamed
import java.text.Normalizer

/** A file or folder in a pinned folder, with the [id] and [type] its app gives, and what that app lets do with it. */
data class FolderEntry(
    val id: String,
    val name: String,
    val type: String,
    val date: Long = 0,
    val size: Long = 0,
    val canBeRenamed: Boolean = false,
    val canBeDeleted: Boolean = false
) {

    val isFolder: Boolean get() = type == FOLDER

    val kind: DocumentKind by lazy { DocumentKind.of(name, type) }

    /** Whether the app opens it. */
    val opens: Boolean get() = !isFolder && kind != DocumentKind.OTHER

    companion object {
        // DocumentsContract.Document.MIME_TYPE_DIR
        const val FOLDER = "vnd.android.document/directory"
    }
}

enum class FolderOrder { NAME, DATE }

/** How the folders are shown, the same for all of them: with covers or as a list, and in which order. */
data class FolderLook(val order: FolderOrder = FolderOrder.NAME, val isList: Boolean = false) {

    fun encode() = "${order.name} ${if (isList) LIST else GRID}"

    companion object {
        private const val LIST = "LIST"
        private const val GRID = "GRID"

        fun decode(text: String?): FolderLook {
            val (order, shape) = text?.split(' ')?.takeIf { it.size == 2 } ?: return FolderLook()
            return FolderLook(FolderOrder.entries.firstOrNull { it.name == order } ?: FolderOrder.NAME, isList = shape == LIST)
        }
    }
}

/** The folders and the documents the app opens, folders first. */
fun List<FolderEntry>.shown(order: FolderOrder): List<FolderEntry> {
    val byName = compareBy<FolderEntry, String>(NaturalOrder) { it.name }
    val wanted = when (order) {
        FolderOrder.NAME -> byName
        FolderOrder.DATE -> compareByDescending<FolderEntry> { it.date }.then(byName)
    }
    return filter { it.isFolder || it.opens }.sortedWith(compareByDescending<FolderEntry> { it.isFolder }.then(wanted))
}

/** "Name.extension", or with the first number that makes it different from the [others]. */
fun newName(name: String, extension: String, others: List<String>): String {
    val taken = others.map { it.lowercase() }.toSet()
    return generateSequence(1) { it + 1 }
        .map { if (it == 1) "$name.$extension" else "$name $it.$extension" }
        .first { it.lowercase() !in taken }
}

/** What a [typed] name does to the [entry] among the [others] of its folder. */
sealed class NewName {
    data class Taken(val name: String) : NewName()
    data class Renamed(val name: String) : NewName()
    data object Same : NewName()

    companion object {
        fun of(entry: FolderEntry, typed: String, others: List<FolderEntry>): NewName {
            // A folder's name has no extension: what comes after a dot can change too
            val name = if (entry.isFolder) renamed("${entry.name}$AS_FOLDER", "$typed$AS_FOLDER")?.removeSuffix(AS_FOLDER) else renamed(entry.name, typed)
            return when {
                name == null -> Same
                others.any { it.id != entry.id && it.name.equals(name, ignoreCase = true) } -> Taken(name)
                else -> Renamed(name)
            }
        }

        private const val AS_FOLDER = ".folder"
    }
}

/** Names as people order them: numbers by their value, accents and capitals make no difference. */
internal object NaturalOrder : Comparator<String> {

    private val PARTS = Regex("\\d+|\\D+")
    private val ACCENTS = Regex("\\p{M}+")

    override fun compare(a: String, b: String): Int {
        val first = parts(a)
        val second = parts(b)
        for (at in 0 until minOf(first.size, second.size)) {
            val order = compareParts(first[at], second[at])
            if (order != 0) return order
        }
        return (first.size - second.size).takeIf { it != 0 } ?: a.compareTo(b)
    }

    private fun parts(name: String) =
        PARTS.findAll(Normalizer.normalize(name, Normalizer.Form.NFD).replace(ACCENTS, "").lowercase()).map { it.value }.toList()

    private fun compareParts(a: String, b: String): Int {
        if (!a[0].isDigit() || !b[0].isDigit()) return a.compareTo(b)
        val x = a.trimStart('0')
        val y = b.trimStart('0')
        return if (x.length != y.length) x.length - y.length else x.compareTo(y)
    }
}
