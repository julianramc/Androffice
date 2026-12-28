package lib.ocr.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import lib.compose.ui.theme.ManagerTheme
import lib.compose.ui.views.AppScaffold
import lib.compose.ui.views.AppTopBar
import lib.ocr.R
import lib.toolkit.base.managers.utils.EditorsContract
import java.io.File

/**
 * Reads the text of photos and scanned PDFs on the device: from the app, from Share of other apps
 * (OcrShareActivity) and from the editors (see [EditorsContract]), which can get it back to insert.
 */
class OcrActivity : AppCompatActivity() {

    private val viewModel by viewModels<OcrViewModel>()

    private val files = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) viewModel.read(uris)
    }

    private val target = registerForActivityResult(ActivityResultContracts.CreateDocument(TEXT)) { uri ->
        val text = viewModel.state.value.text
        if (uri != null && text != null) viewModel.save(uri, text)
    }

    private val word = registerForActivityResult(ActivityResultContracts.CreateDocument(WORD)) { uri -> uri?.let(viewModel::saveWord) }
    private val excel = registerForActivityResult(ActivityResultContracts.CreateDocument(EXCEL)) { uri -> uri?.let(viewModel::saveExcel) }

    // Only the app's own intents, not those of other apps through Share, say which files to read and write
    private val isOwnIntent get() = intent.component?.className == OcrActivity::class.java.name

    private val resultFile get() = intent.getStringExtra(EditorsContract.KEY_OCR_RESULT_FILE)?.takeIf { isOwnIntent }?.let(::File)

    private val assistantIntent by lazy {
        Intent().setClassName(packageName, EditorsContract.ASSISTANT_CLASSNAME).takeIf { it.resolveActivity(packageManager) != null }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) readIntent()
        setContentView(ComposeView(this).apply {
            setContent {
                ManagerTheme {
                    AppScaffold(
                        modifier = Modifier.safeDrawingPadding(),
                        topBar = { AppTopBar(title = R.string.ocr_title, backListener = ::finish) }
                    ) {
                        OcrScreen(
                            viewModel = viewModel,
                            canAskAi = assistantIntent != null,
                            canInsert = resultFile != null,
                            onChoose = { files.launch(arrayOf("image/*", PDF)) },
                            onCopy = ::copy,
                            onShare = ::share,
                            onSave = ::save,
                            onAskAi = ::askAi,
                            onInsert = ::insert
                        )
                    }
                }
            }
        })
    }

    private fun save(format: OcrFormat) {
        val files = when (format) {
            OcrFormat.TEXT -> target
            OcrFormat.WORD -> word
            OcrFormat.EXCEL -> excel
        }
        files.launch(getString(R.string.ocr_new_name) + "." + format.extension)
    }

    private fun readIntent() {
        val uris = when {
            isOwnIntent -> listOfNotNull(intent.getStringExtra(EditorsContract.KEY_OCR_FILE)?.let { Uri.fromFile(File(it)) })
            intent.action == Intent.ACTION_SEND ->
                listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            intent.action == Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> emptyList()
        }
        if (uris.isNotEmpty()) viewModel.read(uris)
    }

    private fun copy(text: String) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, text))
        Toast.makeText(this, R.string.ocr_copied, Toast.LENGTH_SHORT).show()
    }

    // As a .txt file: a long text doesn't fit in an Intent
    private fun share(text: String) {
        val file = viewModel.textFile(getString(R.string.ocr_new_name) + ".txt", text)
        val uri = FileProvider.getUriForFile(this, "$packageName.asc.provider", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType(TEXT)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (text.length <= SHARED_TEXT) send.putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, getString(R.string.ocr_share)))
    }

    // The AI on the device, about the whole text; it can copy what it writes
    private fun askAi(text: String) {
        val intent = assistantIntent ?: return
        val file = viewModel.textFile("assistant.txt", text)
        startActivity(
            Intent(intent)
                .putExtra(EditorsContract.KEY_ASSISTANT_FILE, file.path)
                .putExtra(EditorsContract.KEY_ASSISTANT_IS_SELECTION, false)
                .putExtra(EditorsContract.KEY_ASSISTANT_CAN_INSERT, false)
        )
    }

    private fun insert(text: String) {
        val file = resultFile ?: return
        if (runCatching { file.writeText(text) }.isFailure) return
        setResult(RESULT_OK)
        finish()
    }

    companion object {
        private const val PDF = "application/pdf"
        private const val TEXT = "text/plain"
        private const val WORD = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        private const val EXCEL = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        private const val SHARED_TEXT = 50_000

        fun show(context: Context) = context.startActivity(Intent(context, OcrActivity::class.java))
    }
}
