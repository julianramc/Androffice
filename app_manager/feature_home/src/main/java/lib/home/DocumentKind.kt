package lib.home

import lib.toolkit.base.managers.tools.FileExtensions
import lib.toolkit.base.managers.tools.FileGroup

/** Which editor opens a document, each with its colour. */
enum class DocumentKind {
    DOCS, CELLS, SLIDES, PDF, OTHER;

    companion object {
        // A cloud's own documents have no file: it gives them in another format (IncomingFileActivity)
        private val CLOUD_TYPES = mapOf(
            "application/vnd.google-apps.document" to DOCS,
            "application/vnd.google-apps.spreadsheet" to CELLS,
            "application/vnd.google-apps.presentation" to SLIDES,
        )

        fun of(name: String, type: String = ""): DocumentKind =
            CLOUD_TYPES[type] ?: of(FileExtensions.fromExtension(name.substringAfterLast('.', "").lowercase()))
                .takeIf { it != OTHER } ?: of(FileExtensions.fromMime(type))

        private fun of(extension: FileExtensions) = when (extension.group) {
            FileGroup.DOCUMENT -> DOCS
            FileGroup.SHEET -> CELLS
            FileGroup.PRESENTATION -> SLIDES
            FileGroup.PDF -> PDF
            else -> OTHER
        }
    }
}
