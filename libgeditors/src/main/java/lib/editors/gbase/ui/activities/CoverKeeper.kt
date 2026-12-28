package lib.editors.gbase.ui.activities

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.View
import lib.editors.base.engine.PagedDocument
import lib.editors.gbase.reader.CoverSize
import lib.editors.gbase.reader.LeftPlace
import lib.toolkit.base.managers.covers.DocumentCovers
import java.io.OutputStream

/**
 * Keeps a picture of a document's first page and the page it was left at, for the app's lists and
 * to go on from there. A document with a password has no picture.
 */
internal class CoverKeeper(context: Context) {

    private val store = DocumentCovers.store(context)
    private val addresses = DocumentCovers.addresses(context)

    /** Where the document was left; null if that's not known. */
    fun leftAt(uri: Uri): LeftPlace? = store.find(addresses.key(uri.toString()))?.takeIf { it.hasPlace }?.let { LeftPlace(it.page, it.pages) }

    fun keep(uri: Uri, page: Int, pages: Int, picture: () -> Bitmap?) {
        val address = uri.toString()
        if (addresses.isCopy(address)) return
        store.keep(addresses.key(address), page, pages) { output ->
            write(picture(), output)
            Log.i(TAG, "cover kept, page $page of $pages")
        }
    }

    fun forget(uri: Uri) = store.remove(addresses.key(uri.toString()))

    companion object {
        private const val TAG = "EditorViewer"
        private const val QUALITY = 80

        private val FORMAT = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY
        else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP

        fun write(picture: Bitmap?, output: OutputStream) {
            check(checkNotNull(picture) { "the page wasn't drawn" }.compress(FORMAT, QUALITY, output)) { "the picture wasn't written" }
        }

        /** The document's first page. */
        fun firstPage(document: PagedDocument): Bitmap? {
            if (document.pageCount == 0) return null
            val page = document.pageSize(0)
            val size = CoverSize.of(page.widthMm, page.heightMm)
            // The whole page is drawn as wide as the cover, which may show only its upper part
            val pageHeight = (size.width * page.heightMm / page.widthMm).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(size.width, minOf(size.height, pageHeight), Bitmap.Config.ARGB_8888)
            return bitmap.takeIf { document.renderTile(0, size.width, pageHeight, 0, 0, it) }
        }

        /** What a [view] shows, a spreadsheet's cells: its upper part. */
        fun ofView(view: View): Bitmap? {
            if (view.width == 0 || view.height == 0) return null
            val size = CoverSize.of(view.width.toDouble(), minOf(view.height.toDouble(), view.width * 1.3))
            val bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            canvas.scale(size.width.toFloat() / view.width, size.width.toFloat() / view.width)
            view.draw(canvas)
            return bitmap
        }
    }
}
