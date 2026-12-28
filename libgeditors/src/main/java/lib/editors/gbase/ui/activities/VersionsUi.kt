package lib.editors.gbase.ui.activities

import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import android.util.Log
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.editors.gbase.draft.VersionStore
import lib.editors.resources.R as Resources

/** What the document was before it was saved over, kept on this device to bring it back (see [VersionStore]). */
internal class VersionsUi(
    private val activity: AppCompatActivity,
    private val panels: PanelHost,
    private val versions: VersionStore,
    /** Where files are copied for a moment. */
    private val cache: () -> File,
    private val uri: () -> Uri?,
    /** The document's name without its extension. */
    private val name: () -> String,
    private val deliverCopy: (file: File, name: String) -> String,
    /** Saves the changes there are, then runs the action if that worked. */
    private val saveFirst: (then: () -> Unit) -> Unit,
    /** Opens the document again, whose file changed. */
    private val reopen: () -> Unit
) : PanelBuilder<Unit>(activity) {

    fun show() {
        val uri = uri() ?: return
        activity.lifecycleScope.launch {
            val found = withContext(Dispatchers.IO) { onCopy(uri) { versions.of(it) } }.orEmpty()
            show(found, uri)
        }
    }

    /**
     * Puts [file] in the place of what [uri] has, which is kept if [keeps]. Not on the main thread.
     * Returns whether it was written.
     */
    fun replace(uri: Uri, file: File, extension: String, keeps: Boolean, always: Boolean = false): Boolean {
        fun write() = runCatching {
            activity.contentResolver.openOutputStream(uri, "wt")?.use { output -> file.inputStream().use { it.copyTo(output) } }
        }.getOrNull() != null
        if (!keeps) return write()
        // Read before it is gone; a document that can't be read is written all the same
        var written: Boolean? = null
        onCopy(uri) { before ->
            written = write()
            if (written == true) versions.keep(before, file, extension, always)
        }
        return written ?: write()
    }

    // What the document's file has now, copied for [use]
    private fun <T> onCopy(uri: Uri, use: (File) -> T): T? {
        val copy = File(cache().apply { mkdirs() }, "version-${UUID.randomUUID()}")
        return try {
            activity.contentResolver.openInputStream(uri)?.use { input -> copy.outputStream().use { input.copyTo(it) } } ?: return null
            use(copy)
        } catch (error: Exception) {
            Log.w(TAG, "the file couldn't be read", error)
            null
        } finally {
            copy.delete()
        }
    }

    private fun show(found: List<VersionStore.Version>, uri: Uri) {
        lateinit var panel: PanelHost.Panel
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(16), 0, dp(16), dp(24))
            addView(TextView(activity).apply { setText(if (found.isEmpty()) Resources.string.editors_versions_none else Resources.string.editors_versions_help) })
            for (version in found) button(activity.getString(Resources.string.editors_versions_until, time(version), Formatter.formatShortFileSize(activity, version.size))) {
                panel.dismiss()
                choose(version, uri)
            }.gravity = Gravity.CENTER_VERTICAL or Gravity.START
            if (found.isNotEmpty()) button(activity.getString(Resources.string.editors_versions_forget)) {
                panel.dismiss()
                forget(uri)
            }
        }
        panel = panels.show(activity.getString(Resources.string.editors_versions), content) {}
    }

    private fun time(version: VersionStore.Version) = DateUtils.formatDateTime(
        activity, version.replacedAt, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL
    )

    private fun choose(version: VersionStore.Version, uri: Uri) {
        EditorDialog(activity)
            .setTitle(activity.getString(Resources.string.editors_versions_until, time(version), Formatter.formatShortFileSize(activity, version.size)))
            .setMessage(Resources.string.editors_versions_restore_message)
            .setPositiveButton(Resources.string.editors_versions_restore) { _, _ -> saveFirst { restore(version, uri) } }
            .setNeutralButton(Resources.string.editors_versions_copy) { _, _ -> copy(version) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun restore(version: VersionStore.Version, uri: Uri) {
        activity.lifecycleScope.launch {
            val restored = withContext(Dispatchers.IO) {
                // Its place among the versions can go with this save
                val file = File(cache().apply { mkdirs() }, "restored-${UUID.randomUUID()}")
                try {
                    runCatching { version.file.copyTo(file) }.isSuccess && replace(uri, file, version.file.extension, keeps = true, always = true)
                } finally {
                    file.delete()
                }
            }
            tell(if (restored) Resources.string.editors_versions_restored else Resources.string.editors_versions_failed)
            if (restored) reopen()
        }
    }

    private fun copy(version: VersionStore.Version) {
        // Without what a file's name can't have
        val time = time(version).replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), ".").replace(Regex("\\p{Zs}"), " ")
        val file = "${activity.getString(Resources.string.editors_versions_copy_name, name(), time)}.${version.file.extension}"
        activity.lifecycleScope.launch {
            val message = withContext(Dispatchers.IO) { runCatching { deliverCopy(version.file, file) }.getOrNull() }
            if (message == null) tell(Resources.string.editors_versions_failed) else Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun forget(uri: Uri) {
        EditorDialog(activity)
            .setTitle(Resources.string.editors_versions_forget)
            .setMessage(Resources.string.editors_versions_forget_message)
            .setPositiveButton(Resources.string.editors_delete) { _, _ ->
                activity.lifecycleScope.launch(Dispatchers.IO) { onCopy(uri) { versions.forget(it) } }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun tell(message: Int) = Toast.makeText(activity, message, Toast.LENGTH_LONG).show()

    private companion object {
        const val TAG = "VersionsUi"
    }
}
