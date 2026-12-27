package lib.localai.text

import java.io.File

/** The text of a document as an editor hands it over: in a file, which must not stay on the device. */
class HandedText(private val file: File) {

    private var isAnswered = false

    fun read(): String? = runCatching { file.readText() }.getOrNull()

    /** What to insert, for the editor to read and delete. False if it can't be written. */
    fun giveBack(text: String): Boolean {
        isAnswered = runCatching { file.writeText(text) }.isSuccess
        return isAnswered
    }

    /** When the assistant closes for good. */
    fun close() {
        if (!isAnswered) file.delete()
    }
}
