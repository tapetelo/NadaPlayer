package com.tapetelo.nada.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.tapetelo.nada.MainActivity
import com.tapetelo.nada.PlaybackService
import com.tapetelo.nada.R
import com.tapetelo.nada.data.MusicRepository
import com.tapetelo.nada.data.SettingsRepository
import com.tapetelo.nada.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/**
 * Home-screen widget: album art (default ♪ when there is none),
 * title + artist, and previous / play-pause / next controls.
 *
 * State is mirrored into SharedPreferences by [updateFromPlayer]
 * (called from PlaybackService on every track / play-state change,
 * including changes from the notification or a headset), so the
 * widget can redraw instantly even when the service is not running.
 * The buttons talk to the MediaSession through a short-lived
 * MediaController; when nothing is loaded yet, play restores the
 * last saved queue and starts it.
 */
class NadaWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { id ->
            updateWidget(context, appWidgetManager, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action !in ACTIONS) return

        val pending = goAsync()
        val appContext = context.applicationContext
        val token = SessionToken(
            appContext,
            ComponentName(appContext, PlaybackService::class.java)
        )
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener(
            {
                val controller = try {
                    future.get()
                } catch (_: Exception) {
                    null
                }
                if (controller == null) {
                    pending.finish()
                    return@addListener
                }
                if (controller.mediaItemCount > 0) {
                    when (action) {
                        ACTION_PLAY_PAUSE ->
                            if (controller.isPlaying) controller.pause()
                            else controller.play()
                        ACTION_NEXT -> controller.seekToNextMediaItem()
                        ACTION_PREVIOUS -> controller.seekToPreviousMediaItem()
                    }
                    updateFromPlayer(appContext, controller)
                    controller.release()
                    pending.finish()
                } else {
                    // Nothing loaded (service was stopped): restore
                    // the last queue, then apply the action.
                    restoreAndAct(appContext, controller, action) {
                        pending.finish()
                    }
                }
            },
            ContextCompat.getMainExecutor(appContext)
        )
    }

    private fun restoreAndAct(
        context: Context,
        controller: MediaController,
        action: String,
        done: () -> Unit
    ) {
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val saved = SettingsRepository(context)
                    .playbackRestoreState.first()
                if (saved.queueSongIds.isNotEmpty()) {
                    val songsById = MusicRepository(context).loadSongs()
                        .associateBy { it.id }
                    val restored = mutableListOf<Song>()
                    var restoredIndex = -1
                    saved.queueSongIds.forEachIndexed { index, id ->
                        val song = songsById[id] ?: return@forEachIndexed
                        if (index == saved.currentIndex) {
                            restoredIndex = restored.size
                        }
                        restored.add(song)
                    }
                    if (restored.isNotEmpty()) {
                        val safeIndex = if (restoredIndex >= 0) restoredIndex
                        else saved.currentIndex.coerceIn(0, restored.lastIndex)
                        val startIndex = when (action) {
                            ACTION_NEXT ->
                                (safeIndex + 1).coerceAtMost(restored.lastIndex)
                            ACTION_PREVIOUS ->
                                (safeIndex - 1).coerceAtLeast(0)
                            else -> safeIndex
                        }
                        controller.shuffleModeEnabled = saved.shuffleEnabled
                        controller.repeatMode = saved.repeatMode
                        controller.setMediaItems(
                            restored.map { songToMediaItem(it) },
                            startIndex,
                            if (startIndex == safeIndex) saved.positionMs else 0L
                        )
                        controller.prepare()
                        if (action == ACTION_PLAY_PAUSE) controller.play()
                        updateFromPlayer(context, controller)
                    }
                }
            } catch (_: Exception) {
                // Never crash from the widget; opening the app still works.
            } finally {
                controller.release()
                done()
            }
        }
    }

    private fun songToMediaItem(song: Song): MediaItem =
        MediaItem.Builder()
            .setUri(song.mediaUri)
            .setMediaId(song.id.toString())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(song.title)
                    .setArtist(song.artist)
                    .setAlbumTitle(song.album)
                    .setArtworkUri(song.coverUri)
                    .build()
            )
            .build()

    companion object {
        const val ACTION_PLAY_PAUSE = "com.tapetelo.nada.widget.PLAY_PAUSE"
        const val ACTION_NEXT = "com.tapetelo.nada.widget.NEXT"
        const val ACTION_PREVIOUS = "com.tapetelo.nada.widget.PREVIOUS"
        private val ACTIONS = setOf(ACTION_PLAY_PAUSE, ACTION_NEXT, ACTION_PREVIOUS)

        private const val PREFS = "nada_widget"
        private const val KEY_TITLE = "title"
        private const val KEY_ARTIST = "artist"
        private const val KEY_PLAYING = "playing"
        private const val KEY_ARTWORK = "artwork_uri"
        private const val KEY_HAS_SONG = "has_song"

        private val ioExecutor = Executors.newSingleThreadExecutor()

        /**
         * Mirror the player's current song / play state into the
         * widget. Called by PlaybackService whenever the track or
         * play state changes.
         */
        fun updateFromPlayer(context: Context, player: Player) {
            val item = player.currentMediaItem
            val metadata = item?.mediaMetadata
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs.edit()
                .putString(KEY_TITLE, metadata?.title?.toString())
                .putString(KEY_ARTIST, metadata?.artist?.toString())
                .putBoolean(KEY_PLAYING, player.isPlaying)
                .putString(KEY_ARTWORK, metadata?.artworkUri?.toString())
                .putBoolean(KEY_HAS_SONG, item != null)
                .apply()
            refreshAll(context)
        }

        /** Mark playback stopped but keep the last song on the widget. */
        fun markStopped(context: Context) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_PLAYING, false).apply()
            refreshAll(context)
        }

        private fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, NadaWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return
            // Artwork decoding happens off the main thread.
            ioExecutor.execute {
                ids.forEach { id -> updateWidget(context, manager, id) }
            }
        }

        private fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int
        ) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val hasSong = prefs.getBoolean(KEY_HAS_SONG, false)
            val title = prefs.getString(KEY_TITLE, null)
            val artist = prefs.getString(KEY_ARTIST, null)
            val playing = prefs.getBoolean(KEY_PLAYING, false)
            val artworkUri = prefs.getString(KEY_ARTWORK, null)

            val views = RemoteViews(context.packageName, R.layout.widget_nada)
            views.setTextViewText(
                R.id.widget_title,
                if (hasSong && !title.isNullOrBlank()) title else "Nada Player"
            )
            views.setTextViewText(
                R.id.widget_artist,
                when {
                    hasSong && !artist.isNullOrBlank() -> artist
                    hasSong -> "Unknown artist"
                    else -> "Tap to open"
                }
            )
            views.setImageViewResource(
                R.id.widget_play_pause,
                if (playing) R.drawable.ic_widget_pause
                else R.drawable.ic_widget_play
            )

            val bitmap = artworkUri?.let { loadArtwork(context, Uri.parse(it)) }
            if (bitmap != null) {
                views.setImageViewBitmap(R.id.widget_art, bitmap)
            } else {
                // Default album art: warm amber with a cream ♪.
                views.setImageViewResource(
                    R.id.widget_art,
                    R.drawable.ic_widget_default_art
                )
            }

            // Tapping the widget body opens the app (Now Playing).
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, true)
            }
            val openPending = PendingIntent.getActivity(
                context, 10, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPending)
            views.setOnClickPendingIntent(R.id.widget_art, openPending)
            views.setOnClickPendingIntent(R.id.widget_title, openPending)
            views.setOnClickPendingIntent(R.id.widget_artist, openPending)

            views.setOnClickPendingIntent(
                R.id.widget_previous,
                actionPendingIntent(context, ACTION_PREVIOUS, 11)
            )
            views.setOnClickPendingIntent(
                R.id.widget_play_pause,
                actionPendingIntent(context, ACTION_PLAY_PAUSE, 12)
            )
            views.setOnClickPendingIntent(
                R.id.widget_next,
                actionPendingIntent(context, ACTION_NEXT, 13)
            )

            manager.updateAppWidget(widgetId, views)
        }

        private fun actionPendingIntent(
            context: Context,
            action: String,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, NadaWidgetProvider::class.java)
                .setAction(action)
            return PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun loadArtwork(context: Context, uri: Uri): Bitmap? {
            return try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val original = BitmapFactory.decodeStream(stream)
                        ?: return null
                    val size = 256
                    if (original.width <= size && original.height <= size) {
                        original
                    } else {
                        Bitmap.createScaledBitmap(original, size, size, true)
                    }
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}
