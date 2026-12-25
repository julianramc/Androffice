package lib.editors.gbase.ui.activities

import lib.toolkit.base.managers.utils.EditorWindow

/** The second window, in a process of its own (see [EditorWindow]). */
class PdfSecondActivity : PdfActivity() {

    override val editorWindow get() = EditorWindow.SECOND
}
