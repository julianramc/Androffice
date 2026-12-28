package lib.toolkit.base.managers.utils

/**
 * Documents of Google Drive, OneDrive and other apps that the user picks with Android's file picker.
 * The installed cloud app gives the document, so no account or OAuth key of this app is needed.
 */
object CloudDocuments {

    enum class App { GOOGLE_DRIVE, ONEDRIVE, DROPBOX, OTHER }

    private val APPS = mapOf(
        "com.google.android.apps.docs.storage" to App.GOOGLE_DRIVE,
        "com.google.android.apps.docs.storage.legacy" to App.GOOGLE_DRIVE,
        "com.microsoft.skydrive.content.StorageAccessProvider" to App.ONEDRIVE,
        "com.dropbox.product.android.dbapp.document_provider.documents" to App.DROPBOX,
    )

    // What the editors open, best first, for a cloud's own document that has no file (a Google Doc)
    private val EXPORT_TYPES = listOf(
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "application/vnd.oasis.opendocument.text",
        "application/vnd.oasis.opendocument.spreadsheet",
        "application/vnd.oasis.opendocument.presentation",
        "application/pdf",
        "application/rtf",
        "text/csv",
        "text/plain",
    )

    /** The cloud of a document, from the authority of its picker address. */
    fun app(authority: String?): App = APPS[authority] ?: App.OTHER

    /** Which of the types a cloud [offered] for its own document to ask for, as it wrote it; null if none opens. */
    fun exportType(offered: List<String>?): String? {
        val types = offered.orEmpty()
        return EXPORT_TYPES.firstNotNullOfOrNull { wanted -> types.firstOrNull { bare(it) == wanted } }
    }

    private fun bare(type: String) = type.substringBefore(';').trim().lowercase()
}

/** The documents picked from clouds, newest first, as kept between launches. */
class RecentCloudFiles(entries: List<Entry> = emptyList(), private val max: Int = MAX) {

    data class Entry(val uri: String, val name: String, val time: Long)

    val entries: List<Entry> = entries.take(max)

    fun opened(uri: String, name: String, time: Long): RecentCloudFiles {
        if (uri.isEmpty() || uri.any { it in BREAKS }) return this
        val entry = Entry(uri, name.map { if (it in BREAKS) ' ' else it }.joinToString(""), time)
        return RecentCloudFiles(listOf(entry) + entries.filter { it.uri != uri }, max)
    }

    /** The document [from] is now at [to] with another name; nothing changes if it isn't listed. */
    fun renamed(from: String, to: String, name: String): RecentCloudFiles {
        val place = entries.firstOrNull { it.uri == from } ?: return this
        val kept = opened(to, name, place.time).entries.first()
        return RecentCloudFiles(entries.filter { it.uri != to || it === place }.map { if (it === place) kept else it }, max)
    }

    fun removed(uri: String) = RecentCloudFiles(entries.filter { it.uri != uri }, max)

    fun encode(): String = entries.joinToString("\n") { "${it.time}\t${it.uri}\t${it.name}" }

    companion object {
        const val MAX = 20
        private val BREAKS = setOf('\t', '\n', '\r')

        fun decode(text: String?): RecentCloudFiles = RecentCloudFiles(
            text.orEmpty().lineSequence().mapNotNull { line ->
                val parts = line.split('\t', limit = 3)
                val time = parts.getOrNull(0)?.toLongOrNull()
                val uri = parts.getOrNull(1).orEmpty()
                if (parts.size < 3 || time == null || uri.isEmpty()) null else Entry(uri, parts[2], time)
            }.toList()
        )
    }
}
