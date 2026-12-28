package lib.ocr.scan.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import lib.compose.ui.theme.ManagerTheme
import lib.compose.ui.views.AppScaffold
import lib.compose.ui.views.AppTopBar
import lib.ocr.R

/**
 * Scans sheets with the camera: finds each sheet on its photo, straightens it, and saves the pages
 * as a PDF with their text under the pictures (read on the device), so it can be searched.
 */
class ScanActivity : AppCompatActivity() {

    private val viewModel by viewModels<ScanViewModel>()

    private val photo = registerForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) viewModel.addPhoto()
    }

    // The app declares the camera permission, so the camera app only opens with it
    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) takePhoto() else Toast.makeText(this, R.string.scan_no_camera, Toast.LENGTH_LONG).show()
    }

    private val pictures = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) viewModel.addPictures(uris)
    }

    private val targets = ScanFormat.entries.associateWith { format ->
        registerForActivityResult(ActivityResultContracts.CreateDocument(format.type)) { uri -> uri?.let(viewModel::save) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Back closes the corners first
        onBackPressedDispatcher.addCallback(this) {
            if (viewModel.state.value.editing != null) viewModel.closeEditor() else finish()
        }
        setContentView(ComposeView(this).apply {
            setContent {
                ManagerTheme {
                    val state by viewModel.state.collectAsState()
                    val editing = state.editing
                    AppScaffold(
                        modifier = Modifier.safeDrawingPadding(),
                        topBar = {
                            AppTopBar(
                                title = if (editing != null) R.string.scan_corners_title else R.string.scan_title,
                                backListener = { onBackPressedDispatcher.onBackPressed() }
                            )
                        }
                    ) {
                        if (editing != null) {
                            CornersScreen(
                                page = editing.first,
                                picture = editing.second,
                                onDone = { quad -> viewModel.setCorners(editing.first, quad, editing.second.width) }
                            )
                        } else {
                            ScanScreen(
                                viewModel = viewModel,
                                onCamera = ::askCamera,
                                onGallery = { pictures.launch(arrayOf("image/*")) },
                                onSave = { targets.getValue(state.format).launch(getString(R.string.scan_new_name) + "." + state.format.extension) },
                                onOpen = ::open
                            )
                        }
                    }
                }
            }
        })
        if (savedInstanceState == null && intent.getBooleanExtra(EXTRA_CAMERA, false)) askCamera()
    }

    private fun askCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            takePhoto()
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    private fun takePhoto() {
        val file = viewModel.cameraFile.apply { delete() }
        photo.launch(FileProvider.getUriForFile(this, "$packageName.asc.provider", file))
    }

    // In this app, like a file of another one (IncomingFileActivity)
    private fun open(uri: Uri, format: ScanFormat) {
        startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, format.type).setPackage(packageName)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        )
        finish()
    }

    companion object {
        const val EXTRA_CAMERA = "camera"

        /** With [camera], the camera opens at once. */
        fun show(context: Context, camera: Boolean = true) =
            context.startActivity(Intent(context, ScanActivity::class.java).putExtra(EXTRA_CAMERA, camera))
    }
}
