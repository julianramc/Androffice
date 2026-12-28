package lib.editors.gbase.theme

import lib.editors.gbase.R
import lib.toolkit.base.managers.utils.EditorsType

/**
 * The colour of each editor's cursors, handles, tools that are on and links, so which one is open
 * shows at a glance. [style] sets it (`?attr/editorsAccent`) over the app's theme.
 */
enum class EditorAccent(val style: Int) {
    DOCS(R.style.EditorAccent_Docs),
    CELLS(R.style.EditorAccent_Cells),
    SLIDES(R.style.EditorAccent_Slides),
    PDF(R.style.EditorAccent_Pdf);

    companion object {
        /** The one for a document called [name] in the editor of [type]; PDFs also open in the document editor. */
        fun of(type: EditorsType, name: String?): EditorAccent = when (type) {
            EditorsType.CELLS -> CELLS
            EditorsType.PRESENTATION -> SLIDES
            EditorsType.PDF -> PDF
            else -> if (name.orEmpty().endsWith(".pdf", ignoreCase = true)) PDF else DOCS
        }
    }
}
