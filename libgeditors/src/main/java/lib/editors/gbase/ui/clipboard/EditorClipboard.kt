package lib.editors.gbase.ui.clipboard

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.PersistableBundle
import android.text.Html
import android.text.Spanned
import android.util.Log
import androidx.core.content.FileProvider
import lib.editors.base.engine.ClipboardContent
import lib.editors.base.engine.EditorDocument
import lib.editors.gbase.clipboard.CLIP_ROOM
import lib.editors.gbase.clipboard.CopyStore
import lib.editors.gbase.clipboard.EmbeddedPicture
import lib.editors.gbase.clipboard.clipForms
import lib.editors.gbase.clipboard.embedPictures
import lib.editors.gbase.clipboard.usefulHtml
import lib.toolkit.base.managers.utils.EditorsContract
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.WeakHashMap

/**
 * Copied content goes to the system clipboard as text and, with its format, as HTML for other apps.
 * sdkjs' internal format, which loses nothing, stays in the app's files for both windows
 * ([CopyStore]); the clipboard says which copy it holds.
 */
object EditorClipboard {

    /** What the clipboard has: [copy] if it was copied here; [picture] only if there is nothing else. */
    class Content(val text: String, val html: String, val copy: CopyStore.Copy?, val picture: Uri?)

    private val documents = WeakHashMap<EditorDocument, String>()

    private fun idOf(document: EditorDocument) =
        synchronized(documents) { documents.getOrPut(document) { UUID.randomUUID().toString() } }

    // Of the app, not the window: BaseEditorActivity's own differs. What is copied in a document of
    // the vault stays with its files, which go when it is closed
    private fun store(context: Context, folder: String, private: Boolean): CopyStore {
        val cache = context.applicationContext.cacheDir
        return CopyStore(File(if (private) File(cache, EditorsContract.PRIVATE_FOLDER) else cache, folder))
    }

    private fun kept(context: Context, id: String): CopyStore.Copy? =
        listOf(FOLDER, DRAGGED).firstNotNullOfOrNull { folder ->
            store(context, folder, private = false).get(id) ?: store(context, folder, private = true).get(id)
        }

    /** What was dragged or copied, as Android takes it: whole at first, and what fits if it can't. */
    private class Clip(val data: ClipData, val cut: Boolean)

    private fun clipsOf(context: Context, document: EditorDocument, content: ClipboardContent, folder: String, private: Boolean): Sequence<Clip> {
        val images = File(document.imagesDirectory())
        val store = store(context, folder, private)
        val id = content.internal.takeIf { it.isNotEmpty() }?.let { store.put(it, idOf(document), images, content.pictures) }
        val html = embedPictures(content.html, CLIP_ROOM - content.text.length) { name, bytes -> readPicture(File(images, name), bytes) }
        // A picture by itself: many apps take it as a file only
        val picture = content.pictures.singleOrNull().takeIf { content.text.isBlank() }?.let { name ->
            id?.let { store.get(it) }?.pictures?.get(name)
        }
        return clipForms(content.text, html).asSequence().map { form ->
            val clip = clipOf(context, form.text, form.html, picture)
            if (id != null) clip.description.extras = PersistableBundle().apply { putString(COPY_ID, id) }
            Clip(clip, form.cut)
        }
    }

    /**
     * On the engine's thread. False when other apps get only the beginning: it is too long for
     * Android's clipboard. [private]: of a document in the vault.
     */
    fun put(context: Context, document: EditorDocument, content: ClipboardContent, private: Boolean = false): Boolean {
        val manager = context.getSystemService(ClipboardManager::class.java) ?: return true
        for (clip in clipsOf(context, document, content, FOLDER, private)) {
            // Too big a transaction, or no clipboard for this app right now
            if (runCatching { manager.setPrimaryClip(clip.data) }.onFailure { Log.w(TAG, "can't copy ${content.text.length} characters", it) }.isSuccess) {
                return !clip.cut
            }
        }
        return false
    }

    /** What is dragged out of [document], the clipboard keeps what it has. On the engine's thread. */
    fun dragged(context: Context, document: EditorDocument, content: ClipboardContent, private: Boolean): List<ClipData> =
        clipsOf(context, document, content, DRAGGED, private).map { it.data }.toList()

    private fun clipOf(context: Context, text: String, html: String?, picture: File?): ClipData {
        val uri = picture?.takeIf { it.extension.lowercase() in PICTURES }?.let {
            runCatching { FileProvider.getUriForFile(context, "${context.packageName}.asc.provider", it) }.getOrNull()
        }
        if (uri == null) return if (html == null) ClipData.newPlainText(LABEL, text) else ClipData.newHtmlText(LABEL, text, html)
        val types = listOfNotNull(PICTURES[picture.extension.lowercase()], ClipDescription.MIMETYPE_TEXT_HTML.takeIf { html != null })
        return ClipData(ClipDescription(LABEL, types.toTypedArray()), ClipData.Item(text, html, null, uri))
    }

    fun get(context: Context): Content? {
        return read(context, context.getSystemService(ClipboardManager::class.java)?.primaryClip ?: return null)
    }

    /** What is in [clip], the clipboard's or something dragged. */
    fun read(context: Context, clip: ClipData): Content? {
        if (clip.itemCount == 0) return null
        val item = clip.getItemAt(0)
        val copy = clip.description?.extras?.getString(COPY_ID)?.let { kept(context, it) }
        val styled = item.htmlText ?: (item.text as? Spanned)?.let { Html.toHtml(it, Html.TO_HTML_PARAGRAPH_LINES_CONSECUTIVE) }
        val html = usefulHtml(styled).orEmpty()
        val picture = item.uri?.takeIf { copy == null && html.isEmpty() && item.text.isNullOrBlank() && isPicture(context, clip.description, it) }
        val text = if (picture != null || copy != null && item.text.isNullOrEmpty()) "" else item.coerceToText(context).toString()
        if (text.isEmpty() && html.isEmpty() && copy == null && picture == null) return null
        return Content(text, html, copy, picture)
    }

    /** Whether there is a format to paste, not only text; asked for menus, so without reading the clipboard. */
    fun hasFormat(context: Context): Boolean {
        val description = context.getSystemService(ClipboardManager::class.java)?.primaryClipDescription ?: return false
        return description.extras?.getString(COPY_ID) != null || description.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)
    }

    /** The names that the pictures of [copy] get in [document], on the engine's thread. */
    fun bringPictures(copy: CopyStore.Copy, document: EditorDocument): Map<String, String> =
        copy.bringPictures(idOf(document), File(document.imagesDirectory()))

    private fun isPicture(context: Context, description: ClipDescription?, uri: Uri) =
        description?.hasMimeType("image/*") == true || context.contentResolver.getType(uri)?.startsWith("image/") == true

    /** The picture in at most [bytes] bytes, smaller if need be; null for what isn't a picture for other apps (a metafile). */
    private fun readPicture(file: File, bytes: Int): EmbeddedPicture? = runCatching {
        val type = PICTURES[file.extension.lowercase()] ?: return null
        if (file.length() <= bytes) return EmbeddedPicture(type, file.readBytes())
        SIZES.firstNotNullOfOrNull { size -> reduce(file, size).takeIf { it.size <= bytes } }?.let { EmbeddedPicture("image/jpeg", it) }
    }.getOrNull()

    private fun reduce(file: File, size: Int): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (longest / (sample * 2) >= size) sample *= 2
        val bitmap = checkNotNull(BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }))
        val scale = minOf(1f, size.toFloat() / maxOf(bitmap.width, bitmap.height))
        val width = maxOf(1, (bitmap.width * scale).toInt())
        val height = maxOf(1, (bitmap.height * scale).toInt())
        // JPEG has no transparency: on white, as on paper
        val opaque = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(opaque).apply {
            drawColor(Color.WHITE)
            drawBitmap(Bitmap.createScaledBitmap(bitmap, width, height, true), 0f, 0f, null)
        }
        return ByteArrayOutputStream().also { opaque.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
    }

    private val PICTURES = mapOf("png" to "image/png", "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "gif" to "image/gif", "bmp" to "image/bmp")
    private val SIZES = listOf(1600, 1000, 600, 300)
    private const val LABEL = "document"
    private const val FOLDER = "clipboard"
    private const val DRAGGED = "dragged"
    private const val COPY_ID = "androffice.copy"
    private const val TAG = "EditorClipboard"
}
