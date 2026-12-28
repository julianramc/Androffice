package lib.home

/** A document that was opened, at an [address] (a path or a content: URI) from which it opens again. */
data class OpenedDocument(val address: String, val name: String, val openedAt: Long)

/** What to go on with: the documents opened last, each one once ([key] tells which it is). */
fun continueWith(opened: List<OpenedDocument>, most: Int = 10, key: (address: String) -> String): List<OpenedDocument> =
    opened.sortedByDescending { it.openedAt }.distinctBy { key(it.address) }.take(most)
