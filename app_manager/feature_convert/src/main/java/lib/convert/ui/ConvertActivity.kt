package lib.convert.ui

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
import androidx.core.content.FileProvider
import lib.compose.ui.theme.ManagerTheme
import lib.compose.ui.views.AppScaffold
import lib.compose.ui.views.AppTopBar
import lib.convert.Conversions
import lib.convert.Editor
import lib.convert.R
import lib.convert.Way
import lib.toolkit.base.managers.utils.EditType
import lib.toolkit.base.managers.utils.EditorWindowLocks
import lib.toolkit.base.managers.utils.EditorWindows
import lib.toolkit.base.managers.utils.EditorsContract

/**
 * Converts a file to another format on the device: documents, spreadsheets and presentations
 * with the editors (as their "Save as"), and PDFs to Word, text and pictures.
 */
class ConvertActivity : AppCompatActivity() {

    private val viewModel by viewModels<ConvertViewModel>()

    private val file = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::choose) }

    private val editor = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        viewModel.converted(viewModel.editorResult.takeIf { result.resultCode == RESULT_OK })
    }

    // Saved with the type of its format
    private val target = registerForActivityResult(object : ActivityResultContracts.CreateDocument("application/octet-stream") {
        override fun createIntent(context: Context, input: String): Intent =
            super.createIntent(context, input).setType(Conversions.mimeType(input.substringAfterLast('.').lowercase()))
    }) { uri -> uri?.let(viewModel::save) }

    private val pictures = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        tree?.let { viewModel.savePictures(it, getString(R.string.convert_page)) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // What an editor shows, to begin with
        if (savedInstanceState == null && viewModel.source == null) intent.data?.let(viewModel::choose)
        setContentView(ComposeView(this).apply {
            setContent {
                ManagerTheme {
                    AppScaffold(
                        modifier = Modifier.safeDrawingPadding(),
                        topBar = { AppTopBar(title = R.string.convert_title, backListener = ::finish) }
                    ) {
                        ConvertScreen(
                            viewModel = viewModel,
                            onChoose = { file.launch(arrayOf("*/*")) },
                            onConvert = ::convert,
                            onSave = ::save,
                            onOpen = ::open
                        )
                    }
                }
            }
        })
    }

    private fun convert() {
        val chosen = viewModel.state.value.target ?: return
        when (chosen.way) {
            Way.EDITOR -> openEditor(chosen.editor ?: return, chosen.format)
            Way.PDF_TO_WORD, Way.PDF_TO_EXCEL, Way.PDF_TO_TEXT -> viewModel.convertPdf()
            Way.PDF_TO_PICTURES -> pictures.launch(null)
        }
    }

    // The editor opens the file, saves it in the format and closes (EditorsContract.KEY_CONVERT_TO)
    private fun openEditor(kind: Editor, format: String) {
        val source = viewModel.source ?: return
        val className = when (kind) {
            Editor.DOCUMENTS -> EditorsContract.EDITOR_DOCUMENTS
            Editor.SPREADSHEETS -> EditorsContract.EDITOR_CELLS
            Editor.SLIDES -> EditorsContract.EDITOR_SLIDES
        }
        val intent = Intent(Intent.ACTION_VIEW)
            .setClassName(this, className)
            .setData(FileProvider.getUriForFile(this, "$packageName.asc.provider", source))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .putExtra(EditorsContract.KEY_EDIT_TYPE, EditType.View())
            .putExtra(EditorsContract.KEY_EDIT_ACCESS, EditorsContract.INTERNAL_EDIT_ACCESS_READ)
            .putExtra(EditorsContract.KEY_CONVERT_TO, format)
            .putExtra(EditorsContract.KEY_CONVERT_RESULT_FILE, viewModel.editorResult.path)
        if (intent.resolveActivity(packageManager) == null) {
            viewModel.failed(R.string.convert_no_editors)
            return
        }
        // Not where a document is being edited
        if (EditorWindows.choose(this, intent) !is EditorWindowLocks.Choice.Free) {
            viewModel.failed(R.string.convert_two_open)
            return
        }
        editor.launch(intent)
    }

    private fun save() {
        val converted = viewModel.state.value.converted ?: return
        target.launch(converted.name)
    }

    // In this app, like a file of another one (IncomingFileActivity)
    private fun open(uri: Uri, format: String) {
        startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, Conversions.mimeType(format)).setPackage(packageName)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        )
        finish()
    }

    companion object {
        fun show(context: Context) = context.startActivity(Intent(context, ConvertActivity::class.java))
    }
}
