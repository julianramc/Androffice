package lib.editors.gbase.ui.speech

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import lib.editors.gbase.speech.Player
import lib.editors.gbase.speech.Voices
import java.util.Locale

/**
 * The device's own voice (Android's text to speech), with voices that need no network. What it tells
 * comes on the main thread.
 */
internal class DeviceVoice(context: Context, private val listener: Listener) : Player.Voice {

    interface Listener {
        fun onStart(id: String)
        fun onWord(id: String, start: Int, end: Int)
        fun onDone(id: String)
        fun onError(id: String)
    }

    private val main = Handler(Looper.getMainLooper())
    private val ready = CompletableDeferred<Boolean>()
    private val engine = TextToSpeech(context.applicationContext) { status -> ready.complete(status == TextToSpeech.SUCCESS) }
    private var installed: Map<String, Voice> = emptyMap()

    /** Its voices, once [load] is done. */
    var voices: List<Voices.Voice> = emptyList()
        private set

    /** Which voice reads a language: the one chosen for it, or the best. */
    var choose: (language: String) -> Voices.Voice? = { null }
    var rate = 1f

    init {
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) {
                // Not what it says: logs are no place for a document's text
                Log.i(TAG, "says $id")
                tell { onStart(id) }
            }
            override fun onDone(id: String) = tell { onDone(id) }
            override fun onRangeStart(id: String, start: Int, end: Int, frame: Int) = tell { onWord(id, start, end) }
            override fun onError(id: String, errorCode: Int) {
                Log.w(TAG, "The voice failed: $errorCode")
                tell { onError(id) }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String) = tell { onError(id) }
        })
        engine.setAudioAttributes(ATTRIBUTES)
    }

    private fun tell(what: Listener.() -> Unit) {
        main.post { listener.what() }
    }

    /** Waits for the voice and reads which ones there are; false when the device has none. */
    suspend fun load(): Boolean {
        if (withTimeoutOrNull(START_MS) { ready.await() } != true) return false
        withContext(Dispatchers.IO) {
            installed = runCatching { engine.voices }.getOrNull().orEmpty().filterNotNull().associateBy { it.name }
            voices = installed.values.map { voice ->
                Voices.Voice(
                    voice.name, voice.locale.language, voice.locale.country, voice.quality, voice.isNetworkConnectionRequired,
                    TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in voice.features.orEmpty()
                )
            }
            // Engines that tell no voices, only languages: those they have are on the device
            if (voices.isEmpty()) voices = runCatching { engine.availableLanguages }.getOrNull().orEmpty().filterNotNull().map {
                Voices.Voice(it.toLanguageTag(), it.language, it.country)
            }
        }
        Log.i(TAG, "${voices.size} voices, ${voices.count { !it.needsNetwork && it.installed }} on the device")
        return voices.isNotEmpty()
    }

    override fun speak(id: String, text: String, language: String?, flush: Boolean): Boolean {
        val voice = language?.let(choose)
        if (voice != null) {
            val own = installed[voice.name]
            if (own != null) engine.voice = own else engine.language = Locale.forLanguageTag(voice.name)
        }
        engine.setSpeechRate(rate)
        return engine.speak(text, if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, id) == TextToSpeech.SUCCESS
    }

    override fun stop() {
        engine.stop()
    }

    fun close() {
        engine.stop()
        engine.shutdown()
    }

    companion object {
        private const val TAG = "ReadAloud"
        private const val START_MS = 8000L
        val ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    }
}
