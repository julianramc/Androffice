package lib.pdftools

import java.io.File

/** Why a PDF can't be used yet. */
internal enum class Lock {
    /** It opens with a password. */
    PASSWORD,
    /** The one that was given isn't it. */
    WRONG,
    /** Its author doesn't let it be taken apart without theirs. */
    AUTHOR,
    /** The one that was given isn't the author's. */
    WRONG_AUTHOR;

    val isAuthors get() = this == AUTHOR || this == WRONG_AUTHOR
    val isWrong get() = this == WRONG || this == WRONG_AUTHOR
}

/**
 * One of the files for a new PDF; its pages are on the [LightTable]. A picture is a page of its own.
 * [apart]: a copy that opens without a password, of one whose author doesn't let it be with others.
 */
internal data class PdfItem(
    val id: Int,
    val name: String,
    val file: File,
    val pageCount: Int,
    val isPicture: Boolean = false,
    val lock: Lock? = null,
    val apart: File? = null
) {
    /** After trying a password, which left it with [result]. */
    fun tried(result: Lock?): PdfItem = copy(lock = if (result != null && lock?.isAuthors == true) Lock.WRONG_AUTHOR else result)
}
