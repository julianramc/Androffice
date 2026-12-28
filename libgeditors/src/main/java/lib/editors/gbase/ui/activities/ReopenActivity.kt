package lib.editors.gbase.ui.activities

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import java.io.File
import lib.editors.resources.R as Resources

/**
 * Shows while a document is opened again in a new process: the engine's thread can't be stopped, so
 * when what it does doesn't end, its process has to. This one is in a process of its own, over the
 * editor, which ends its process once it is stopped ([BaseEditorActivity]); Android then brings the
 * editor back, as any app it ended in the background, with the document as it was kept.
 */
internal class ReopenActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private var waited = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val density = resources.displayMetrics.density
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(ContextCompat.getColor(context, Resources.color.editors_bar))
            addView(ProgressBar(context))
            addView(TextView(context).apply {
                setText(Resources.string.editors_reopening)
                setTextColor(ContextCompat.getColor(context, Resources.color.editors_icon))
                textSize = 16f
                setPadding(0, (16 * density).toInt(), 0, 0)
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        })
        check()
    }

    private fun check() {
        val process = intent.getIntExtra(EXTRA_PROCESS, 0)
        if (process == 0 || !File("/proc/$process").exists()) {
            finish()
            return
        }
        // It should have ended by itself
        if (waited >= PATIENCE_MS) Process.killProcess(process)
        waited += CHECK_MS
        handler.postDelayed(::check, CHECK_MS)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
    }

    // The editor isn't there yet
    @Suppress("OVERRIDE_DEPRECATION", "MissingSuperCall")
    override fun onBackPressed() = Unit

    companion object {
        private const val EXTRA_PROCESS = "lib.editors.gbase.PROCESS"
        private const val CHECK_MS = 100L
        private const val PATIENCE_MS = 5_000L

        /** Over the editor of this process, which ends it. */
        fun intent(context: Context): Intent =
            Intent(context, ReopenActivity::class.java).putExtra(EXTRA_PROCESS, Process.myPid())
    }
}
