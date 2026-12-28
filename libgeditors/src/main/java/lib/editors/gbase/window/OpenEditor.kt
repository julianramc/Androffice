package lib.editors.gbase.window

import android.net.Uri
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorEngine
import lib.editors.base.engine.PagedDocument
import lib.editors.base.engine.TextOptions
import java.io.File

/**
 * An editor's open document with all that belongs to it, for the activity Android starts in the
 * place of the one that had it (another density, dark mode, a window as wide as a tablet):
 * nothing is saved or read again, so changes, undo and the cursor stay.
 *
 * Either [document], or [drawing] for files core's readers show.
 */
internal class OpenEditor(
    val document: EditorDocument?,
    val drawing: PagedDocument?,
    val uri: Uri,
    val extension: String,
    val baseName: String,
    val title: String,
    val password: String,
    val isPdfEditor: Boolean,
    // The copies read from: the app's, the one of a PDF with its changes
    val inputFolder: File?,
    val textFile: File?,
    val textOptions: TextOptions?,
    val pdfFile: File?,
    val pdfPassword: String,
    val pdfEdited: Boolean,
    // What the app gets as the result
    val savedCopies: List<Uri>,
    val documentSaved: Boolean,
    // What the screen showed
    val editing: Boolean,
    val pagesForInk: Boolean,
    val place: Place?,
    // PDFs: the file its changes are kept for, and whether it has those of a draft
    val draftKey: String?,
    val recovered: Boolean,
    // Its address before it was renamed, if it was
    val renamedFrom: String?
) {

    /** The page at the top of the view and how far from its top, in mm. */
    class Place(val page: Int, val yMm: Double)

    /** On the engine's thread, after what still runs there. */
    fun close() {
        CoroutineScope(EditorEngine.dispatcher).launch {
            document?.close()
            drawing?.close()
            inputFolder?.deleteRecursively()
        }
    }
}

/** Keeps an [OpenEditor] from an activity to the next one; closes it if there is none. */
internal class EditorHandover : ViewModel() {

    val open = Handover(OpenEditor::close)

    override fun onCleared() = open.clear()
}
