package lib.editors.gdocs.ui.activities

import lib.toolkit.base.managers.utils.EditorWindow

/** The second window, in a process of its own (see [EditorWindow]). */
class DocsSecondActivity : DocsActivity() {

    override val editorWindow get() = EditorWindow.SECOND
}
