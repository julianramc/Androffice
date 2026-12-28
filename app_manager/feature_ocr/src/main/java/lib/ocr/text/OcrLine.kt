package lib.ocr.text

/** Where something is on a picture, in pixels. */
data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
    val centerY get() = (top + bottom) / 2f
}

/** A word of a line, and where it is. */
data class OcrWord(val text: String, val box: Box)

/** A line of text read from a picture, and where it is; [words] tell the cells of a table's row. */
data class OcrLine(val text: String, val box: Box, val words: List<OcrWord> = emptyList())
