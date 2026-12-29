package lib.editors.gbase.page

import lib.editors.base.engine.PageEditProblem

/**
 * What one can do about a page whose text wasn't made editable, the best one first: have it anyway,
 * have its picture read, write over it, or tell what happened.
 */
enum class PageEditStep {
    EDIT_ANYWAY, READ_PICTURE, WRITE_ON_TOP, SEND_REPORT;

    companion object {
        /** At most two, as many as a question has room for; [canRead]: the app reads the text of pictures. */
        fun of(problem: PageEditProblem, canRead: Boolean): List<PageEditStep> = when (problem) {
            PageEditProblem.CHANGED -> listOf(EDIT_ANYWAY, WRITE_ON_TOP)
            PageEditProblem.PICTURE, PageEditProblem.UNREADABLE -> if (canRead) listOf(READ_PICTURE, WRITE_ON_TOP) else listOf(WRITE_ON_TOP)
            PageEditProblem.SLOW, PageEditProblem.FAILED -> listOf(WRITE_ON_TOP, SEND_REPORT)
        }
    }
}
