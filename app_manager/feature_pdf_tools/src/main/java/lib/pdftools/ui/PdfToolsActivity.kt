package lib.pdftools.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.IntentCompat
import lib.compose.ui.theme.Accent
import lib.compose.ui.theme.AccentTheme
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

    // For several new PDFs
    private val folder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let(viewModel::save) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (viewModel.isNew) addGiven(intent)
        setContentView(ComposeView(this).apply {
            setContent {
                AccentTheme(Accent.PDF) {
                    AppScaffold(
                        modifier = Modifier.safeDrawingPadding(),
                        topBar = { AppTopBar(title = R.string.pdf_tools_title, backListener = ::finish) }
                    ) {
                        val state by viewModel.state.collectAsState()
                        LaunchedEffect(state.toShare) {
                            state.toShare?.let {
                                viewModel.shared()
                                sharePdfs(it)
                            }
                        }
                        PdfToolsScreen(
                            viewModel = viewModel,
                            onAdd = { files.launch(arrayOf(PDF, "image/*")) },
                            onCreate = { count -> if (count > 1) folder.launch(null) else target.launch(getString(R.string.pdf_new_name) + ".pdf") },
                            onOpen = ::openPdf,
                            onSign = { SignPdfActivity.show(this@PdfToolsActivity) },
                            onUnlock = { UnlockPdfActivity.show(this@PdfToolsActivity) }
                        )
                    }
                }
            }
        })
    }

    // "Put it together with others" of a PDF that was unlocked, with this screen open already
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        addGiven(intent)
    }

    private fun addGiven(intent: Intent) {
        val uris = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        if (uris.isNotEmpty()) viewModel.add(uris)
    }

    companion object {
        /** [uris]: files to begin with, or to add to the ones that are there. */
        fun show(context: Context, uris: List<Uri> = emptyList()) = context.startActivity(
            Intent(context, PdfToolsActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        )
    }
}
