package lib.search.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.FileProvider
import lib.compose.ui.theme.ManagerTheme
import lib.compose.ui.views.AppScaffold
import lib.compose.ui.views.AppTopBar
import lib.search.R
import java.io.File

/** Finds words in all the documents on the device, scanned ones too, without the Internet. */
class SearchActivity : AppCompatActivity() {

    private val viewModel by viewModels<SearchViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(ComposeView(this).apply {
            setContent {
                ManagerTheme {
                    AppScaffold(
                        modifier = Modifier.safeDrawingPadding(),
                        topBar = { AppTopBar(title = R.string.search_title, backListener = ::finish) }
                    ) {
                        SearchScreen(viewModel = viewModel, onOpen = ::open)
                    }
                }
            }
        })
    }

    override fun onRestart() {
        super.onRestart()
        // Documents may have changed in the meantime
        viewModel.update()
    }

    // In this app, like a file of another one (IncomingFileActivity): it edits the file itself
    private fun open(path: String) {
        val file = File(path)
        val uri = runCatching { FileProvider.getUriForFile(this, "$packageName.asc.provider", file) }.getOrNull()
        if (uri == null || !file.exists()) {
            Toast.makeText(this, R.string.search_gone, Toast.LENGTH_SHORT).show()
            viewModel.update()
            return
        }
        val type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "application/octet-stream"
        startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).setPackage(packageName)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        )
    }

    companion object {
        fun show(context: Context) = context.startActivity(Intent(context, SearchActivity::class.java))
    }
}
