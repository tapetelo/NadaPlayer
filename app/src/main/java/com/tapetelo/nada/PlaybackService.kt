package com.tapetelo.nada

import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Background playback service (Media3).
 *
 * Owns the ExoPlayer + MediaSession so playback continues with the
 * notification / lock-screen controls while the app UI is closed.
 * The current audio session id is exposed so the equalizer screen can
 * attach [android.media.audiofx.Equalizer] to the playing stream.
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        _audioSessionId.value = player.audioSessionId

        mediaSession = MediaSession.Builder(this, player)
            .setId(SESSION_ID)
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

        /** Audio session id of the ExoPlayer, for the equalizer. 0 = not ready. */
        val audioSessionId: StateFlow<Int> = _audioSessionId.asStateFlow()
    }
}
