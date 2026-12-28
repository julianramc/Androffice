package lib.editors.gbase.ui.activities

import android.content.Context
import android.view.Gravity
import androidx.appcompat.app.AlertDialog
import lib.editors.gbase.R

/**
 * The editors' questions and small forms: at the bottom of the screen on phones, where the thumb is
 * and the document is still seen, and in the middle of large screens.
 */
internal class EditorDialog(context: Context) : AlertDialog.Builder(context, R.style.EditorDialog) {

    override fun create(): AlertDialog = super.create().apply {
        if (!context.resources.getBoolean(R.bool.editor_side_panels)) window?.setGravity(Gravity.BOTTOM)
    }
}
