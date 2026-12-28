package lib.toolkit.base.managers.tools

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import lib.toolkit.base.managers.covers.DocumentCovers
import lib.toolkit.base.managers.utils.EditorsContract
import java.io.File

/** Documents on the phone's home screen: an icon that opens one in its place. */
class DocumentShortcuts(context: Context) {

    private val context = context.applicationContext
    private val addresses = DocumentCovers.addresses(this.context)

    /** Whether the launcher takes icons, and the document can be opened later on from its [address]. */
    fun canPin(address: String): Boolean = uriOf(address) != null && ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    /** Asks for the icon, which the person accepts; [picture]: the document's first page, with the [color] of its kind. */
    fun pin(address: String, name: String, picture: Bitmap?, color: Int): Boolean {
        val uri = uriOf(address) ?: return false
        val shortcut = ShortcutInfoCompat.Builder(context, "document " + addresses.key(address))
            .setShortLabel(name.substringBeforeLast('.').ifEmpty { name })
            .setLongLabel(name)
            .setIcon(IconCompat.createWithAdaptiveBitmap(icon(picture, color)))
            .setIntent(open(uri, name))
            .build()
        return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }

    private fun open(uri: Uri, name: String) = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, FileExtensions.fromExtension(name.substringAfterLast('.', "")).mimeType.ifEmpty { null })
        .setClassName(context.packageName, EditorsContract.INCOMING_CLASSNAME)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)

    /** A file of the phone, or a document of another app whose access is kept; null for others. */
    private fun uriOf(address: String): Uri? {
        if (addresses.isCopy(address)) return null
        val uri = Uri.parse(address)
        if (uri.scheme == "content" && DocumentsContract.isDocumentUri(context, uri)) {
            val tree = runCatching { DocumentsContract.buildTreeDocumentUri(uri.authority, DocumentsContract.getTreeDocumentId(uri)) }.getOrNull()
            return uri.takeIf { context.contentResolver.persistedUriPermissions.any { it.uri == uri || it.uri == tree } }
        }
        val file = addresses.path(address)?.let(::File)?.takeIf { it.isFile } ?: return null
        return runCatching { FileProvider.getUriForFile(context, "${context.packageName}.asc.provider", file) }.getOrNull()
    }

    // The page on its colour. Launchers cut what is out of the inner two thirds
    private fun icon(picture: Bitmap?, color: Int): Bitmap {
        val icon = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(icon)
        canvas.drawColor(color)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val page = RectF(SIZE * 0.31f, SIZE * 0.25f, SIZE * 0.69f, SIZE * 0.75f)
        val corner = SIZE * 0.03f
        paint.color = Color.WHITE
        canvas.drawRoundRect(page, corner, corner, paint)
        if (picture != null) {
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(page, corner, corner, Path.Direction.CW) })
            val height = minOf(picture.height, (picture.width * page.height() / page.width()).toInt())
            val drawn = RectF(page.left, page.top, page.right, page.top + page.width() * height / picture.width)
            canvas.drawBitmap(picture, Rect(0, 0, picture.width, height), drawn, paint)
            canvas.restore()
        } else {
            paint.color = color
            for (line in 0 until 5) {
                val top = page.top + page.height() * (0.2f + 0.14f * line)
                canvas.drawRect(page.left + corner * 2, top, page.right - corner * (if (line == 4) 5 else 2), top + SIZE * 0.022f, paint)
            }
        }
        return icon
    }

    private companion object {
        const val SIZE = 324
    }
}
