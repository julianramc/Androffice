package app.editors.manager.ui.fragments.main

import android.content.ActivityNotFoundException
import android.net.Uri
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import app.documents.core.model.cloud.Access
import app.editors.manager.R
import app.editors.manager.app.App
import app.editors.manager.managers.utils.EditorsUtils
import lib.toolkit.base.managers.utils.ActivitiesUtils
import lib.toolkit.base.managers.utils.ContentResolverUtils
import lib.toolkit.base.managers.utils.EditType
import lib.toolkit.base.managers.utils.EditorsContract

/**
 * Opens a document of Google Drive, OneDrive or another app with Android's file picker, in which the
 * installed cloud apps show their files. It needs no account in this app and no OAuth keys, and the
 * editor saves to the picked document. Create it with the [fragment], as it registers for results.
 */
class CloudFilePicker(private val fragment: Fragment, private val onError: (message: Int) -> Unit) {

    private val editor =
        fragment.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == EditorsContract.RESULT_FAILED_OPEN) onError(R.string.errors_open_document)
        }

    private val picker = fragment.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(::openEditor)
    }

    fun open() {
        try {
            picker.launch(arrayOf(ActivitiesUtils.PICKER_NO_FILTER))
            Toast.makeText(fragment.requireContext(), R.string.cloud_picker_hint, Toast.LENGTH_LONG).show()
        } catch (_: ActivityNotFoundException) {
            onError(R.string.errors_unknown_error)
        }
    }

    private fun openEditor(uri: Uri) {
        val context = fragment.requireContext()
        val intent = EditorsUtils.getLocalEditorIntent(
            context = context,
            uri = uri,
            extension = EditorsUtils.getExtension(
                name = ContentResolverUtils.getName(context, uri),
                mimeType = context.contentResolver.getType(uri)
            ),
            editType = EditType.Edit(),
            access = Access.None
        )
        if (intent == null) {
            onError(R.string.error_version_open)
            return
        }
        intent.putExtra(EditorsContract.KEY_KEEP_SCREEN_ON, App.getApp().appComponent.preference.keepScreenOn)
        editor.launch(intent)
    }
}
