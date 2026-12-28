package lib.pdftools.clean

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.util.Log
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import lib.toolkit.base.managers.utils.EditorsContract
import java.io.File

/** Takes what was redacted out of a file of the editors ([PdfCleaner.forget]): see [EditorsContract.FORGET_METHOD]. */
class ForgetProvider : ContentProvider() {

    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val context = context ?: return null
        if (method != EditorsContract.FORGET_METHOD || arg == null) return null
        val file = File(arg)
        // Only the editors' own files
        if (!file.canonicalPath.startsWith(context.dataDir.canonicalPath)) return null
        val temporary = File(context.cacheDir, "pdf-forget").apply { mkdirs() }
        val done = try {
            PDFBoxResourceLoader.init(context)
            PdfCleaner.forget(file, extras?.getString(EditorsContract.KEY_UNLOCK_PASSWORD).orEmpty(), temporary)
            true
        } catch (e: Exception) {
            Log.e("ForgetProvider", "the file wasn't written again", e)
            false
        } catch (e: OutOfMemoryError) {
            Log.e("ForgetProvider", "the file is too large to write it again", e)
            false
        } finally {
            temporary.deleteRecursively()
        }
        return Bundle().apply { putBoolean(EditorsContract.FORGET_DONE, done) }
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, arguments: Array<String>?, order: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, arguments: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, arguments: Array<String>?) = 0
}
