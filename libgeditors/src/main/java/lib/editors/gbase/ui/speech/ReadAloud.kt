package lib.editors.gbase.ui.speech

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.util.Log
import android.view.View
import android.widget.PopupMenu
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.editors.gbase.ui.activities.EditorDialog
import lib.editors.gbase.speech.Player
import lib.editors.gbase.speech.Reading
import lib.editors.gbase.speech.Sentence
import lib.editors.gbase.speech.SpokenLanguage
import lib.editors.gbase.speech.Voices
import java.text.DecimalFormat
import java.util.Locale
import lib.editors.resources.R as Resources

/**
 * Reads the document aloud with the device's voice, without the internet: from the cursor or what
 * is seen on, marking where it is, also with the screen off ([ReadAloudService]). [host] says what
 * there is to read.
 */
internal class ReadAloud(
    private val activity: Activity,
    private val scope: CoroutineScope,
    private val settings: SharedPreferences,
    private val service: Class<out ReadAloudService>,
    private val host: Host
) : ReadAloudBar.Actions, ReadAloudService.Controls {

    interface Host {
        val name: String
        /** The document's text from its engine or file; null while there is none open. */
        suspend fun source(): SpeechSource?
        /** There is nothing to read (a scanned PDF, for example). */
        fun onNoText()
    }

    val bar = ReadAloudBar(activity, this)
    val isShown get() = source != null

    private var source: SpeechSource? = null
    private var reading: Reading? = null
    private var player: Player? = null
    private var voice: DeviceVoice? = null
    // The language of the document; others' passages are read in their own if there is a voice
    private var language = Locale.getDefault().language
    private var starting: Job? = null
    private var showing: Job? = null
    private var jump = false

    private val audio get() = activity.getSystemService(AudioManager::class.java)
    // Paused by a call or a message: it goes on after it
    private var interrupted = false
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(DeviceVoice.ATTRIBUTES)
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener { change ->
            when (change) {
                AudioManager.AUDIOFOCUS_GAIN -> if (interrupted) play()
                AudioManager.AUDIOFOCUS_LOSS -> pause()
                else -> if (player?.isPlaying == true) {
                    pause()
                    interrupted = true
                }
            }
        }
        .build()

    // Headphones unplugged: not on aloud for everyone
    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = pause()
    }
    private var isListening = false

    /** From the cursor, the selection or what is seen; again while it reads, it goes on from there. */
    fun start() {
        starting?.cancel()
        starting = scope.launch {
            val opened = host.source() ?: return@launch
            try {
                val text = Reading(opened)
                val first = text.first(opened.start())
                if (first == null) {
                    opened.close()
                    host.onNoText()
                    return@launch
                }
                val sample = text.sample(first, SAMPLE)
                val device = voice ?: DeviceVoice(activity, voiceListener).also { voice = it }
                if (!device.load()) {
                    opened.close()
                    noVoices()
                    return@launch
                }
                device.choose = ::voiceFor
                device.rate = settings.getFloat(RATE, 1f)
                val spoken = SpokenLanguage.of(sample) ?: Locale.getDefault().language
                if (voiceFor(spoken) == null) {
                    val other = device.voices.filter { !it.needsNetwork && it.installed }
                        .let { voices -> voiceFor(Locale.getDefault().language) ?: voices.firstOrNull() }
                    askForVoice(spoken, other) { anyway ->
                        if (anyway) begin(opened, text, first, other?.language ?: spoken) else scope.launch { opened.close() }
                    }
                    return@launch
                }
                begin(opened, text, first, spoken)
            } catch (e: Exception) {
                if (source !== opened) withContext(NonCancellable) { opened.close() }
                throw e
            }
        }
    }

    private fun begin(opened: SpeechSource, text: Reading, first: Sentence, spoken: String) {
        end()
        source = opened
        reading = text
        language = spoken
        val device = voice ?: return
        player = Player(scope, text, device, screen) { block ->
            SpokenLanguage.of(block.text, sure = true)?.takeIf { voiceFor(it) != null } ?: language
        }
        interrupted = false
        if (audio?.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) Log.i(TAG, "Another app keeps the sound")
        player?.play(first)
    }

    private val voiceListener = object : DeviceVoice.Listener {
        override fun onStart(id: String) { player?.onStart(id) }
        override fun onWord(id: String, start: Int, end: Int) { player?.onWord(id, start, end) }
        override fun onDone(id: String) { player?.onDone(id) }
        override fun onError(id: String) { player?.onError(id) }
    }

    private val screen = object : Player.Screen {
        override fun show(sentence: Sentence, word: IntRange?, jumped: Boolean) {
            val shown = source ?: return
            showing?.cancel()
            // The next word can come before the sentence it went to is shown
            jump = jump || jumped
            showing = scope.launch {
                shown.show(sentence, word, jump)
                jump = false
            }
            // Renews what keeps the device awake
            if (word == null) ReadAloudService.update(activity, service, this@ReadAloud)
        }
        override fun onPlaying(isPlaying: Boolean) = update()
        override fun onEnd() = stop()
        override fun onFailure() {
            Toast.makeText(activity, Resources.string.editors_read_aloud_failed, Toast.LENGTH_LONG).show()
        }
    }

    private fun update() {
        val isPlaying = player?.isPlaying == true
        bar.update(isPlaying, rateLabel(settings.getFloat(RATE, 1f)))
        ReadAloudService.update(activity, service, this)
        if (isPlaying != isListening) {
            if (isPlaying) activity.registerReceiver(unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
            else activity.unregisterReceiver(unplugged)
            isListening = isPlaying
        }
    }

    /** The document was edited or laid out anew: it goes on with the text as it is now. */
    fun onChanged() {
        reading?.changed()
        val sentence = player?.sentence ?: return
        val shown = source ?: return
        showing?.cancel()
        showing = scope.launch { shown.show(sentence, null, jumped = false) }
    }

    /** Ends the reading; [close]: for good, with the editor. */
    override fun stop() {
        starting?.cancel()
        end()
        bar.hide()
    }

    private fun end() {
        showing?.cancel()
        player?.stop()
        player = null
        reading = null
        audio?.abandonAudioFocusRequest(focus)
        if (isListening) activity.unregisterReceiver(unplugged)
        isListening = false
        ReadAloudService.end(this)
        source?.let { over ->
            over.clear()
            CoroutineScope(Dispatchers.Main).launch { over.close() }
        }
        source = null
    }

    fun close() {
        stop()
        voice?.close()
        voice = null
    }

    // ---------------------------------------------------------------------------------
    // Its buttons, also outside of the editor

    override val title get() = host.name
    override val isPlaying get() = player?.isPlaying == true
    override val open: Intent get() = ReadAloudOpenActivity.intent(activity, activity.taskId)

    override fun play() {
        interrupted = false
        val paused = player ?: return
        audio?.requestAudioFocus(focus)
        paused.resume()
    }

    override fun pause() {
        interrupted = false
        player?.pause()
    }

    override fun playOrPause() = if (isPlaying) pause() else play()

    override fun next() { player?.next() }

    override fun previous() { player?.previous() }

    override fun chooseSpeed(anchor: View) {
        val rates = RATES
        val chosen = settings.getFloat(RATE, 1f)
        PopupMenu(activity, anchor).apply {
            rates.forEachIndexed { index, rate ->
                menu.add(1, index, index, rateLabel(rate)).isChecked = rate == chosen
            }
            menu.setGroupCheckable(1, true, true)
            setOnMenuItemClickListener { item ->
                settings.edit().putFloat(RATE, rates[item.itemId]).apply()
                voice?.rate = rates[item.itemId]
                update()
                player?.again()
                true
            }
        }.show()
    }

    override fun chooseVoice(anchor: View) {
        val device = voice ?: return
        val voices = Voices.of(device.voices, language, Locale.getDefault().country)
        val chosen = voiceFor(language)
        val counts = mutableMapOf<String, Int>()
        PopupMenu(activity, anchor).apply {
            voices.forEachIndexed { index, voice ->
                val name = Locale(voice.language, voice.country).displayName
                val number = counts.merge(name, 1, Int::plus)
                menu.add(1, index, index, activity.getString(Resources.string.editors_read_aloud_voice_name, name, number)).isChecked = voice == chosen
            }
            menu.setGroupCheckable(1, true, true)
            menu.add(2, voices.size, voices.size, Resources.string.editors_read_aloud_more_voices)
            setOnMenuItemClickListener { item ->
                val picked = voices.getOrNull(item.itemId)
                if (picked == null) {
                    pause()
                    openVoiceSettings()
                } else {
                    settings.edit().putString(VOICE + Voices.iso3(language), picked.name).apply()
                    player?.again()
                }
                true
            }
        }.show()
    }

    private fun voiceFor(language: String): Voices.Voice? = Voices.choose(
        voice?.voices.orEmpty(), language, Locale.getDefault().country, settings.getString(VOICE + Voices.iso3(language), null)
    )

    private fun rateLabel(rate: Float) = activity.getString(Resources.string.editors_read_aloud_speed_value, DecimalFormat("0.##").format(rate))

    /** [onAnswer]: whether to read with the [other] voice there is. */
    private fun askForVoice(language: String, other: Voices.Voice?, onAnswer: (Boolean) -> Unit) {
        val name = Locale(language).displayLanguage
        var anyway = false
        EditorDialog(activity)
            .setTitle(Resources.string.editors_read_aloud_no_voice_title)
            .setMessage(activity.getString(Resources.string.editors_read_aloud_no_voice, name))
            .setPositiveButton(Resources.string.editors_read_aloud_get_voice) { _, _ -> openVoiceSettings() }
            .setNegativeButton(android.R.string.cancel, null)
            .apply { if (other != null) setNeutralButton(Resources.string.editors_read_aloud_anyway) { _, _ -> anyway = true } }
            .setOnDismissListener { onAnswer(anyway) }
            .show()
    }

    // Nothing that reads, or without a voice
    private fun noVoices() {
        voice?.close()
        voice = null
        askForVoice(Locale.getDefault().language, null) {}
    }

    private fun openVoiceSettings() {
        val intents = listOf(Intent("com.android.settings.TTS_SETTINGS"), Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
        if (intents.none { runCatching { activity.startActivity(it) }.isSuccess }) {
            Toast.makeText(activity, Resources.string.editors_read_aloud_failed, Toast.LENGTH_LONG).show()
        }
    }

    private companion object {
        const val TAG = "ReadAloud"
        const val RATE = "read_aloud_rate"
        const val VOICE = "read_aloud_voice_"
        const val SAMPLE = 1500
        val RATES = floatArrayOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f)
    }
}
