package lib.toolkit.base.managers.utils

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AlertDialog
import lib.toolkit.base.R
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Crash reports kept on the device instead of a crash reporting service. Crashes of the app
 * (uncaught exceptions) are written to its files; crashes in native code and freezes (ANRs) are
 * read from the system's record of how the app last ended. At the next start the user is asked
 * whether to send them ([offerReports]): nothing leaves the device unless the user shares it.
 *
 * Reports include recent errors the app noted ([note]).
 */
object CrashLog {

    private const val TAG = "CrashLog"
    private const val DIRECTORY = "crash-reports"
    private const val PREFERENCES = "lib.toolkit.crash_log"
    private const val KEY_LAST_EXIT = "last_exit"
    // Apart, because crashes in native code were told without where they were before: once, the ones
    // that Android still has are read again
    private const val KEY_LAST_NATIVE_CRASH = "last_native_crash"
    private const val MAX_NOTES = 30
    private const val MAX_TRACE_CHARS = 20_000

    private val notes = ArrayDeque<String>()
    private var reports: CrashReports? = null
    private var appInfo = ""
    private var offered = false

    /** Where the engine writes what it does, for the report of a crash in native code. */
    @Volatile
    var steps: KeptSteps? = null
        private set

    /**
     * Starts recording crashes; call once, when the app starts. [commit]: of the app's sources, which
     * tells apart the builds of a version.
     */
    fun install(context: Context, commit: String = "") {
        val app = context.applicationContext
        reports = CrashReports(File(app.filesDir, DIRECTORY))
        appInfo = appInfo(app, commit)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write("Crash in thread ${thread.name} at ${time()}", stackTrace(error)) }
            previous?.uncaughtException(thread, error)
        }
        runCatching { readExits(app) }.onFailure { Log.w(TAG, "can't read how the app ended", it) }
        // Once those of the process before are read
        steps = runCatching { KeptSteps.open(stepsFile(app, processName())) }.onFailure { Log.w(TAG, "can't keep the steps", it) }.getOrNull()
    }

    /** An error that didn't crash the app, for the next report. */
    @JvmStatic
    fun note(message: String) {
        Log.w(TAG, message)
        synchronized(notes) {
            notes.addLast("${time()} $message")
            while (notes.size > MAX_NOTES) notes.removeFirst()
        }
    }

    @JvmStatic
    fun note(error: Throwable) = note(stackTrace(error).lineSequence().take(8).joinToString("\n"))

    /** Something the app had to be ended for, though it didn't crash: offered as crashes are. */
    @JvmStatic
    fun report(title: String, details: String) {
        runCatching { write("$title at ${time()}", details, isCrash = false) }.onFailure { Log.w(TAG, "can't write the report", it) }
    }

    /** Whether there are reports to look at, also those that were shared. */
    fun hasReports(): Boolean = reports?.all().orEmpty().isNotEmpty()

    /** Asks whether to send the reports not shared yet, once per start of the app. */
    fun offerReports(activity: Activity) {
        val pending = reports?.pending().orEmpty()
        if (pending.isEmpty() || offered) return
        val title = if (reports?.haveCrash(pending) == true) R.string.crash_log_title else R.string.crash_log_problem_title
        // Not before the user answers: turning the phone, or another language, takes the dialog away
        show(activity, pending, title, R.string.crash_log_later) { offered = true }
    }

    /** All the reports, when the user asks for them; [onAnswer]: they may have been deleted. */
    fun showReports(activity: Activity, onAnswer: () -> Unit) =
        show(activity, reports?.all().orEmpty(), R.string.crash_log_reports, R.string.common_cancel, onAnswer)

    // Sending shares them as text; they stay, because nothing tells whether they got anywhere
    private fun show(activity: Activity, files: List<File>, title: Int, later: Int, onAnswer: () -> Unit) {
        AlertDialog.Builder(activity)
            .setTitle(title)
            .setMessage(R.string.crash_log_message)
            .setPositiveButton(R.string.crash_log_send) { _, _ ->
                val intent = Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, activity.getString(R.string.crash_log_subject))
                    .putExtra(Intent.EXTRA_TEXT, files.joinToString("\n\n") { it.readText() })
                runCatching { activity.startActivity(Intent.createChooser(intent, activity.getString(R.string.crash_log_send))) }
                    .onSuccess { reports?.share(files) }
                onAnswer()
            }
            .setNegativeButton(R.string.crash_log_discard) { _, _ ->
                files.forEach { it.delete() }
                onAnswer()
            }
            .setNeutralButton(later) { _, _ -> onAnswer() }
            .setOnCancelListener { onAnswer() }
            .show()
    }

    // Native crashes and ANRs since the last start (Android 11 and later)
    private fun readExits(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val exits = context.getSystemService(ActivityManager::class.java)
            ?.getHistoricalProcessExitReasons(context.packageName, 0, 0).orEmpty()
        val last = exits.maxOfOrNull { it.timestamp } ?: return
        // The newest is written the last
        for (exit in exits.asReversed()) {
            val isNative = exit.reason == ApplicationExitInfo.REASON_CRASH_NATIVE
            if (!isNative && exit.reason != ApplicationExitInfo.REASON_ANR) continue
            if (exit.timestamp <= preferences.getLong(if (isNative) KEY_LAST_NATIVE_CRASH else KEY_LAST_EXIT, 0)) continue
            // The app didn't stop then
            if (ModelProcesses.isOne(exit.processName)) continue
            val trace = runCatching { traceOf(exit, isNative) }.onFailure { Log.w(TAG, "can't read the trace", it) }.getOrNull()
            // Those of the last time that process ran
            val steps = if (exit !== exits.first { it.processName == exit.processName }) emptyList() else KeptSteps.read(stepsFile(context, exit.processName))
            val details = listOfNotNull(exit.description, trace, steps.takeIf { it.isNotEmpty() }?.joinToString("\n", "\nThe engine's last steps:\n"))
            write("${if (isNative) "Crash in native code" else "Not responding (ANR)"} at ${format(exit.timestamp)} in ${exit.processName}", details.joinToString("\n"))
        }
        preferences.edit().putLong(KEY_LAST_EXIT, last).putLong(KEY_LAST_NATIVE_CRASH, last).apply()
    }

    // Each process has its own: the part of its name after the colon
    private fun stepsFile(context: Context, processName: String) =
        File(context.filesDir, "$DIRECTORY/steps${processName.substringAfter(':', "").let { if (it.isEmpty()) "" else "-$it" }}")

    private fun processName(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) Application.getProcessName() else ""

    // ANRs come with the threads' stacks as text; native crashes (Android 12 and later) as a tombstone
    @RequiresApi(Build.VERSION_CODES.R)
    private fun traceOf(exit: ApplicationExitInfo, isNative: Boolean): String? = exit.traceInputStream?.use { stream ->
        if (isNative) Tombstone.describe(stream.readBytes()) else stream.bufferedReader().readText().take(MAX_TRACE_CHARS)
    }

    private fun write(title: String, details: String, isCrash: Boolean = true) {
        val recent = synchronized(notes) { notes.toList() }
        val text = buildString {
            appendLine(title)
            appendLine(appInfo)
            appendLine()
            appendLine(details)
            if (recent.isNotEmpty()) {
                appendLine()
                appendLine("Recent errors:")
                recent.forEach { appendLine(it) }
            }
        }
        reports?.write(text, System.currentTimeMillis(), isCrash)
    }

    private fun appInfo(context: Context, commit: String): String {
        val version = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "${info.versionName} (${if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()})"
        }.getOrDefault("?")
        val build = if (commit.isEmpty()) "" else ", $commit"
        return "${context.packageName} $version$build, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), " +
            "${Build.MANUFACTURER} ${Build.MODEL}, ${Build.SUPPORTED_ABIS.firstOrNull()}"
    }

    private fun stackTrace(error: Throwable): String =
        StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()

    private fun time() = format(System.currentTimeMillis())

    private fun format(time: Long) = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(time))
}
