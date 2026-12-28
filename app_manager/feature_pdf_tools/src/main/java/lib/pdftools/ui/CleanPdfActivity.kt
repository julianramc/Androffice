package lib.pdftools.ui

import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.pdftools.R
import lib.pdftools.SharedFiles
import lib.pdftools.WorkFolder
import lib.pdftools.clean.PdfCleaner
import lib.toolkit.base.managers.utils.EditorsContract
import java.io.File

/** Shares a copy of the PDF in the intent's data without its author's data; it shows nothing of its own. */
class CleanPdfActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val source = intent.data?.path?.let(::File)?.takeIf { it.isFile }
        if (source == null || savedInstanceState != null) return finish()
        val comments = intent.getBooleanExtra(EditorsContract.KEY_CLEAN_COMMENTS, false)
        PDFBoxResourceLoader.init(applicationContext)
        lifecycleScope.launch {
            val shared = withContext(Dispatchers.IO) {
                val work = WorkFolder(cacheDir, "pdf-clean")
                try {
                    val target = File(work.folder, "clean.pdf")
                    if (PdfCleaner.clean(source, target, comments, work.folder)) Result.success(SharedFiles.put(cacheDir, listOf(target to source.name)))
                    else Result.success(null)
                } catch (e: Exception) {
                    Result.failure(e)
                } catch (e: OutOfMemoryError) {
                    Result.failure(e)
                } finally {
                    work.close()
                }
            }
            val files = shared.getOrNull()
            when {
                files != null -> sharePdfs(files)
                shared.isSuccess -> tell(R.string.pdf_clean_signed)
                else -> {
                    Log.w("CleanPdfActivity", "can't clean the PDF", shared.exceptionOrNull())
                    tell(R.string.pdf_clean_failed)
                }
            }
            finish()
        }
    }

    private fun tell(text: Int) = Toast.makeText(applicationContext, text, Toast.LENGTH_LONG).show()
}
