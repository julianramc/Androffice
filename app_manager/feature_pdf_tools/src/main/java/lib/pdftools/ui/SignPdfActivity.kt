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
 * Signs a PDF: with the user's signature, drawn once and kept in the app, on its pages, as on paper;
 * and with their certificate (.p12), which is asked for each time, for others to see whose it is and
 * that nothing changed since.
 */
class SignPdfActivity : AppCompatActivity() {

    private val viewModel by viewModels<SignPdfViewModel>()

    private val file = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::choose) }

    // Files of certificates have no type of their own in most phones
    private val certificate = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::chooseCertificate) }

    private val target = registerForActivityResult(ActivityResultContracts.CreateDocument(PDF)) { uri -> uri?.let(viewModel::save) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The PDF an editor shows, to begin with
        if (savedInstanceState == null) intent.data?.let(viewModel::choose)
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
                            onChooseCertificate = { certificate.launch(arrayOf("*/*")) },
                            onSave = {
                                val name = viewModel.state.value.name.orEmpty().removeSuffix(".pdf")
                                target.launch(getString(R.string.pdf_sign_new_name, name) + ".pdf")
                            },
                            onOpen = ::openPdf
                        )
                    }
                }
            }
        })
    }

    companion object {
        fun show(context: Context) = context.startActivity(Intent(context, SignPdfActivity::class.java))
    }
}
