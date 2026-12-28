package lib.home

/** A document that was opened, at an [address] (a path or a content: URI) from which it opens again. */
data class OpenedDocument(val address: String, val name: String, val openedAt: Long)

/**
 * What to go on with: the [pinned] documents (their keys) and then the ones opened last, each one
 * once ([key] tells which it is).
 */
fun continueWith(
    opened: List<OpenedDocument>, most: Int = 10, pinned: Set<String> = emptySet(), key: (address: String) -> String
): List<OpenedDocument> {
    val (first, others) = opened.sortedByDescending { it.openedAt }.distinctBy { key(it.address) }.partition { key(it.address) in pinned }
    return first + others.take((most - first.size).coerceAtLeast(0))
}
