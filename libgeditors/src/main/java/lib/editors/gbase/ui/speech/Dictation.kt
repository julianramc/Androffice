package lib.editors.gbase.ui.speech

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.speech.ModelDownloadListener
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.widget.PopupMenu
import androidx.annotation.RequiresApi
import lib.editors.gbase.dictation.Dictated
import lib.editors.gbase.dictation.DictationLanguages
import java.util.Locale
import lib.editors.resources.R as Resources

/**
 * Writes what is said at the document's cursor, on the device: Android's own recognizer without the
 * Internet (12 and later), never the one that sends the voice to a server. It goes on listening,
 * sentence after sentence, until it's stopped or nothing is said for a while.
 */
@RequiresApi(Build.VERSION_CODES.S)
internal class Dictation(
    private val activity: Activity,
    private val settings: SharedPreferences,
    private val isCell: Boolean,
    private val host: Host
) : DictationBar.Actions {

    interface Host {
        /** Writes [said] at the cursor: it gets what its paragraph has before it, and gives the text. */
        fun write(said: (before: String) -> String)
        fun undo()
        fun tell(message: String)
    }

    val bar = DictationBar(activity, this)
    val isShown get() = recognizer != null

    private var recognizer: SpeechRecognizer? = null
    private var isListening = false
    private var language = settings.getString(LANGUAGE, null) ?: Locale.getDefault().toLanguageTag()
    // Those that the phone understands without the Internet, and of them those that are on it
    private var supported: List<String> = emptyList()
    private var installed: List<String> = emptyList()
    // How often in a row nothing was said
    private var silences = 0
    private var retries = 0

    fun start() {
        if (recognizer != null) return if (isListening) Unit else listen()
        recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(activity).apply { setRecognitionListener(listener) }
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        silences = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) findLanguages() else listen()
    }

    override fun stop() {
        recognizer?.destroy()
        recognizer = null
        isListening = false
        activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        bar.hide()
    }

    override fun listenOrPause() = if (isListening) pause() else {
        silences = 0
        listen()
    }

    private fun pause() {
        isListening = false
        // What was said until now is still written
        recognizer?.stopListening()
        hint(Resources.string.editors_dictate_paused)
    }

    private fun listen() {
        isListening = true
        hint(Resources.string.editors_dictate_listening)
        recognizer?.startListening(request(language))
    }

    private fun request(language: String) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, activity.packageName)

    private fun hint(text: Int) = bar.show(isListening, activity.getString(text), isHint = true, language)

    private val listener = object : RecognitionListener {

        override fun onPartialResults(results: Bundle) {
            val text = results.text() ?: return
            if (isListening) bar.show(true, text, isHint = false, language)
        }

        override fun onResults(results: Bundle) {
            retries = 0
            val text = results.text()
            if (text == null) return silence()
            silences = 0
            when (val said = Dictated(language, isCell).of(text, "")) {
                Dictated.Said.Undo -> host.undo()
                Dictated.Said.Stop -> return stop()
                is Dictated.Said.Text -> if (said.text.isNotEmpty()) host.write { before ->
                    (Dictated(language, isCell).of(text, before) as Dictated.Said.Text).text
                }
            }
            if (isListening) listen()
        }

        override fun onError(error: Int) {
            if (!isListening) return
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> silence()
                // The last one is still ending
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT ->
                    if (retries++ < RETRIES) bar.view.postDelayed({ if (isListening) listen() }, RETRY_MS) else fail(error)
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                    isListening = false
                    hint(Resources.string.editors_dictate_no_language)
                }
                else -> fail(error)
            }
        }

        override fun onRmsChanged(rmsdB: Float) = bar.loudness(((rmsdB + 2) / 12).coerceIn(0f, 1f))
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = bar.loudness(0f)
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun Bundle.text() = getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }

    // Goes on for a while; the microphone isn't left open for nobody
    private fun silence() {
        if (!isListening) return
        if (++silences < SILENCES) listen() else {
            isListening = false
            hint(Resources.string.editors_dictate_paused)
        }
    }

    private fun fail(error: Int) {
        Log.w(TAG, "error $error")
        stop()
        host.tell(activity.getString(Resources.string.editors_dictate_failed))
    }

    // ---------------------------------------------------------------------------------
    // Languages: the phone downloads each one once

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun findLanguages() {
        hint(Resources.string.editors_dictate_preparing)
        recognizer?.checkRecognitionSupport(request(language), activity.mainExecutor, object : RecognitionSupportCallback {
            override fun onSupportResult(support: RecognitionSupport) {
                if (recognizer == null) return
                installed = support.installedOnDeviceLanguages
                supported = (installed + support.pendingOnDeviceLanguages + support.supportedOnDeviceLanguages).distinct()
                use(language)
            }

            // Some recognizers don't tell: it's tried with the phone's language
            override fun onError(error: Int) {
                Log.w(TAG, "languages unknown: $error")
                if (recognizer != null) listen()
            }
        })
    }

    private fun use(wanted: String) {
        val ready = DictationLanguages.best(wanted, installed)
        val other = DictationLanguages.best(wanted, supported)
        language = ready ?: other ?: wanted
        when {
            ready != null || supported.isEmpty() -> listen()
            other == null -> {
                isListening = false
                hint(Resources.string.editors_dictate_no_language)
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> download(other)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                // Android 13 asks and downloads by itself, without telling how it goes
                recognizer?.triggerModelDownload(request(other))
                isListening = false
                hint(Resources.string.editors_dictate_downloading)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun download(language: String) {
        isListening = false
        hint(Resources.string.editors_dictate_downloading)
        recognizer?.triggerModelDownload(request(language), activity.mainExecutor, object : ModelDownloadListener {
            override fun onProgress(completedPercent: Int) {
                if (recognizer != null) bar.show(false, "${activity.getString(Resources.string.editors_dictate_downloading)} $completedPercent %", isHint = true, language)
            }

            override fun onSuccess() {
                installed = installed + language
                if (recognizer != null) listen()
            }

            // With Wi-Fi or later: the phone decides when
            override fun onScheduled() = Unit

            override fun onError(error: Int) = if (recognizer == null) Unit else fail(error)
        })
    }

    override fun chooseLanguage(anchor: View) {
        val tags = supported.ifEmpty { listOf(language, Locale.getDefault().toLanguageTag()).distinct() }
        val own = activity.resources.configuration.locales.let { list -> (0 until list.size()).map { list[it].language } }
        // The languages of the phone first, then by their name
        val sorted = tags.sortedWith(compareBy({ own.indexOf(Locale.forLanguageTag(it).language).takeIf { place -> place >= 0 } ?: own.size }, ::nameOf))
        PopupMenu(activity, anchor).apply {
            sorted.forEachIndexed { index, tag -> menu.add(GROUP, index, index, nameOf(tag)).isChecked = tag == language }
            menu.setGroupCheckable(GROUP, true, true)
            setOnMenuItemClickListener { item ->
                recognizer?.cancel()
                silences = 0
                settings.edit().putString(LANGUAGE, sorted[item.itemId]).apply()
                use(sorted[item.itemId])
                true
            }
        }.show()
    }

    private fun nameOf(tag: String) = Locale.forLanguageTag(tag).let { it.getDisplayName(it) }.replaceFirstChar { it.titlecase() }

    companion object {
        private const val TAG = "Dictation"
        private const val LANGUAGE = "dictation_language"
        private const val GROUP = 1
        private const val SILENCES = 3
        private const val RETRIES = 5
        private const val RETRY_MS = 300L

        /** Whether the phone understands speech by itself. */
        fun isAvailable(activity: Activity) =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(activity)
    }
}
