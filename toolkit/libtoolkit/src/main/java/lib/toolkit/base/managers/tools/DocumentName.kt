package lib.toolkit.base.managers.tools

private val FORBIDDEN = Regex("[/\\\\:*?\"<>|]+")
private val SPACES = Regex("[\\s\\p{Cntrl}]+")

// File systems take 255 bytes; the rest is room for "(1)" and the like
private const val MOST_BYTES = 240

/**
 * The file name for what was [typed] in place of the [current] name: with the same extension and
 * without what file names can't have. Null if that is no name or the one it has.
 */
fun renamed(current: String, typed: String): String? {
    val extension = current.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
    val wanted = typed.trim().let { if (extension.isNotEmpty() && it.endsWith(extension, ignoreCase = true)) it.dropLast(extension.length) else it }
    var name = wanted.replace(FORBIDDEN, "-").replace(SPACES, " ").trim().trimStart('.').trim()
    if (name.all { it == '-' || it == ' ' }) return null
    while ((name + extension).toByteArray().size > MOST_BYTES) name = name.dropLast(1)
    return (name + extension).takeIf { it != current }
}
