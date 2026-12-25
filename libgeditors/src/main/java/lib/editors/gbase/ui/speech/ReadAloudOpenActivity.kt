package lib.editors.gbase.ui.speech

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle

/**
 * From the notification to the document that is read: brings its window to the front as it was, also
 * when there are two. It shows nothing itself.
 */
internal class ReadAloudOpenActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(TASK, -1)
        val task = getSystemService(ActivityManager::class.java)?.appTasks.orEmpty().firstOrNull { task ->
            val info = runCatching { task.taskInfo }.getOrNull()
            @Suppress("DEPRECATION")
            id == if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info?.taskId else info?.persistentId
        }
        task?.moveToFront()
        finish()
    }

    companion object {
        private const val TASK = "task"

        fun intent(context: Context, taskId: Int): Intent =
            Intent(context, ReadAloudOpenActivity::class.java).putExtra(TASK, taskId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
