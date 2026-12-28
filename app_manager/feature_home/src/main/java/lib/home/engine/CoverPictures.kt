package lib.home.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Point
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.util.LruCache
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import lib.home.DocumentKind
import lib.home.embeddedPicture
import lib.toolkit.base.managers.covers.DocumentCovers
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Pictures of documents' first pages for the app's lists: what the editor kept when the document
 * was left, a PDF's or photo's own, or the one another app or a cloud has of it. Null if there is
 * none (or a password), and then the lists show the kind of document.
 */
class CoverPictures private constructor(context: Context) {

    private val resolver = context.contentResolver
    private val store = DocumentCovers.store(context)
    private val addresses = DocumentCovers.addresses(context)

    private val drawn = object : LruCache<String, Bitmap>(MEMORY_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val without: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** A few at a time, so that a long list doesn't take the phone's cores. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(2)

    /** [name]: with the document's extension. */
    suspend fun of(address: String, name: String): Bitmap? = withContext(dispatcher) {
        val key = addresses.key(address)
        val file = addresses.path(address)?.let(::File)?.takeIf { it.canRead() }
        val kept = store.find(key)?.takeIf { cover -> file == null || cover.savedAt >= file.lastModified() - SAVING_MS }
        val version = "$key ${kept?.savedAt ?: 0} ${file?.lastModified() ?: 0}"
        drawn[version]?.let { return@withContext it }
        if (version in without) return@withContext null
        val picture = runCatching {
            kept?.let { BitmapFactory.decodeFile(it.file.path) } ?: file?.let { ofFile(it, name) } ?: if (file == null) ofCloud(address) else null
        }.getOrNull()
        if (picture != null) drawn.put(version, picture) else without += version
        picture
    }

    private fun ofFile(file: File, name: String): Bitmap? = when {
        name.substringAfterLast('.').lowercase() in PHOTOS -> decode({ BitmapFactory.decodeFile(file.path, it) })
        DocumentKind.of(name) == DocumentKind.PDF -> ofPdf(file)
        else -> embeddedPicture(file)?.let { bytes -> decode({ BitmapFactory.decodeByteArray(bytes, 0, bytes.size, it) }) }
    }

    private fun ofPdf(file: File): Bitmap? = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
        PdfRenderer(descriptor).use { pdf ->
            pdf.openPage(0).use { page ->
                val height = (WIDTH.toLong() * page.height / page.width.coerceAtLeast(1)).toInt().coerceIn(1, WIDTH * 2)
                Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888).also {
                    it.eraseColor(android.graphics.Color.WHITE)
                    page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            }
        }
    }

    // What the cloud app has of it, without getting the document
    private fun ofCloud(address: String): Bitmap? =
        if (address.startsWith("content:")) DocumentsContract.getDocumentThumbnail(resolver, Uri.parse(address), Point(WIDTH, WIDTH * 4 / 3), null)
        else null

    private fun decode(read: (BitmapFactory.Options) -> Bitmap?): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        read(options)
        options.inSampleSize = Integer.highestOneBit((options.outWidth / WIDTH).coerceAtLeast(1))
        options.inJustDecodeBounds = false
        return read(options)
    }

    companion object {
        private const val WIDTH = 360
        private const val MEMORY_BYTES = 24 * 1024 * 1024
        // The cover is kept right after the document is saved, not in the same moment
        private const val SAVING_MS = 5_000L
        private val PHOTOS = setOf("jpg", "jpeg", "png", "webp", "heic")

        @Volatile
        private var instance: CoverPictures? = null

        fun get(context: Context): CoverPictures = instance ?: synchronized(this) {
            instance ?: CoverPictures(context.applicationContext).also { instance = it }
        }
    }
}
