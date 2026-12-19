package lib.editors.gbase.reader

import java.io.File

/** What the app's reading of text from pictures (OCR) gets from an editor. */
internal object OcrSource {

    /** The PDF to read from the pictures of its pages: the one shown, if it is one. */
    fun pdf(viewed: File?, edited: File?, isPdfEditor: Boolean): File? =
        (viewed ?: edited?.takeIf { isPdfEditor })?.takeIf { it.extension.equals("pdf", ignoreCase = true) }
}
