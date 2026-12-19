package app.editors.manager.ui.fragments.main

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import app.editors.manager.R
import app.editors.manager.ui.activities.main.IncomingFileActivity
import lib.toolkit.base.managers.utils.ActivitiesUtils

/**
 * Opens a document of Google Drive, OneDrive or another app with Android's file picker, in which the
 * installed cloud apps show their files. It needs no account in this app and no OAuth keys, and the
 * editor saves to the picked document. Create it with the [fragment], as it registers for results.
 */
class CloudFilePicker(private val fragment: Fragment, private val onError: (message: Int) -> Unit) {

    private val picker = fragment.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { IncomingFileActivity.show(fragment.requireContext(), it) }
    }

    fun open() {
        try {
            picker.launch(arrayOf(ActivitiesUtils.PICKER_NO_FILTER))
            Toast.makeText(fragment.requireContext(), R.string.cloud_picker_hint, Toast.LENGTH_LONG).show()
        } catch (_: ActivityNotFoundException) {
            onError(R.string.errors_unknown_error)
        }
    }
}
