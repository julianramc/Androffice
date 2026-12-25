package lib.editors.gbase.tools

/** The address of a link as people type it: "example.com", an email address or a phone number. */
internal object LinkAddress {

    private val SCHEME = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:(//)?\\S+$")
    // host:port isn't a scheme
    private val HOST_AND_PORT = Regex("^[^\\s:/]+\\.[^\\s:/]+:\\d+(/.*)?$|^localhost(:\\d+)?(/.*)?$")
    private val EMAIL = Regex("^[^\\s@/]+@[^\\s@/]+\\.[^\\s@/.]+$")
    private val PHONE = Regex("^\\+?[0-9][0-9 ().-]{5,}$")
    private val WEB = Regex("^[^\\s/@]+\\.[^\\s/@.]{2,}(:\\d+)?([/?#]\\S*)?$")

    /** The whole address ("https://example.com", "mailto:...", "tel:..."), or null if [typed] isn't one. */
    fun complete(typed: String): String? {
        val text = typed.trim()
        return when {
            text.isEmpty() -> null
            HOST_AND_PORT.matches(text) -> "http://$text"
            SCHEME.matches(text) -> text
            EMAIL.matches(text) -> "mailto:$text"
            // Before phones: an IP address has digits and dots too
            Regex("^\\d{1,3}(\\.\\d{1,3}){3}([/?#]\\S*)?$").matches(text) -> "http://$text"
            PHONE.matches(text) -> "tel:" + text.filter { it.isDigit() || it == '+' }
            // A page's address may have spaces copied with it
            WEB.matches(text) -> "https://$text"
            else -> null
        }
    }

    /** The address as it is shown to be edited: without what [complete] adds to emails and phones. */
    fun display(url: String): String = url.removePrefix("mailto:").removePrefix("tel:")
}
