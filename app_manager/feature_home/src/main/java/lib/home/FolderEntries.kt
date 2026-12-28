package lib.home

import java.text.Normalizer

/** A file or folder in a pinned folder, with the [id] and [type] its app gives. */
data class FolderEntry(val id: String, val name: String, val type: String, val date: Long = 0, val size: Long = 0) {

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
