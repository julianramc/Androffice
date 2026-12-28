package lib.editors.gbase.theme

import android.content.Context
import lib.editors.gbase.R
import lib.editors.resources.R as Resources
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

    fun color(context: Context): Int = context.getColor(
        when (this) {
            DOCS -> Resources.color.editors_accent_docs
            CELLS -> Resources.color.editors_accent_cells
            SLIDES -> Resources.color.editors_accent_slides
            PDF -> Resources.color.editors_accent_pdf
        }
    )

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
