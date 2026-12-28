package lib.pdftools.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import lib.pdftools.PdfItem
import lib.pdftools.PdfPictures
import lib.pdftools.Quality
import java.io.File

/** Small pictures of the pages, for the list of files. */
internal class Thumbnails {

    private val made = LruCache<Pair<Int, Int>, Bitmap>(MAX_COUNT)
    // One after the other: they are many, and each needs some memory
    private val mutex = Mutex()

    /** The [page] of the [item] as it is in its file, without the turns of the user. Null if it can't be shown. */
    suspend fun of(item: PdfItem, page: Int): Bitmap? {
        if (item.lock != null) return null
        val key = item.id to page
        made[key]?.let { return it }
        return mutex.withLock {
            withContext(Dispatchers.IO) { runCatching { if (item.isPicture) picture(item.file) else page(item.file, page) }.getOrNull() }
                ?.also { made.put(key, it) }
        }
    }

    private fun picture(file: File): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        options.inJustDecodeBounds = false
        options.inSampleSize = Quality.sample(maxOf(options.outWidth, options.outHeight), SIZE)
        val bitmap = BitmapFactory.decodeFile(file.path, options) ?: return null
        val degrees = PdfPictures.degrees(file)
        if (degrees == 0) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
    }

    private fun page(file: File, page: Int): Bitmap = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
        PdfRenderer(descriptor).use { renderer ->
            renderer.openPage(page - 1).use {
                val scale = SIZE.toFloat() / maxOf(it.width, it.height)
                val bitmap = Bitmap.createBitmap((it.width * scale).toInt().coerceAtLeast(1), (it.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                it.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            }
        }
    }

    private companion object {
        const val SIZE = 256
        const val MAX_COUNT = 100
    }
}
