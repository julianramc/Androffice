package lib.toolkit.base.managers.covers

import java.io.ByteArrayOutputStream
import java.security.MessageDigest

/**
 * Which document an address (a path, or a file: or content: URI) is of. The same file has another
 * one in the app's list, in Android's picker, in a pinned folder and shared by this app
 * ([providerAuthority]), whose shared [storage] is, like /storage/emulated/0.
 */
class DocumentAddress(private val providerAuthority: String, private val storage: String) {

    /** The path of the file in the phone's shared storage or another one, null if it's not known. */
    fun path(address: String): String? = when {
        address.startsWith("/sdcard/") -> storage + address.removePrefix("/sdcard")
        address.startsWith("/") -> address
        address.startsWith("file://") -> path(decode(address.removePrefix("file://")))
        address.startsWith("content://$providerAuthority/$SHARED/") ->
            "$storage/" + decode(address.removePrefix("content://$providerAuthority/$SHARED/"))
        address.startsWith("content://$STORAGE_DOCUMENTS/") -> {
            // …/document/primary%3AFolder%2FFile.docx, also below …/tree/…
            val id = decode(address.substringAfterLast("/document/", ""))
            if (id.startsWith(PRIMARY)) "$storage/" + id.removePrefix(PRIMARY) else null
        }
        else -> null
    }

    /** Whether it's a copy this app made to open a document of another one: it's gone later. */
    fun isCopy(address: String): Boolean = COPIES.any { address.startsWith("content://$providerAuthority/$it/") }

    /** A name for what is kept about the document, from which the document can't be told. */
    fun key(address: String): String =
        MessageDigest.getInstance("SHA-1").digest((path(address) ?: address).toByteArray())
            .joinToString("") { "%02x".format(it) }

    // Like Uri.decode, but what isn't an escape stays as it is
    private fun decode(text: String): String {
        val bytes = ByteArrayOutputStream()
        var at = 0
        while (at < text.length) {
            val code = if (text[at] == '%' && at + 2 < text.length) text.substring(at + 1, at + 3).toIntOrNull(16) else null
            if (code != null) {
                bytes.write(code)
                at += 3
            } else {
                val end = at + Character.charCount(text.codePointAt(at))
                bytes.write(text.substring(at, end).toByteArray())
                at = end
            }
        }
        return bytes.toString("UTF-8")
    }

    private companion object {
        // Of res/xml/provider_paths.xml
        const val SHARED = "external_files"
        val COPIES = listOf("cache", "external_cache")
        const val STORAGE_DOCUMENTS = "com.android.externalstorage.documents"
        const val PRIMARY = "primary:"
    }
}
