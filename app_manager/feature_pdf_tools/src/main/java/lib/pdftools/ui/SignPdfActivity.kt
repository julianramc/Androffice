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

/**
 * Puts the user's signature, drawn once and kept in the app, on pages of a PDF. It's a drawn
 * signature, as on paper: not a digital signature with a certificate.
 */
class SignPdfActivity : AppCompatActivity() {

    private val viewModel by viewModels<SignPdfViewModel>()

    private val file = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::choose) }

    private val target = registerForActivityResult(ActivityResultContracts.CreateDocument(PDF)) { uri -> uri?.let(viewModel::save) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(ComposeView(this).apply {
            setContent {
                ManagerTheme {
                    AppScaffold(
                        modifier = Modifier.safeDrawingPadding(),
                        topBar = { AppTopBar(title = R.string.pdf_sign_title, backListener = ::finish) }
                    ) {
                        SignPdfScreen(
                            viewModel = viewModel,
                            onChoose = { file.launch(arrayOf(PDF)) },
                            onSave = {
                                val name = viewModel.state.value.name.orEmpty().removeSuffix(".pdf")
                                target.launch(getString(R.string.pdf_sign_new_name, name) + ".pdf")
                            },
                            onOpen = ::open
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

        fun show(context: Context) = context.startActivity(Intent(context, SignPdfActivity::class.java))
    }
}
