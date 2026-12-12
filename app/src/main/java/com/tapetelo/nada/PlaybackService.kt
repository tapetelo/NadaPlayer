package com.tapetelo.nada

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.tapetelo.nada.audio.SoftBassBoostProcessor
import com.tapetelo.nada.audio.VisualizerTap
import com.tapetelo.nada.eq.AudioEffectsManager
import com.tapetelo.nada.widget.NadaWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Background playback service (Media3).
 *
 * Owns the ExoPlayer + MediaSession so playback continues with the
 * notification / lock-screen controls while the app UI is closed.
 *
 * The service also owns the audio-effects lifecycle through
 * [AudioEffectsManager]: effects are attached to the player's audio
 * session when the player is created and whenever the session id
 * changes, and released only when this service is destroyed. The
 * Equalizer screen never owns or releases effects.
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        // Audio chain: the custom soft bass boost (low-shelf DSP, see
        // SoftBassBoost.kt) runs first, then a TeeAudioProcessor
        // copies every buffer to VisualizerTap for the Now Playing
        // visualizer — so the visualizer and vinyl glow reflect the
        // boosted bass (no RECORD_AUDIO needed).
        @OptIn(UnstableApi::class)
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(
                        arrayOf(
                            SoftBassBoostProcessor(),
                            TeeAudioProcessor(VisualizerTap.sink)
                        )
                    )
                    .build()
            }
        }

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        // Attach audio effects now (session id may still be 0) and again
        // whenever ExoPlayer reports a new audio session id.
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                _audioSessionId.value = audioSessionId
                AudioEffectsManager.attach(audioSessionId)
            }

            // Keep the home-screen widget in sync with every track /
            // play-state change, wherever it came from (app UI,
            // notification, headset, or the widget itself).
            override fun onMediaItemTransition(
                mediaItem: androidx.media3.common.MediaItem?,
                reason: Int
            ) {
                NadaWidgetProvider.updateFromPlayer(this@PlaybackService, player)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                NadaWidgetProvider.updateFromPlayer(this@PlaybackService, player)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                NadaWidgetProvider.updateFromPlayer(this@PlaybackService, player)
            }
        })
        _audioSessionId.value = player.audioSessionId
        AudioEffectsManager.attach(player.audioSessionId)

        // Session activity: tapping the media notification (from the
        // notification shade or the lock screen) must open the app.
        // DefaultMediaNotificationProvider uses the session activity
        // as the notification's content intent, so without this the
        // notification tap does nothing. The extra tells MainActivity
        // to open straight into Now Playing.
        val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, true)
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            sessionActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, player)
            .setId(SESSION_ID)
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Stop playback when the user swipes the app away while paused,
        // keep playing (with notification) when music is actually playing.
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        // Widget keeps showing the last song, marked paused.
        NadaWidgetProvider.markStopped(this)
        // The one and only place audio effects are released.
        AudioEffectsManager.release()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        _audioSessionId.value = 0
        super.onDestroy()
    }

    companion object {
        private const val SESSION_ID = "NadaPlayerSession"

        private val _audioSessionId = MutableStateFlow(0)

        /** Audio session id of the ExoPlayer. 0 = not ready. */
        val audioSessionId: StateFlow<Int> = _audioSessionId.asStateFlow()
    }
}
