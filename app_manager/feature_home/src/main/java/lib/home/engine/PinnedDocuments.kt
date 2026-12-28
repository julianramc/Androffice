package lib.home.engine

import android.content.Context
import lib.toolkit.base.managers.covers.DocumentCovers

/** The documents that stay first on the first screen, known by their keys (DocumentAddress.key). */
class PinnedDocuments(context: Context) {

    private val preferences = context.applicationContext.getSharedPreferences("pinned_documents", Context.MODE_PRIVATE)
    private val addresses = DocumentCovers.addresses(context)

    fun read(): Set<String> = preferences.getStringSet(KEY, null).orEmpty().toSet()

    fun isPinned(address: String) = addresses.key(address) in read()

    fun set(address: String, pinned: Boolean) {
        val key = addresses.key(address)
        preferences.edit().putStringSet(KEY, if (pinned) read() + key else read() - key).apply()
    }

    /** The document [from] is now at [to]. */
    fun follow(from: String, to: String) {
        if (!isPinned(from)) return
        set(from, pinned = false)
        set(to, pinned = true)
    }

    private companion object {
        const val KEY = "documents"
    }
}
