package lib.ocr.text

/** The pages of a document whose text is read, some from their pictures. */
object Pages {

    // Fewer letters and numbers than this: a page number, a stamp, a scan with no text
    private const val MIN_CHARACTERS = 20
    private const val PDF_HEADER_WITHIN = 1024

    /** Whether a page with this [text] has to be read from its picture. */
    fun needsOcr(text: String) = text.count { it.isLetterOrDigit() } < MIN_CHARACTERS

    /** Whether a file that starts with these bytes is a PDF: it has "%PDF-" in its first kilobyte. */
    fun isPdf(start: ByteArray) = String(start, Charsets.ISO_8859_1).take(PDF_HEADER_WITHIN).contains("%PDF-")

    fun join(pages: List<String>) = pages.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n\n")
}
