package com.tapetelo.nada

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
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
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.tapetelo.nada.audio.SoftBassBoostProcessor
import com.tapetelo.nada.audio.VisualizerTap
import com.tapetelo.nada.data.MusicRepository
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
 *
 * The media notification carries two extra buttons — Shuffle on the
 * left, Favorite on the right of Previous / Play-Pause / Next — via
 * media button preferences + custom session commands, so they work
 * from the shade and lock screen on every API level. Their icons
 * mirror the live shuffle / favorite state. The notification is
 * only shown while music is actually playing (or about to: buffering
 * with playWhenReady, or the brief gapless-off silence); pausing
 * removes it and drops the service out of the foreground, while the
 * queue, mini player, and widget keep working and resuming brings
 * the notification back.
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var mainPlayer: ExoPlayer? = null

    // Favorite state for the notification heart button.
    private var favoriteIds: Set<Long> = emptySet()
    private val musicRepository by lazy { MusicRepository(this) }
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
                // Favorite heart follows the current song.
                refreshMediaButtons()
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
                // Notification shuffle icon mirrors the state.
                refreshMediaButtons()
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

        // Notification heart state, live from Room (covers toggles
        // from the app UI as well as from the notification itself).
        serviceScope.launch {
            musicRepository.observeFavorites().collect { favorites ->
                favoriteIds = favorites.map { it.songId }.toSet()
                refreshMediaButtons()
            }
        }

        setMediaNotificationProvider(NadaNotificationProvider(this))

        mediaSession = MediaSession.Builder(this, player)
            .setId(SESSION_ID)
            .setSessionActivity(sessionActivity)
            .setCallback(NotificationCallback())
            .setMediaButtonPreferences(mediaButtonPreferences(player))
            .build()
    }

    // -------------------------------------------------------------------
    // Notification buttons: Shuffle (left) + Favorite (right)
    // -------------------------------------------------------------------

    /**
     * The two custom notification buttons. Shuffle sits in the
     * back-secondary slot (left of Previous), Favorite in the
     * forward-secondary slot (right of Next); the notification
     * provider below also orders them explicitly for API < 33.
     */
    @OptIn(UnstableApi::class)
    private fun mediaButtonPreferences(
        player: Player
    ): ImmutableList<CommandButton> {
        val shuffleOn = player.shuffleModeEnabled
        val currentId = player.currentMediaItem?.mediaId?.toLongOrNull()
        val isFavorite = currentId != null && currentId in favoriteIds
        val shuffleButton = CommandButton.Builder()
            .setDisplayName(if (shuffleOn) "Shuffle on" else "Shuffle off")
            .setIconResId(
                if (shuffleOn) R.drawable.ic_notification_shuffle_on
                else R.drawable.ic_notification_shuffle_off
            )
            .setSessionCommand(
                SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY)
            )
            .setSlots(CommandButton.SLOT_BACK_SECONDARY)
            .build()
        val favoriteButton = CommandButton.Builder()
            .setDisplayName(
                if (isFavorite) "Remove from favorites"
                else "Add to favorites"
            )
            .setIconResId(
                if (isFavorite) R.drawable.ic_notification_favorite
                else R.drawable.ic_notification_favorite_border
            )
            .setSessionCommand(
                SessionCommand(ACTION_TOGGLE_FAVORITE, Bundle.EMPTY)
            )
            .setSlots(CommandButton.SLOT_FORWARD_SECONDARY)
            .build()
        return ImmutableList.of(shuffleButton, favoriteButton)
    }

    /** Push fresh shuffle/favorite icons to the notification. */
    private fun refreshMediaButtons() {
        val session = mediaSession ?: return
        val player = mainPlayer ?: return
        session.setMediaButtonPreferences(mediaButtonPreferences(player))
    }

    private inner class NotificationCallback : MediaSession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            // Authorize the two custom commands for every controller
            // (app UI, media notification, System UI / lock screen).
            val sessionCommands =
                MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    .buildUpon()
                    .add(SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_TOGGLE_FAVORITE, Bundle.EMPTY))
                    .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            val player = mainPlayer
            when (customCommand.customAction) {
                ACTION_TOGGLE_SHUFFLE -> {
                    if (player != null) {
                        player.shuffleModeEnabled = !player.shuffleModeEnabled
                        refreshMediaButtons()
                    }
                    return Futures.immediateFuture(
                        SessionResult(SessionResult.RESULT_SUCCESS)
                    )
                }
                ACTION_TOGGLE_FAVORITE -> {
                    val songId =
                        player?.currentMediaItem?.mediaId?.toLongOrNull()
                    if (songId != null) {
                        val nowFavorite = songId !in favoriteIds
                        // Optimistic icon update; the Room flow
                        // confirms the same state right after.
                        favoriteIds = if (nowFavorite) {
                            favoriteIds + songId
                        } else {
                            favoriteIds - songId
                        }
                        refreshMediaButtons()
                        serviceScope.launch {
                            if (nowFavorite) {
                                musicRepository.addFavorite(songId)
                            } else {
                                musicRepository.removeFavorite(songId)
                            }
                        }
                    }
                    return Futures.immediateFuture(
                        SessionResult(SessionResult.RESULT_SUCCESS)
                    )
                }
            }
            return super.onCustomCommand(
                session, controller, customCommand, args
            )
        }
    }

    /**
     * Notification provider that orders the actions exactly as
     * Shuffle, Previous, Play/Pause, Next, Favorite (the default
     * provider appends custom buttons after the transport buttons).
     * Compact view keeps Previous / Play-Pause / Next. Uses a fixed
     * notification id so the service can cancel the notification
     * when playback pauses.
     */
    @OptIn(UnstableApi::class)
    private class NadaNotificationProvider(context: Context) :
        DefaultMediaNotificationProvider(
            context,
            { NOTIFICATION_ID },
            DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID,
            DefaultMediaNotificationProvider.DEFAULT_CHANNEL_NAME_RESOURCE_ID
        ) {

        override fun getMediaButtons(
            session: MediaSession,
            playerCommands: Player.Commands,
            mediaButtonPreferences: ImmutableList<CommandButton>,
            showPauseButton: Boolean
        ): ImmutableList<CommandButton> {
            val standard = super.getMediaButtons(
                session, playerCommands, mediaButtonPreferences,
                showPauseButton
            )
            val shuffle = mediaButtonPreferences.firstOrNull {
                it.sessionCommand?.customAction == ACTION_TOGGLE_SHUFFLE
            }
            val favorite = mediaButtonPreferences.firstOrNull {
                it.sessionCommand?.customAction == ACTION_TOGGLE_FAVORITE
            }
            val previous = standard.firstOrNull {
                it.playerCommand == Player.COMMAND_SEEK_TO_PREVIOUS ||
                    it.playerCommand ==
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
            }
            val playPause = standard.firstOrNull {
                it.playerCommand == Player.COMMAND_PLAY_PAUSE
            }
            val next = standard.firstOrNull {
                it.playerCommand == Player.COMMAND_SEEK_TO_NEXT ||
                    it.playerCommand == Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM
            }
            val ordered = listOfNotNull(
                shuffle, previous, playPause, next, favorite
            )
            if (ordered.isEmpty()) return standard
            // Compact view: Previous / Play-Pause / Next, in order.
            var compactIndex = 0
            for (button in ordered) {
                if (button === previous || button === playPause ||
                    button === next
                ) {
                    button.extras.putInt(
                        DefaultMediaNotificationProvider.COMMAND_KEY_COMPACT_VIEW_INDEX,
                        compactIndex++
                    )
                }
            }
            return ImmutableList.copyOf(ordered)
        }
    }

    /**
     * Show the media notification only while music is playing (or
     * about to: buffering with playWhenReady, audio-focus ducking, or
     * the ~1 s gapless-off silence). When paused / stopped / ended,
     * remove the notification and leave the foreground; the bound
     * service, queue, mini player, and widget stay alive, and the
     * next play brings the notification (and foreground state) back
     * through the default implementation.
     */
    override fun onUpdateNotification(
        session: MediaSession,
        startInForegroundRequired: Boolean
    ) {
        val player = session.player
        val shouldShow = gapInProgress ||
            (player.playWhenReady &&
                player.playbackState != Player.STATE_IDLE &&
                player.playbackState != Player.STATE_ENDED &&
                player.mediaItemCount > 0)
        if (shouldShow) {
            super.onUpdateNotification(session, startInForegroundRequired)
        } else {
            stopForeground(STOP_FOREGROUND_REMOVE)
            getSystemService(NotificationManager::class.java)
                ?.cancel(NOTIFICATION_ID)
        }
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

        /** Fixed media-notification id (see NadaNotificationProvider). */
        private const val NOTIFICATION_ID = 4711

        private const val ACTION_TOGGLE_SHUFFLE =
            "com.tapetelo.nada.action.TOGGLE_SHUFFLE"
        private const val ACTION_TOGGLE_FAVORITE =
            "com.tapetelo.nada.action.TOGGLE_FAVORITE"

        private val _audioSessionId = MutableStateFlow(0)

        /** Audio session id of the ExoPlayer. 0 = not ready. */
        val audioSessionId: StateFlow<Int> = _audioSessionId.asStateFlow()
    }
}
