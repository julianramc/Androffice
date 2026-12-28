package lib.home.engine

import android.content.Context
import android.net.Uri

/** What the app does in its other lists when a document of a pinned folder gets another name or is deleted. */
object DocumentChanges {
    var onRenamed: suspend (context: Context, from: String, to: Uri) -> Unit = { _, _, _ -> }
    var onDeleted: suspend (context: Context, address: String) -> Unit = { _, _ -> }
}
