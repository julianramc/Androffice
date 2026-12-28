package lib.ocr.engine

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import lib.ocr.text.Box
import lib.ocr.text.OcrLine
import lib.ocr.text.OcrWord
import lib.ocr.text.ReadingOrder
import java.io.Closeable
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Reads the text of a picture with ML Kit's model for Latin letters, which comes inside the app:
 * no Internet, nothing leaves the phone.
 */
internal class TextReader : Closeable {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    /** [bitmap] the right way up. */
    suspend fun read(bitmap: Bitmap): String = ReadingOrder.text(readLines(bitmap))

    /** The lines of [bitmap] (the right way up) and where they are, as ML Kit finds them. */
    suspend fun readLines(bitmap: Bitmap): List<OcrLine> {
        val image = InputImage.fromBitmap(bitmap, 0)
        val text = suspendCancellableCoroutine { continuation ->
            recognizer.process(image)
                .addOnSuccessListener { continuation.resume(it) }
                .addOnFailureListener { continuation.resumeWithException(it) }
        }
        return text.textBlocks.flatMap { it.lines }.mapNotNull { line ->
            val words = line.elements.mapNotNull { word -> word.boundingBox?.let { OcrWord(word.text, it.toBox()) } }
            line.boundingBox?.let { OcrLine(line.text, it.toBox(), words) }
        }
    }

    private fun Rect.toBox() = Box(left, top, right, bottom)

    override fun close() = recognizer.close()
}
