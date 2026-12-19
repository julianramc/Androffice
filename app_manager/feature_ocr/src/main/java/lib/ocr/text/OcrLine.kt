package lib.ocr.text

/** Where something is on a picture, in pixels. */
data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
    val centerY get() = (top + bottom) / 2f
}

/** A line of text read from a picture, and where it is. */
data class OcrLine(val text: String, val box: Box)
