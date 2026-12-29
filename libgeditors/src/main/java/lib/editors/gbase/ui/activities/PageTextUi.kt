package lib.editors.gbase.ui.activities

import android.app.Activity
import android.content.Intent
import android.os.Build
import lib.editors.base.engine.PageEditProblem
import lib.editors.gbase.page.PageEditReport
import lib.editors.gbase.page.PageEditStep
import lib.toolkit.base.managers.utils.CrashLog
import lib.editors.resources.R as Resources

/**
 * What "Edit text" of a PDF tells: why a page's text wasn't made editable, with what one can do
 * instead; a word that goes by unseen isn't enough, as the page looks as it did.
 */
internal class PageTextUi(private val activity: Activity, private val canRead: () -> Boolean, private val onStep: (PageEditStep) -> Unit) {

    fun showProblem(problem: PageEditProblem, report: PageEditReport) {
        CrashLog.note(report.text(""))
        val dialog = EditorDialog(activity)
            .setTitle(Resources.string.editors_pdf_edit_text_stays)
            .setMessage(
                when (problem) {
                    PageEditProblem.UNREADABLE -> Resources.string.editors_pdf_edit_text_unreadable
                    PageEditProblem.PICTURE -> Resources.string.editors_pdf_edit_text_picture
                    PageEditProblem.SLOW -> Resources.string.editors_pdf_edit_text_slow
                    PageEditProblem.FAILED -> Resources.string.editors_pdf_edit_text_failed
                    PageEditProblem.CHANGED -> Resources.string.editors_pdf_edit_text_changed
                }
            )
            .setNegativeButton(Resources.string.editors_close, null)
        val steps = PageEditStep.of(problem, canRead())
        fun take(step: PageEditStep) = if (step == PageEditStep.SEND_REPORT) send(report) else onStep(step)
        steps.getOrNull(0)?.let { step -> dialog.setPositiveButton(label(step)) { _, _ -> take(step) } }
        steps.getOrNull(1)?.let { step -> dialog.setNeutralButton(label(step)) { _, _ -> take(step) } }
        dialog.show()
    }

    /** The signature of a document tells that nobody changed it: saved with other text it doesn't hold. */
    fun showSigned(onRead: () -> Unit) {
        EditorDialog(activity)
            .setTitle(Resources.string.editors_pdf_signed_title)
            .setMessage(Resources.string.editors_pdf_signed)
            .setPositiveButton(Resources.string.editors_pdf_signed_go_on, null)
            .setOnDismissListener { onRead() }
            .show()
    }

    private fun label(step: PageEditStep) = when (step) {
        PageEditStep.EDIT_ANYWAY -> Resources.string.editors_pdf_edit_text_anyway
        PageEditStep.READ_PICTURE -> Resources.string.editors_ocr_start
        PageEditStep.WRITE_ON_TOP -> Resources.string.editors_pdf_edit_text_on_top
        PageEditStep.SEND_REPORT -> Resources.string.editors_pdf_edit_text_report
    }

    private fun send(report: PageEditReport) {
        val version = runCatching { activity.packageManager.getPackageInfo(activity.packageName, 0).versionName }.getOrNull()
        val app = "$version, Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}"
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report.text(app))
        runCatching { activity.startActivity(Intent.createChooser(intent, activity.getString(Resources.string.editors_pdf_edit_text_report))) }
            .onFailure { CrashLog.note(it) }
    }
}
