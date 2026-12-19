package lib.pdftools.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import lib.compose.ui.theme.ManagerTheme
import lib.compose.ui.views.AppScaffold
import lib.compose.ui.views.AppTopBar
import lib.pdftools.R

/** Makes a PDF of others, some of their pages, and pictures. */
class PdfToolsActivity : AppCompatActivity() {

    private val viewModel by viewModels<PdfToolsViewModel>()

    private val files = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) viewModel.add(uris)
    }

    private val target = registerForActivityResult(ActivityResultContracts.CreateDocument(PDF)) { uri -> uri?.let(viewModel::save) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(ComposeView(this).apply {
            setContent {
                ManagerTheme {
                    AppScaffold(
                        modifier = Modifier.safeDrawingPadding(),
                        topBar = { AppTopBar(title = R.string.pdf_tools_title, backListener = ::finish) }
                    ) {
                        PdfToolsScreen(
                            viewModel = viewModel,
                            onAdd = { files.launch(arrayOf(PDF, "image/*")) },
                            onCreate = { target.launch(getString(R.string.pdf_new_name) + ".pdf") },
                            onOpen = ::open,
                            onSign = { SignPdfActivity.show(this@PdfToolsActivity) },
                            onUnlock = { UnlockPdfActivity.show(this@PdfToolsActivity) }
                        )
                    }
                }
            }
        })
    }

    // In this app, like a file of another one (IncomingFileActivity)
    private fun open(uri: Uri) {
        startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, PDF).setPackage(packageName)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        )
        finish()
    }

    companion object {
        private const val PDF = "application/pdf"

        fun show(context: Context) = context.startActivity(Intent(context, PdfToolsActivity::class.java))
    }
}
