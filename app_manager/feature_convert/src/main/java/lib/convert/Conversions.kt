package lib.convert

/** How a file is converted. */
enum class Way {
    /** By the editors, which open it and save it in the other format (as "Save as"). */
    EDITOR,
    /** The titles, paragraphs, lists and tables of each page (read from the scans where needed) in a Word document. */
    PDF_TO_WORD,
    /** Each table of its pages on a sheet. */
    PDF_TO_EXCEL,
    PDF_TO_TEXT,
    /** Each page as a picture. */
    PDF_TO_PICTURES
}

/** The editor that opens a kind of document. */
enum class Editor { DOCUMENTS, SPREADSHEETS, SLIDES }

data class Target(val format: String, val way: Way, val editor: Editor? = null)

/** What each kind of file can be converted to, on the device. */
object Conversions {

    private val DOCUMENTS = setOf("docx", "docm", "dotx", "doc", "dot", "odt", "ott", "rtf", "txt", "md")
    private val SPREADSHEETS = setOf("xlsx", "xlsm", "xltx", "xls", "ods", "ots", "csv")
    private val SLIDES = setOf("pptx", "ppsx", "potx", "ppt", "pps", "odp", "otp")

    // PDF first: it's what most people convert to
    private val DOCUMENT_FORMATS = listOf("pdf", "docx", "odt", "rtf", "txt", "md")
    private val SPREADSHEET_FORMATS = listOf("pdf", "xlsx", "ods", "csv")
    private val SLIDE_FORMATS = listOf("pdf", "pptx", "odp")

    private val MIME_TYPES = mapOf(
        "pdf" to "application/pdf",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "odt" to "application/vnd.oasis.opendocument.text",
        "rtf" to "application/rtf",
        "txt" to "text/plain",
        "md" to "text/markdown",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ods" to "application/vnd.oasis.opendocument.spreadsheet",
        "csv" to "text/csv",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "odp" to "application/vnd.oasis.opendocument.presentation",
        "jpg" to "image/jpeg"
    )

    fun targets(name: String): List<Target> {
        val extension = name.substringAfterLast('.', "").lowercase()
        fun byEditor(formats: List<String>, editor: Editor) = formats.filter { it != extension }.map { Target(it, Way.EDITOR, editor) }
        return when (extension) {
            in DOCUMENTS -> byEditor(DOCUMENT_FORMATS, Editor.DOCUMENTS)
            in SPREADSHEETS -> byEditor(SPREADSHEET_FORMATS, Editor.SPREADSHEETS)
            in SLIDES -> byEditor(SLIDE_FORMATS, Editor.SLIDES)
            "pdf" -> listOf(Target("docx", Way.PDF_TO_WORD), Target("xlsx", Way.PDF_TO_EXCEL), Target("txt", Way.PDF_TO_TEXT), Target("jpg", Way.PDF_TO_PICTURES))
            else -> emptyList()
        }
    }

    /** [name] with the [format]'s extension. */
    fun newName(name: String, format: String): String {
        val base = if ('.' in name) name.substringBeforeLast('.') else name
        return "$base.$format"
    }

    /** The picture of a PDF's page: "name - page 3.jpg", with [page] in the user's language. */
    fun pictureName(name: String, number: Int, page: String): String =
        "${if ('.' in name) name.substringBeforeLast('.') else name} - $page $number.jpg"

    fun mimeType(format: String): String = MIME_TYPES[format] ?: "application/octet-stream"
}
