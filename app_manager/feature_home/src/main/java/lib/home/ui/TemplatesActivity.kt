package lib.home.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.util.Log
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.compose.ui.theme.ManagerTheme
import lib.compose.ui.views.AppScaffold
import lib.compose.ui.views.AppTopBar
import lib.home.R
import lib.home.Template
import lib.home.engine.FolderReader
import lib.home.engine.TemplatePictures
import lib.toolkit.base.managers.templates.OwnTemplate
import lib.toolkit.base.managers.templates.OwnTemplates
import lib.toolkit.base.managers.tools.FileExtensions
import lib.toolkit.base.managers.tools.LocalContentTools
import lib.toolkit.base.managers.utils.ContentResolverUtils
import lib.toolkit.base.managers.utils.IncomingFile
import java.io.File
import java.io.InputStream

/**
 * Documents to begin others from: the app's templates and the person's own. The new document is
 * in the app's folder, in the pinned folder it was asked for, or where the person chooses if the
 * app may not use the phone's files.
 */
class TemplatesActivity : AppCompatActivity() {

    private val own by lazy { OwnTemplates(this) }
    private var mine by mutableStateOf(emptyList<OwnTemplate>())

    // What is waiting for the place of its document: a Template's name, or the file of one's own
    private var chosen: String? = null

    private val saver = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val target = result.data?.data
        val template = chosen
        chosen = null
        if (target != null && template != null) make(template) { _, _ -> target.also { FolderReader(this).write(it) { open(template) } } }
        else if (only != null) finish()
    }

    /** The one it was opened for, without showing them. */
    private val only: String? get() = intent.getStringExtra(EXTRA_TEMPLATE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        chosen = savedInstanceState?.getString(STATE_CHOSEN)
        only?.let {
            if (savedInstanceState == null) begin(it)
            return
        }
        setContentView(ComposeView(this).apply {
            setContent {
                ManagerTheme {
                    AppScaffold(
                        modifier = Modifier.safeDrawingPadding(),
                        useTablePaddings = false,
                        topBar = { AppTopBar(title = stringResource(R.string.home_templates), backListener = ::finish) }
                    ) {
                        TemplatesScreen(
                            mine = mine,
                            startsWithMine = intent.getBooleanExtra(EXTRA_MINE, false),
                            onTemplate = { begin(it.name) },
                            onMine = { begin(it.file.path) },
                            onRename = { template, name -> name == template.name || own.rename(template, name).also { mine = own.list() } },
                            onDelete = { template ->
                                own.remove(template)
                                mine = own.list()
                            }
                        )
                    }
                }
            }
        })
    }

    override fun onStart() {
        super.onStart()
        if (only == null) mine = own.list()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_CHOSEN, chosen)
    }

    private fun begin(template: String) {
        val folder = IntentCompat.getParcelableExtra(intent, EXTRA_FOLDER, Uri::class.java)
        when {
            folder != null -> make(template) { title, extension ->
                val reader = FolderReader(this)
                reader.create(folder, title, extension, typeOf(extension), reader.list(folder).entries.map { it.name }) { open(template) }
            }
            Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager() -> make(template) { title, extension ->
                val file = IncomingFile.uniqueFile(LocalContentTools(this).createRootDir(), "$title.$extension")
                open(template).use { input -> file.outputStream().use { input.copyTo(it) } }
                MediaScannerConnection.scanFile(this, arrayOf(file.path), null, null)
                ContentResolverUtils.getFileUri(this, file)
            }
            else -> choosePlace(template)
        }
    }

    private fun choosePlace(template: String) {
        val (title, extension) = nameOf(template)
        chosen = template
        try {
            saver.launch(
                Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(typeOf(extension))
                    .putExtra(Intent.EXTRA_TITLE, "$title.$extension")
            )
        } catch (_: ActivityNotFoundException) {
            failed()
        }
    }

    private fun make(template: String, create: (title: String, extension: String) -> Uri) {
        val (title, extension) = nameOf(template)
        lifecycleScope.launch {
            val uri = withContext(Dispatchers.IO) {
                runCatching { create(title, extension) }.onFailure { Log.w(TAG, "can't make the document", it) }.getOrNull()
            } ?: return@launch failed()
            FolderActivity.openDocument(this@TemplatesActivity, uri, typeOf(extension), isNew = true)
            finish()
        }
    }

    private fun failed() {
        Toast.makeText(this, R.string.home_template_failed, Toast.LENGTH_LONG).show()
        if (only != null) finish()
    }

    private fun ofApp(template: String) = Template.entries.firstOrNull { it.name == template }

    private fun nameOf(template: String): Pair<String, String> =
        ofApp(template)?.let { getString(it.title) to it.extension } ?: File(template).run { nameWithoutExtension to extension }

    private fun open(template: String): InputStream =
        ofApp(template)?.let { assets.open(it.document(TemplatePictures.language(this))) } ?: File(template).inputStream()

    private fun typeOf(extension: String) = FileExtensions.fromExtension(extension).mimeType.ifEmpty { "application/octet-stream" }

    companion object {
        private const val TAG = "TemplatesActivity"
        private const val EXTRA_FOLDER = "folder"
        private const val EXTRA_TEMPLATE = "template"
        private const val EXTRA_MINE = "mine"
        private const val STATE_CHOSEN = "chosen"

        /** [folder]: a pinned folder, or one in it, where the document will be. */
        fun show(context: Context, folder: Uri? = null, mine: Boolean = false) = context.startActivity(
            Intent(context, TemplatesActivity::class.java).putExtra(EXTRA_FOLDER, folder).putExtra(EXTRA_MINE, mine)
        )

        /** Begins a document from a [template] at once. */
        fun begin(context: Context, template: Template) =
            context.startActivity(Intent(context, TemplatesActivity::class.java).putExtra(EXTRA_TEMPLATE, template.name))
    }
}
