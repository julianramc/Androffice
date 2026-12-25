package lib.editors.gbase.clipboard

import java.util.Base64

/** What fits in Android's clipboard (1 MB a transaction, characters taking two bytes), with room to spare. */
const val CLIP_ROOM = 400_000

class EmbeddedPicture(val mime: String, val bytes: ByteArray)

/** Text as it goes to the clipboard: with its format or, where that is too much, without; [cut] at what fits. */
data class ClipForm(val text: String, val html: String?, val cut: Boolean = false)

/** The forms to try, the best first: Android refuses what is too big for it. */
fun clipForms(text: String, html: String): List<ClipForm> {
    if (text.length > CLIP_ROOM) {
        val end = if (text[CLIP_ROOM - 1].isHighSurrogate()) CLIP_ROOM - 1 else CLIP_ROOM
        return listOf(ClipForm(text.substring(0, end), null, cut = true))
    }
    val plain = ClipForm(text, null)
    return if (html.isBlank() || text.length + html.length > CLIP_ROOM) listOf(plain) else listOf(ClipForm(text, html), plain)
}

private val PICTURE = Regex("""<img\b[^>]*?src="eo-image:([^"]*)"[^>]*>""")
private const val SOURCE = "src=\"eo-image:"

/**
 * [html] of the engine (eoEngine.copy) with its pictures, files of the document, as data: other apps
 * can't read them. [read] gives a picture in at most so many bytes, or null; the pictures share the
 * [room] that the text leaves. What doesn't fit is left out.
 */
fun embedPictures(html: String, room: Int, read: (name: String, bytes: Int) -> EmbeddedPicture?): String {
    val names = PICTURE.findAll(html).map { it.groupValues[1] }.toList()
    if (names.isEmpty()) return html
    val uses = names.groupingBy { it }.eachCount()
    val data = HashMap<String, String?>()
    var left = room - html.length
    var waiting = names.size
    return PICTURE.replace(html) { match ->
        val name = match.groupValues[1]
        val url = data.getOrPut(name) {
            // Each use of it takes its data anew; base64 makes four characters of three bytes
            val share = (left / waiting - DATA_PREFIX) / 4 * 3
            waiting -= uses.getValue(name)
            val picture = if (share > 0) read(unescape(name), share) else null
            val encoded = picture?.let { "data:${it.mime};base64," + Base64.getEncoder().encodeToString(it.bytes) }
            encoded?.takeIf { it.length * uses.getValue(name) <= left }?.also { left -= it.length * uses.getValue(name) }
        }
        if (url == null) "" else match.value.replace("$SOURCE$name\"", "src=\"$url\"")
    }
}

private const val DATA_PREFIX = 30

/** [html] of another app without pictures: while co-editing the others wouldn't get them. */
fun withoutPictures(html: String): String = ANY_PICTURE.replace(html, "")

private val ANY_PICTURE = Regex("<img\\b[^>]*>", RegexOption.IGNORE_CASE)

private fun unescape(name: String) =
    name.replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

// Tags that are only how text is written in HTML
private val WRAPPING = Regex("""</?(html|head|body|br|p|div|span|meta|title|!doctype)\b[^>]*>|<!--.*?-->""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val LOOK = Regex("""\s(style|class|align)\s*=|<style\b""", RegexOption.IGNORE_CASE)

/** [html] if it says more than its text: a table, a list, bold... Many apps give plain text as HTML too. */
fun usefulHtml(html: String?): String? {
    if (html.isNullOrBlank()) return null
    return html.takeIf { LOOK.containsMatchIn(it) || WRAPPING.replace(it, "").contains(TAG) }
}

private val TAG = Regex("<[a-zA-Z]")
