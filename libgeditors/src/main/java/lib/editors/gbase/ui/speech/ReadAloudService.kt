package lib.editors.gbase.ui.speech

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import lib.editors.resources.R as Resources

/**
 * Keeps the reading going while the screen is off or another app is in front, with its buttons in
 * the notifications, on the lock screen and on headphones. It has nothing of the document but the
 * [Controls] of the editor of its process, and ends with them.
 */
internal open class ReadAloudService : Service() {

    /** What reads, in the editor. */
    interface Controls {
        val title: String
        val isPlaying: Boolean
        /** Brings the document to the front. */
        val open: Intent
        fun play()
        fun pause()
        fun next()
        fun previous()
        fun stop()
    }

    // Both windows may be read: one goes on when the other is paused
    protected open val notificationId = 7301

    private lateinit var session: MediaSession
    private var wakeLock: PowerManager.WakeLock? = null
    // The buttons of headphones go to the app that sounds, and the one that sounds is the device's
    // voice: silence of its own while it reads brings them here
    private val silence = lazy {
        AudioTrack.Builder()
            .setAudioAttributes(DeviceVoice.ATTRIBUTES)
            .setAudioFormat(
                AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(SILENCE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(2 * SILENCE_RATE)
            .build()
            .apply {
                write(ShortArray(SILENCE_RATE), 0, SILENCE_RATE)
                setLoopPoints(0, SILENCE_RATE, -1)
            }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = this
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(Resources.string.editors_read_aloud_channel), NotificationManager.IMPORTANCE_LOW)
        )
        wakeLock = getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "androffice:reading")?.apply {
            setReferenceCounted(false)
        }
        session = MediaSession(this, "ReadAloud").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { controls?.play() }
                override fun onPause() { controls?.pause() }
                override fun onSkipToNext() { controls?.next() }
                override fun onSkipToPrevious() { controls?.previous() }
                override fun onStop() { controls?.stop() }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            PLAY -> controls?.play()
            PAUSE -> controls?.pause()
            NEXT -> controls?.next()
            PREVIOUS -> controls?.previous()
            STOP -> controls?.stop()
        }
        update()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (running === this) running = null
        wakeLock?.let { if (it.isHeld) it.release() }
        if (silence.isInitialized()) runCatching { silence.value.release() }
        session.release()
        super.onDestroy()
    }

    private fun update() {
        val reading = controls
        // Started as a service in the foreground, it has to show as one even if it ends at once
        val notification = notification(reading)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(notificationId, notification)
        if (reading == null) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        wakeLock?.let { if (reading.isPlaying) it.acquire(WAKE_MS) else if (it.isHeld) it.release() }
        hold(reading.isPlaying)
        session.setMetadata(MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, reading.title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, getString(Resources.string.editors_read_aloud))
            .build())
        session.setPlaybackState(PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP)
            .setState(
                if (reading.isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                PlaybackState.PLAYBACK_POSITION_UNKNOWN, if (reading.isPlaying) 1f else 0f
            )
            .build())
    }

    private fun hold(isPlaying: Boolean) {
        if (!isPlaying && !silence.isInitialized()) return
        runCatching {
            val track = silence.value
            val isOn = track.playState == AudioTrack.PLAYSTATE_PLAYING
            if (isPlaying && !isOn) track.play() else if (!isPlaying && isOn) track.pause()
        }.onFailure { Log.w(TAG, "Headphones' buttons may not work", it) }
    }

    private fun notification(reading: Controls?): Notification {
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(Resources.drawable.ic_editor_read_aloud)
            .setContentTitle(reading?.title.orEmpty())
            .setContentText(getString(Resources.string.editors_read_aloud))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(reading?.isPlaying == true)
        if (reading == null) return builder.build()
        return builder
            .setContentIntent(PendingIntent.getActivity(this, notificationId, reading.open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setDeleteIntent(command(STOP))
            .addAction(action(Resources.drawable.ic_editor_skip_previous, Resources.string.editors_read_aloud_previous, PREVIOUS))
            .addAction(
                if (reading.isPlaying) action(Resources.drawable.ic_editor_pause, Resources.string.editors_read_aloud_pause, PAUSE)
                else action(Resources.drawable.ic_editor_play, Resources.string.editors_read_aloud_play, PLAY)
            )
            .addAction(action(Resources.drawable.ic_editor_skip_next, Resources.string.editors_read_aloud_next, NEXT))
            .addAction(action(Resources.drawable.ic_editor_close, Resources.string.editors_read_aloud_stop, STOP))
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    private fun action(icon: Int, title: Int, action: String) =
        Notification.Action.Builder(Icon.createWithResource(this, icon), getString(title), command(action)).build()

    private fun command(action: String) = PendingIntent.getService(
        this, 0, Intent(this, javaClass).setAction(action), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    companion object {
        private const val TAG = "ReadAloud"
        private const val CHANNEL = "read_aloud"
        private const val PLAY = "play"
        private const val PAUSE = "pause"
        private const val NEXT = "next"
        private const val PREVIOUS = "previous"
        private const val STOP = "stop"
        private const val SILENCE_RATE = 8000
        // Renewed with each sentence: nothing stays awake if the reading breaks off
        private const val WAKE_MS = 5 * 60 * 1000L

        // Of this process: the service runs in the editor's (see ReadAloudSecondService)
        private var controls: Controls? = null
        private var running: ReadAloudService? = null

        /** The reading started, went on or paused. */
        fun update(context: Context, service: Class<out ReadAloudService>, reading: Controls) {
            controls = reading
            // From the background Android may not allow to start it: the reading goes on while it can
            running?.update() ?: runCatching { context.startForegroundService(Intent(context, service)) }
                .onFailure { Log.w(TAG, "No service to read in the background", it) }
        }

        fun end(reading: Controls) {
            if (controls !== reading) return
            controls = null
            running?.update()
        }
    }
}

/** The one of the second window's process. */
internal class ReadAloudSecondService : ReadAloudService() {
    override val notificationId = 7302
}
