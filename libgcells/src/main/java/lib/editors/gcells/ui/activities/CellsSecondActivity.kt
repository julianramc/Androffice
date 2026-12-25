package lib.editors.gcells.ui.activities

import lib.toolkit.base.managers.utils.EditorWindow

/** The second window, in a process of its own (see [EditorWindow]). */
class CellsSecondActivity : CellsActivity() {

    override val editorWindow get() = EditorWindow.SECOND
}
