package lib.convert.engine

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.OutputStream
import kotlin.math.roundToInt

/** The pages of a PDF as pictures. */
internal object PdfPictures {

    /** Sharp for reading and printing, not huge: 150 dpi, at most this many pixels a side. */
    private const val DPI = 150
    private const val MAX_SIDE = 3000
    private const val QUALITY = 90

    fun pageCount(file: File): Int = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
        PdfRenderer(descriptor).use { it.pageCount }
    }

    /** Writes each page (from 0) as a JPEG to the stream [output] gives for it. */
    fun write(file: File, output: (page: Int) -> OutputStream?, onPage: (Int) -> Unit = {}) {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                for (index in 0 until renderer.pageCount) {
                    onPage(index)
                    val bitmap = renderer.openPage(index).use { page ->
                        val scale = minOf(DPI / 72f, MAX_SIDE.toFloat() / maxOf(page.width, page.height))
                        Bitmap.createBitmap(maxOf(1, (page.width * scale).roundToInt()), maxOf(1, (page.height * scale).roundToInt()), Bitmap.Config.ARGB_8888)
                            .also {
                                it.eraseColor(Color.WHITE)
                                page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            }
                    }
                    try {
                        output(index)?.use { bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
                    } finally {
                        bitmap.recycle()
                    }
                }
            }
        }
    }
}
