package lib.pdftools.ui

import android.app.Activity
import android.content.ClipData
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import lib.pdftools.R
import java.io.File
import java.io.IOException

internal const val PDF = "application/pdf"

/** What it's called where it comes from, if that's known. */
internal fun ContentResolver.nameOf(uri: Uri): String? = when (uri.scheme) {
    ContentResolver.SCHEME_FILE -> uri.lastPathSegment
    else -> query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
}

internal fun ContentResolver.copy(uri: Uri, target: File) {
    openInputStream(uri)?.use { input -> target.outputStream().use { input.copyTo(it) } } ?: throw IOException()
}

/** Gives them to the app the user chooses. They're files that SharedFiles put. */
internal fun Activity.sharePdfs(files: List<File>) {
    val uris = files.map { FileProvider.getUriForFile(this, "$packageName.asc.provider", it) }
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }
    intent.setType(PDF).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    intent.clipData = ClipData.newRawUri(files.first().name, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    startActivity(Intent.createChooser(intent, getString(R.string.pdf_share)))
}

/** In this app, like a file of another one (IncomingFileActivity). */
internal fun Activity.openPdf(uri: Uri) {
    startActivity(
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, PDF).setPackage(packageName)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    )
    finish()
}
