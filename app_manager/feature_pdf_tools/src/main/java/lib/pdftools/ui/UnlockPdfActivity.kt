package lib.pdftools.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.compose.ui.theme.ManagerTheme
import lib.compose.ui.theme.colorTextSecondary
import lib.compose.ui.views.AppButton
import lib.compose.ui.views.AppScaffold
import lib.compose.ui.views.AppTextButton
import lib.compose.ui.views.AppTopBar
import lib.pdftools.R
import lib.pdftools.unlock.PdfUnlocker
import lib.pdftools.unlock.UnlockResult
import java.io.File
import java.io.IOException

internal data class UnlockState(
    val name: String? = null,
    val result: UnlockResult? = null,
    val working: Boolean = false,
    val failed: Boolean = false,
    val saved: Uri? = null
)

internal class UnlockViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(UnlockState())
    val state = _state.asStateFlow()

    private val folder = File(application.cacheDir, "pdf-unlock").apply { deleteRecursively(); mkdirs() }
    private val source = File(folder, "source.pdf")
    private val result = File(folder, "result.pdf")
    private val resolver = application.contentResolver

    init {
        PDFBoxResourceLoader.init(application)
    }

    private fun work(block: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(working = true, failed = false) }
            try {
                withContext(Dispatchers.IO) { block() }
            } catch (_: Exception) {
                _state.update { it.copy(failed = true) }
            } catch (_: OutOfMemoryError) {
                _state.update { it.copy(failed = true) }
            }
            _state.update { it.copy(working = false) }
        }
    }

    /** Opens it without a password first: that tells whether it has one, and of which kind. */
    fun choose(uri: Uri) = work {
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "PDF"
        _state.update { UnlockState(name = name, working = true) }
        resolver.openInputStream(uri)?.use { input -> source.outputStream().use { input.copyTo(it) } } ?: throw IOException()
        result.delete()
        _state.update { it.copy(result = PdfUnlocker.unlock(source, "", result, folder)) }
    }

    fun unlock(password: String) = work {
        result.delete()
        _state.update { it.copy(result = PdfUnlocker.unlock(source, password, result, folder)) }
    }

    fun save(target: Uri) = work {
        resolver.openOutputStream(target, "wt")?.use { output -> result.inputStream().use { it.copyTo(output) } } ?: throw IOException()
        _state.update { it.copy(saved = target) }
    }

    override fun onCleared() {
        folder.deleteRecursively()
    }
}

/**
 * Saves a copy of a PDF without the password the user knows. It doesn't guess passwords, and
 * the author's limits (printing, copying...) only go with the author's password.
 */
class UnlockPdfActivity : AppCompatActivity() {

    private val viewModel by viewModels<UnlockViewModel>()

    private val file = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::choose) }

    private val target = registerForActivityResult(ActivityResultContracts.CreateDocument(PDF)) { uri -> uri?.let(viewModel::save) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(ComposeView(this).apply {
            setContent {
                ManagerTheme {
                    AppScaffold(
                        modifier = Modifier.safeDrawingPadding(),
                        topBar = { AppTopBar(title = R.string.pdf_unlock_title, backListener = ::finish) }
                    ) {
                        val state by viewModel.state.collectAsState()
                        var password by remember(state.name) { mutableStateOf("") }
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Text(stringResource(R.string.pdf_unlock_description), style = MaterialTheme.typography.body2, color = MaterialTheme.colors.colorTextSecondary)
                            AppTextButton(title = R.string.pdf_choose, enabled = !state.working) { file.launch(arrayOf(PDF)) }
                            state.name?.let { Text(it, style = MaterialTheme.typography.subtitle1) }
                            if (state.working) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            val result = state.result
                            message(result)?.let {
                                Text(stringResource(it), modifier = Modifier.padding(vertical = 8.dp), color = if (isDone(result)) MaterialTheme.colors.primary else MaterialTheme.colors.onBackground)
                            }
                            if (state.failed) Text(stringResource(R.string.pdf_unlock_failed), color = MaterialTheme.colors.error)
                            if (result == UnlockResult.NEEDS_PASSWORD || result == UnlockResult.WRONG_PASSWORD || result == UnlockResult.NEEDS_OWNER_PASSWORD) {
                                OutlinedTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    label = { Text(stringResource(R.string.pdf_unlock_password)) },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                AppButton(titleResId = R.string.pdf_unlock_action, enabled = password.isNotEmpty() && !state.working) { viewModel.unlock(password) }
                            }
                            if (isDone(result) && !state.working) {
                                if (state.saved != null) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(stringResource(R.string.pdf_saved), modifier = Modifier.weight(1f), color = MaterialTheme.colors.primary)
                                        AppTextButton(title = R.string.pdf_open) { open(state.saved!!) }
                                    }
                                } else {
                                    AppButton(titleResId = R.string.pdf_unlock_save) {
                                        target.launch(getString(R.string.pdf_unlock_new_name, state.name.orEmpty().removeSuffix(".pdf")) + ".pdf")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        })
    }

    private fun isDone(result: UnlockResult?) = result == UnlockResult.UNLOCKED || result == UnlockResult.UNLOCKED_KEEPING_RESTRICTIONS

    private fun message(result: UnlockResult?): Int? = when (result) {
        null -> null
        UnlockResult.NOT_PROTECTED -> R.string.pdf_unlock_not_protected
        UnlockResult.NEEDS_PASSWORD -> R.string.pdf_unlock_needs_password
        UnlockResult.WRONG_PASSWORD -> R.string.pdf_unlock_wrong
        UnlockResult.NEEDS_OWNER_PASSWORD -> R.string.pdf_unlock_needs_owner
        UnlockResult.UNLOCKED -> R.string.pdf_unlock_done
        UnlockResult.UNLOCKED_KEEPING_RESTRICTIONS -> R.string.pdf_unlock_done_limits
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

        fun show(context: Context) = context.startActivity(Intent(context, UnlockPdfActivity::class.java))
    }
}
