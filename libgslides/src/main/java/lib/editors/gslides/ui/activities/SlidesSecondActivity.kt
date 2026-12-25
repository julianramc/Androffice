package lib.editors.gslides.ui.activities

import lib.toolkit.base.managers.utils.EditorWindow

/** The second window, in a process of its own (see [EditorWindow]). */
class SlidesSecondActivity : SlidesActivity() {

    override val editorWindow get() = EditorWindow.SECOND
}
