package lib.home

/**
 * The folders on the first screen, in the order they were pinned: of the phone, a memory or any
 * cloud app installed, chosen with Android's picker. The app has access to them until they're unpinned.
 */
class PinnedFolders(val list: List<Folder> = emptyList()) {

    data class Folder(val uri: String, val name: String)

    val isFull: Boolean get() = list.size >= MAX

    fun isPinned(uri: String) = list.any { it.uri == uri }

    fun pinned(uri: String, name: String): PinnedFolders {
        if (uri.isEmpty() || uri.any { it in BREAKS }) return this
        val folder = Folder(uri, name.map { if (it in BREAKS) ' ' else it }.joinToString("").trim())
        return when {
            isPinned(uri) -> PinnedFolders(list.map { if (it.uri == uri) folder else it })
            isFull -> this
            else -> PinnedFolders(list + folder)
        }
    }

    fun renamed(from: String, to: String, name: String) =
        PinnedFolders(list.map { if (it.uri == from) PinnedFolders().pinned(to, name).list.firstOrNull() ?: it else it })

    fun unpinned(uri: String) = PinnedFolders(list.filter { it.uri != uri })

    fun encode(): String = list.joinToString("\n") { "${it.uri}\t${it.name}" }

    companion object {
        const val MAX = 24
        private val BREAKS = setOf('\t', '\n', '\r')

        fun decode(text: String?) = PinnedFolders(
            text.orEmpty().lineSequence().mapNotNull { line ->
                line.split('\t', limit = 2).takeIf { it.size == 2 && it[0].isNotEmpty() }?.let { (uri, name) -> Folder(uri, name) }
            }.take(MAX).toList()
        )
    }
}
