package lib.toolkit.base.managers.covers

import android.content.Context
import android.os.Environment
import java.io.File

/** Where the app and its editors keep the documents' covers, and how they call each document. */
object DocumentCovers {

    fun directory(context: Context) = File(context.applicationContext.filesDir, CoverStore.DIRECTORY)

    fun store(context: Context) = CoverStore(directory(context))

    @Suppress("DEPRECATION")
    fun addresses(context: Context) =
        DocumentAddress("${context.packageName}.asc.provider", Environment.getExternalStorageDirectory().absolutePath)
}
