package lib.home.engine

import android.content.Context
import lib.home.LabelColor
import lib.home.Labels
import lib.toolkit.base.managers.covers.DocumentCovers

/** The color labels of documents and folders, by their addresses (a path or a content: URI). */
class DocumentLabels(context: Context) {

    private val preferences = context.applicationContext.getSharedPreferences("document_labels", Context.MODE_PRIVATE)
    private val addresses = DocumentCovers.addresses(context)

    fun read(): Labels = Labels.decode(preferences.getString(KEY, null))

    fun key(address: String): String = addresses.key(address)

    fun of(address: String): LabelColor? = read().of(key(address))

    fun set(address: String, color: LabelColor?) = write(read().labelled(key(address), color))

    /** The document [from] is now at [to]. */
    fun follow(from: String, to: String) = write(read().moved(key(from), key(to)))

    private fun write(labels: Labels) = preferences.edit().putString(KEY, labels.encode()).apply()

    private companion object {
        const val KEY = "labels"
    }
}
