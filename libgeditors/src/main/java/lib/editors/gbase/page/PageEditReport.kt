package lib.editors.gbase.page

import lib.editors.base.engine.PageEditProblem

/**
 * What happened when a page's text was to be made editable, for its user to send: numbers only, no
 * text, name or picture of the document. [facts] are the engine's (EditorDocument.editPageFacts).
 */
data class PageEditReport(
    val problem: PageEditProblem?,
    val page: Int,
    val pages: Int,
    val widthMm: Double,
    val heightMm: Double,
    val tookMs: Long,
    val facts: String
) {
    fun text(app: String): String = buildString {
        appendLine("Androffice, edit text: ${problem ?: "OK"}")
        appendLine(app)
        appendLine("page ${page + 1} of $pages, ${Math.round(widthMm)} x ${Math.round(heightMm)} mm, $tookMs ms")
        append(facts)
    }.trimEnd()
}
