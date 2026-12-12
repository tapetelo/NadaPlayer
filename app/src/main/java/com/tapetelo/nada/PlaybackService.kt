package com.tapetelo.nada

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.audio.AudioProcessor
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
import com.tapetelo.nada.data.SettingsRepository
import com.tapetelo.nada.eq.AudioEffectsManager
import com.tapetelo.nada.widget.NadaWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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
 *
 * Audio settings (Settings → Audio settings) are applied here, where
 * playback actually happens, so they work with the UI closed and take
 * effect immediately:
 *  - Crossfade: a second, short-lived ExoPlayer starts the next song
 *    ~4 s before the current one ends while the volumes cross
 *    (equal-power curve); the main session player then seeks into
 *    the next song at the position the fade player reached. The
 *    media session, queue, notification, widget, restore state, and
 *    audio effects all stay on the main player — the fade player is
 *    only an overlap voice (with the same soft-bass DSP, without the
 *    visualizer tee and without audio-focus handling, so it can
 *    never fight the main player). Pausing, skipping, or seeking
 *    during a fade cancels it cleanly and restores full volume.
 *  - Gapless off (and crossfade off): playback pauses just before
 *    the song ends, waits ~1 s of silence, then starts the next
 *    song. Any user action during the pause wins.
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var mainPlayer: ExoPlayer? = null
    private lateinit var audioAttributes: AudioAttributes

    private val serviceScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // Audio settings, mirrored from DataStore.
    private var crossfadeEnabled = false
    private var gaplessEnabled = true

    // Crossfade state.
    private var fadePlayer: ExoPlayer? = null
    private var fadeJob: Job? = null
    private var fadeFromIndex = -1
    private var suppressFadeListener = false

    // Gapless-off state.
    private var gapJob: Job? = null
    private var gapArmedFromIndex = -1
    private var gapInProgress = false
    private var gapPhasePostTransition = false
    private var suppressGapListener = false

    /**
     * Audio chain: the custom soft bass boost (low-shelf DSP, see
     * SoftBassBoost.kt) runs first, then — on the main player only —
     * a TeeAudioProcessor copies every buffer to VisualizerTap for
     * the Now Playing visualizer, so the visualizer and vinyl glow
     * reflect the boosted bass (no RECORD_AUDIO needed). The
     * crossfade voice skips the tee so the visualizer is never fed
     * two songs at once.
     */
    @OptIn(UnstableApi::class)
    private fun createRenderersFactory(withVisualizer: Boolean) =
        object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                val processors: Array<AudioProcessor> = if (withVisualizer) {
                    arrayOf(
                        SoftBassBoostProcessor(),
                        TeeAudioProcessor(VisualizerTap.sink)
                    )
                } else {
                    arrayOf(SoftBassBoostProcessor())
                }
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(
                        enableAudioTrackPlaybackParams
                    )
                    .setAudioProcessors(processors)
                    .build()
            }
        }

    override fun onCreate() {
        super.onCreate()

        audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this, createRenderersFactory(true))
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        mainPlayer = player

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
                when {
                    // Gapless-off was armed but the song ended before
                    // the pre-pause landed: insert the silence now,
                    // at the start of the next song.
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                        gapArmedFromIndex != -1 && !gapInProgress &&
                        !crossfadeEnabled && !gaplessEnabled &&
                        !suppressGapListener ->
                        startPostTransitionGap(player)
                    reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO -> {
                        // User skip / new queue / repeat: any fade or
                        // armed gap belongs to the old song.
                        if (!suppressFadeListener) cancelCrossfade()
                        if (!suppressGapListener && !gapInProgress) cancelGap()
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                NadaWidgetProvider.updateFromPlayer(this@PlaybackService, player)
                if (!isPlaying) {
                    // Pause (user, sleep timer, audio focus, noisy):
                    // a fade must not keep the next song playing.
                    if (!suppressFadeListener) cancelCrossfade()
                    if (!suppressGapListener && !gapInProgress) cancelGap()
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                    if (!suppressFadeListener) cancelCrossfade()
                    if (!suppressGapListener && !gapInProgress) cancelGap()
                }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                if (!suppressFadeListener) cancelCrossfade()
                if (!suppressGapListener && !gapInProgress) cancelGap()
            }

            override fun onShuffleModeEnabledChanged(
                shuffleModeEnabled: Boolean
            ) {
                if (!suppressFadeListener) cancelCrossfade()
                if (!suppressGapListener && !gapInProgress) cancelGap()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                NadaWidgetProvider.updateFromPlayer(this@PlaybackService, player)
            }
        })
        _audioSessionId.value = player.audioSessionId
        AudioEffectsManager.attach(player.audioSessionId)

        // Audio settings: apply immediately, no restart needed.
        serviceScope.launch {
            SettingsRepository(this@PlaybackService).settings.collect { settings ->
                crossfadeEnabled = settings.crossfadeEnabled
                gaplessEnabled = settings.gaplessEnabled
                if (!crossfadeEnabled) cancelCrossfade()
                if (crossfadeEnabled || gaplessEnabled) {
                    if (gapInProgress) finishGapNow() else cancelGap()
                }
            }
        }

        // Transition watcher: checks a few times per second whether
        // the current song is about to end.
        serviceScope.launch {
            while (isActive) {
                delay(100L)
                tickTransitions()
            }
        }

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

    // -------------------------------------------------------------------
    // Crossfade / gapless-off transitions
    // -------------------------------------------------------------------

    private fun tickTransitions() {
        val player = mainPlayer ?: return
        if (fadePlayer != null || gapJob != null) return
        if (!player.isPlaying) return
        if (player.repeatMode == Player.REPEAT_MODE_ONE) return
        val duration = player.duration
        if (duration <= 0L) return
        val remaining = duration - player.currentPosition
        if (remaining <= 0L) return
        val nextIndex = player.nextMediaItemIndex
        if (nextIndex == C.INDEX_UNSET) return
        val speed = player.playbackParameters.speed.coerceAtLeast(0.1f)

        when {
            crossfadeEnabled -> {
                // ~4 s overlap, shorter for short songs.
                val fadeMs = minOf(4_000L, maxOf(1_000L, duration / 3))
                if (remaining <= fadeMs && player.currentPosition > 1_000L) {
                    startCrossfade(player, nextIndex, remaining, speed)
                }
            }
            !gaplessEnabled -> {
                if (remaining <= 800L) {
                    armGap(player, remaining, speed)
                }
            }
        }
    }

    private fun startCrossfade(
        player: ExoPlayer,
        nextIndex: Int,
        remainingMs: Long,
        speed: Float
    ) {
        fadeFromIndex = player.currentMediaItemIndex
        val secondary = ExoPlayer.Builder(this, createRenderersFactory(false))
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ false)
            .setHandleAudioBecomingNoisy(false)
            .build()
        secondary.volume = 0f
        secondary.setPlaybackSpeed(speed)
        secondary.setMediaItem(player.getMediaItemAt(nextIndex))
        secondary.prepare()
        secondary.play()
        fadePlayer = secondary

        // Swap slightly before the outgoing song truly ends, while
        // its volume is already at (near) zero.
        val fadeWallMs = ((remainingMs - 150L) / speed).toLong()
            .coerceAtLeast(300L)
        fadeJob = serviceScope.launch {
            var elapsed = 0L
            val stepMs = 50L
            while (elapsed < fadeWallMs) {
                delay(stepMs)
                elapsed += stepMs
                if (fadePlayer !== secondary) return@launch
                if (player.currentMediaItemIndex == nextIndex &&
                    fadeFromIndex != nextIndex
                ) {
                    // The main player auto-advanced first (duration
                    // estimate was off): just catch it up.
                    finishCrossfade(player, secondary, nextIndex)
                    return@launch
                }
                val t = (elapsed.toFloat() / fadeWallMs).coerceIn(0f, 1f)
                // Equal-power crossfade curve.
                player.volume = cos(t * PI / 2).toFloat()
                secondary.volume = sin(t * PI / 2).toFloat()
            }
            finishCrossfade(player, secondary, nextIndex)
        }
    }

    /**
     * Hand playback back to the main player: seek it into the next
     * song where the fade voice has reached, restore its volume, and
     * release the fade voice after a short overlap so the seek never
     * leaves an audible hole.
     */
    private suspend fun finishCrossfade(
        player: ExoPlayer,
        secondary: ExoPlayer,
        nextIndex: Int
    ) {
        val position = secondary.currentPosition.coerceAtLeast(0L)
        suppressFadeListener = true
        player.volume = 1f
        if (player.currentMediaItemIndex != nextIndex ||
            position > player.currentPosition + 400L
        ) {
            player.seekTo(nextIndex, position)
        }
        player.play()
        delay(300L)
        secondary.release()
        if (fadePlayer === secondary) {
            fadePlayer = null
            fadeJob = null
            fadeFromIndex = -1
        }
        suppressFadeListener = false
    }

    private fun cancelCrossfade() {
        if (fadePlayer == null && fadeJob == null) return
        fadeJob?.cancel()
        fadeJob = null
        fadePlayer?.release()
        fadePlayer = null
        fadeFromIndex = -1
        suppressFadeListener = false
        mainPlayer?.volume = 1f
    }

    /** Gapless off: pause just before the end, silence, next song. */
    private fun armGap(player: ExoPlayer, remainingMs: Long, speed: Float) {
        val fromIndex = player.currentMediaItemIndex
        gapArmedFromIndex = fromIndex
        gapJob = serviceScope.launch {
            delay(((remainingMs - 80L) / speed).toLong().coerceAtLeast(0L))
            if (crossfadeEnabled || gaplessEnabled || !player.isPlaying ||
                player.currentMediaItemIndex != fromIndex
            ) {
                clearGapState()
                return@launch
            }
            suppressGapListener = true
            gapInProgress = true
            gapPhasePostTransition = false
            player.pause()
            delay(GAP_MS)
            // The user may have skipped, resumed, or seeked during
            // the silence; only advance if nothing changed.
            val stillWaiting = !player.isPlaying &&
                player.currentMediaItemIndex == fromIndex
            if (stillWaiting) {
                val target = player.nextMediaItemIndex
                if (target != C.INDEX_UNSET) {
                    player.seekTo(target, 0L)
                    player.play()
                }
            }
            clearGapState()
        }
    }

    /** Fallback when the song ended before the pre-pause landed. */
    private fun startPostTransitionGap(player: ExoPlayer) {
        val index = player.currentMediaItemIndex
        gapArmedFromIndex = -1
        suppressGapListener = true
        gapInProgress = true
        gapPhasePostTransition = true
        player.pause()
        gapJob = serviceScope.launch {
            delay(GAP_MS)
            if (!player.isPlaying && player.currentMediaItemIndex == index) {
                player.seekTo(index, 0L)
                player.play()
            }
            clearGapState()
        }
    }

    /** Settings changed mid-silence: start the next song right away. */
    private fun finishGapNow() {
        val player = mainPlayer
        val postTransition = gapPhasePostTransition
        cancelGap()
        if (player == null || player.isPlaying) return
        if (postTransition) {
            player.seekTo(player.currentMediaItemIndex, 0L)
            player.play()
        } else {
            val target = player.nextMediaItemIndex
            if (target != C.INDEX_UNSET) {
                player.seekTo(target, 0L)
                player.play()
            }
        }
    }

    private fun clearGapState() {
        gapJob = null
        gapArmedFromIndex = -1
        gapInProgress = false
        gapPhasePostTransition = false
        suppressGapListener = false
    }

    private fun cancelGap() {
        gapJob?.cancel()
        clearGapState()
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
        cancelCrossfade()
        cancelGap()
        serviceScope.cancel()
        // Widget keeps showing the last song, marked paused.
        NadaWidgetProvider.markStopped(this)
        // The one and only place audio effects are released.
        AudioEffectsManager.release()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        mainPlayer = null
        _audioSessionId.value = 0
        super.onDestroy()
    }

    companion object {
        private const val SESSION_ID = "NadaPlayerSession"

        /** Silence inserted between songs when gapless is off. */
        private const val GAP_MS = 1_000L

        private val _audioSessionId = MutableStateFlow(0)

        /** Audio session id of the ExoPlayer. 0 = not ready. */
        val audioSessionId: StateFlow<Int> = _audioSessionId.asStateFlow()
    }
}
