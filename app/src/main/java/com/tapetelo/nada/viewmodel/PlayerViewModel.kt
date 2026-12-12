package com.tapetelo.nada.viewmodel

import android.app.Application
import android.content.ComponentName
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.tapetelo.nada.PlaybackService
import com.tapetelo.nada.data.AlbumGroup
import com.tapetelo.nada.data.AppSettings
import com.tapetelo.nada.data.ArtistGroup
import com.tapetelo.nada.data.NowPlayingStyle
import com.tapetelo.nada.data.PlaybackRestoreState
import com.tapetelo.nada.data.SettingsRepository
import com.tapetelo.nada.data.ThemeMode
import com.tapetelo.nada.data.FolderGroup
import com.tapetelo.nada.data.GenreGroup
import com.tapetelo.nada.data.MusicRepository
import com.tapetelo.nada.data.PlayHistory
import com.tapetelo.nada.data.Playlist
import com.tapetelo.nada.data.PlaylistSong
import com.tapetelo.nada.data.Song
import com.tapetelo.nada.data.SortMode
import com.tapetelo.nada.data.filteredBy
import com.tapetelo.nada.data.groupAlbums
import com.tapetelo.nada.data.groupArtists
import com.tapetelo.nada.data.groupFolders
import com.tapetelo.nada.data.groupGenres
import com.tapetelo.nada.data.sortedByMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.random.Random

/** Snapshot of playback state mirrored from the MediaController. */
data class PlaybackState(
    val isPlaying: Boolean = false,
    val currentIndex: Int = -1,
    val currentSongId: Long? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val playbackSpeed: Float = 1.0f,
    val isBuffering: Boolean = false
)

/**
 * Central state holder for NadaPlayer.
 *
 * - Library: songs / albums / artists from [MusicRepository], with search
 *   and sort state.
 * - Playback: a MediaController connected to [PlaybackService]; position is
 *   polled every 500 ms while the controller is ready.
 * - Favorites, playlists, and play history come from Room as Flows.
 * - Sleep timer pauses playback when it reaches zero.
 */
class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = MusicRepository(application)
    private val settingsRepository = SettingsRepository(application)

    // -----------------------------------------------------------------------
    // App settings (theme, bottom bar, Now Playing style)
    // -----------------------------------------------------------------------

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setShowBottomBar(show: Boolean) {
        viewModelScope.launch { settingsRepository.setShowBottomBar(show) }
    }

    fun setNowPlayingStyle(style: NowPlayingStyle) {
        viewModelScope.launch { settingsRepository.setNowPlayingStyle(style) }
    }

    /** Save the customized bottom-bar tabs (Tab bar settings screen). */
    fun setBottomBarTabs(tabKeys: List<String>) {
        viewModelScope.launch { settingsRepository.setBottomBarTabs(tabKeys) }
    }

    /** Audio settings: crossfade between songs (applies immediately). */
    fun setCrossfadeEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setCrossfadeEnabled(enabled) }
    }

    /** Audio settings: gapless track changes (applies immediately). */
    fun setGaplessEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setGaplessEnabled(enabled) }
    }

    // -----------------------------------------------------------------------
    // Library state
    // -----------------------------------------------------------------------

    private val _allSongs = MutableStateFlow<List<Song>>(emptyList())
    val allSongs: StateFlow<List<Song>> = _allSongs.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortMode = MutableStateFlow(SortMode.JUDUL)
    val sortMode: StateFlow<SortMode> = _sortMode.asStateFlow()

    /** Songs after search + sort, as shown in the Songs tab. */
    val visibleSongs: StateFlow<List<Song>> =
        combine(_allSongs, _searchQuery, _sortMode) { songs, query, mode ->
            songs.filteredBy(query).sortedByMode(mode)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val albums: StateFlow<List<AlbumGroup>> = _allSongs
        .map { it.groupAlbums() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val artists: StateFlow<List<ArtistGroup>> = _allSongs
        .map { it.groupArtists() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val folders: StateFlow<List<FolderGroup>> = _allSongs
        .map { it.groupFolders() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val genres: StateFlow<List<GenreGroup>> = _allSongs
        .map { it.groupGenres() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Newest songs on the device first (MediaStore DATE_ADDED). */
    val recentlyAdded: StateFlow<List<Song>> = _allSongs
        .map { songs -> songs.sortedByDescending { it.dateAdded } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun songById(id: Long): Song? = _allSongs.value.firstOrNull { it.id == id }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSortMode(mode: SortMode) {
        _sortMode.value = mode
    }

    /** (Re)load the library from MediaStore. */
    fun loadLibrary() {
        viewModelScope.launch {
            _isLoading.value = true
            val songs = repository.loadSongs()
            _allSongs.value = songs
            _isLoading.value = false
            // If playback is already running in the service (e.g. the
            // app was reopened from the media notification), rebuild
            // the queue from the player's media items now that the
            // library is available to resolve them.
            rebuildQueueFromController()
            // Drop leftovers of the removed built-in tracks
            // (negative ids) from favorites/playlists/history and
            // from the play queue, so an update leaves no dangling
            // references behind.
            repository.cleanupLegacyReferences()
            purgeStaleQueueItems(songs.map { it.id }.toSet())
            // Bring back the last queue (paused) so the mini player
            // is there right away when the app is reopened.
            maybeRestorePlayback()
        }
    }

    /**
     * Remove queue entries whose songs are no longer in the library
     * (e.g. built-in tracks from an older version). Removing the current
     * item advances playback; an emptied queue stops cleanly.
     */
    private fun purgeStaleQueueItems(validIds: Set<Long>) {
        val player = controller ?: return
        if (_queue.value.none { it.id !in validIds }) return
        val wasPlaying = player.isPlaying
        val indices = _queue.value.indices
            .filter { _queue.value[it].id !in validIds }
            .sortedDescending()
        val newQueue = _queue.value.filter { it.id in validIds }
        indices.forEach { player.removeMediaItem(it) }
        _queue.value = newQueue
        if (newQueue.isEmpty()) {
            player.stop()
            player.clearMediaItems()
            _playbackState.value = _playbackState.value.copy(
                isPlaying = false,
                currentIndex = -1,
                currentSongId = null,
                positionMs = 0L,
                durationMs = 0L
            )
        } else if (wasPlaying && !player.isPlaying) {
            player.play()
        }
        persistPlaybackState()
    }

    /** Reload the library without flashing the loading state. */
    private fun refreshLibrarySilently() {
        viewModelScope.launch {
            _allSongs.value = repository.loadSongs()
        }
    }

    /**
     * A song file was permanently deleted from the device (the MediaStore
     * delete already succeeded in the UI layer). Remove it from the
     * library, favorites, playlists, history, and the play queue. If it
     * was playing, playback advances to the next valid song, or stops
     * cleanly when the queue becomes empty.
     */
    fun onSongDeleted(song: Song) {
        _allSongs.value = _allSongs.value.filter { it.id != song.id }
        viewModelScope.launch { repository.removeSongReferences(song.id) }

        val player = controller
        if (player != null && _queue.value.any { it.id == song.id }) {
            val wasPlaying = player.isPlaying
            // Remove every occurrence, highest index first so the
            // remaining indices stay valid. Removing the current item
            // makes ExoPlayer advance to the next one automatically.
            val indices = _queue.value.indices
                .filter { _queue.value[it].id == song.id }
                .sortedDescending()
            val newQueue = _queue.value.filter { it.id != song.id }
            indices.forEach { player.removeMediaItem(it) }
            _queue.value = newQueue
            if (newQueue.isEmpty()) {
                player.stop()
                player.clearMediaItems()
                _playbackState.value = _playbackState.value.copy(
                    isPlaying = false,
                    currentIndex = -1,
                    currentSongId = null,
                    positionMs = 0L,
                    durationMs = 0L
                )
            } else {
                if (wasPlaying && !player.isPlaying) player.play()
                _playbackState.value = _playbackState.value.copy(
                    currentIndex = player.currentMediaItemIndex,
                    currentSongId = player.currentMediaItem?.mediaId?.toLongOrNull()
                )
            }
        }
        persistPlaybackState()
        refreshLibrarySilently()
    }

    // -----------------------------------------------------------------------
    // Favorites / playlists / history (Room)
    // -----------------------------------------------------------------------

    val favoriteIds: StateFlow<Set<Long>> = repository.observeFavorites()
        .map { favorites -> favorites.map { it.songId }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val favoriteSongs: StateFlow<List<Song>> =
        combine(_allSongs, favoriteIds) { songs, ids ->
            songs.filter { it.id in ids }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun toggleFavorite(songId: Long) {
        viewModelScope.launch {
            if (songId in favoriteIds.value) {
                repository.removeFavorite(songId)
            } else {
                repository.addFavorite(songId)
            }
        }
    }

    val playlists: StateFlow<List<Playlist>> = repository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val playlistSongsFlow = repository.observePlaylistSongs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Songs of a playlist, in stored order. */
    fun playlistSongs(playlistId: Long): StateFlow<List<Song>> =
        combine(_allSongs, playlistSongsFlow) { songs, entries ->
            entries.filter { it.playlistId == playlistId }
                .sortedBy { it.position }
                .mapNotNull { entry -> songs.firstOrNull { it.id == entry.songId } }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Number of songs per playlist id. */
    val playlistCounts: StateFlow<Map<Long, Int>> = playlistSongsFlow
        .map { entries: List<PlaylistSong> ->
            entries.groupingBy { it.playlistId }.eachCount()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun createPlaylist(name: String, onCreated: (Long) -> Unit = {}) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = repository.createPlaylist(name)
            onCreated(id)
        }
    }

    fun renamePlaylist(playlist: Playlist, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch { repository.renamePlaylist(playlist, newName) }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch { repository.deletePlaylist(playlistId) }
    }

    fun addToPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch { repository.addToPlaylist(playlistId, songId) }
    }

    fun removeFromPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch { repository.removeFromPlaylist(playlistId, songId) }
    }

    val history: StateFlow<List<PlayHistory>> = repository.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Most recently played songs (newest first). */
    val recentlyPlayed: StateFlow<List<Song>> =
        combine(_allSongs, history) { songs, hist ->
            hist.sortedByDescending { it.lastPlayedAt }
                .mapNotNull { entry -> songs.firstOrNull { it.id == entry.songId } }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Most played songs (highest play count first). */
    val mostPlayed: StateFlow<List<Song>> =
        combine(_allSongs, history) { songs, hist ->
            hist.sortedByDescending { it.playCount }
                .mapNotNull { entry -> songs.firstOrNull { it.id == entry.songId } }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * "Smart mix" for Home: a fresh-feeling blend of favorites, most
     * played, recently played, and random library songs — no
     * duplicates, at most 30 songs. The shuffle uses a daily seed,
     * so the mix is stable within a day and changes tomorrow.
     * Favorites / most / recent are guaranteed a share of the slots
     * before random library songs fill the rest.
     */
    val smartMix: StateFlow<List<Song>> =
        combine(_allSongs, favoriteIds, history) { songs, favIds, hist ->
            if (songs.isEmpty()) {
                emptyList()
            } else {
                val rng = Random(LocalDate.now().toEpochDay())
                val byId = songs.associateBy { it.id }
                val picked = LinkedHashMap<Long, Song>()
                fun add(candidates: List<Song>, limit: Int) {
                    var added = 0
                    for (song in candidates) {
                        if (added >= limit || picked.size >= 30) break
                        if (picked.putIfAbsent(song.id, song) == null) added++
                    }
                }
                add(songs.filter { it.id in favIds }.shuffled(rng), 10)
                add(
                    hist.sortedByDescending { it.playCount }
                        .mapNotNull { byId[it.songId] },
                    10
                )
                add(
                    hist.sortedByDescending { it.lastPlayedAt }
                        .mapNotNull { byId[it.songId] },
                    10
                )
                add(songs.shuffled(rng), 30)
                picked.values.shuffled(rng)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun playCountOf(songId: Long): Int =
        history.value.firstOrNull { it.songId == songId }?.playCount ?: 0

    fun clearHistory() {
        viewModelScope.launch { repository.clearHistory() }
    }

    // -----------------------------------------------------------------------
    // Playback (MediaController)
    // -----------------------------------------------------------------------

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val _queue = MutableStateFlow<List<Song>>(emptyList())
    val queue: StateFlow<List<Song>> = _queue.asStateFlow()

    val currentSong: StateFlow<Song?> =
        combine(_queue, _playbackState) { queue, state ->
            queue.getOrNull(state.currentIndex)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // -----------------------------------------------------------------------
    // Playback restore (mini player survives closing the app)
    // -----------------------------------------------------------------------

    /** Saved state read once at startup; null until loaded. */
    private var savedRestoreState: PlaybackRestoreState? = null

    /** True once a restore was applied or ruled out for this session. */
    private var restoreAttempted = false

    /** True while applying a restore, to skip play-history recording. */
    private var restoring = false

    /**
     * Persist the current queue/index/position so reopening the app
     * brings the mini player back. An empty queue clears the saved
     * state — but only after the startup restore had its chance, so
     * a fresh ViewModel never wipes the saved state before reading it.
     */
    private fun persistPlaybackState() {
        val queue = _queue.value
        if (queue.isEmpty()) {
            if (restoreAttempted) {
                viewModelScope.launch {
                    settingsRepository.clearPlaybackRestoreState()
                }
            }
            return
        }
        val player = controller
        val index = (player?.currentMediaItemIndex
            ?: _playbackState.value.currentIndex)
            .coerceIn(0, queue.lastIndex)
        val state = PlaybackRestoreState(
            queueSongIds = queue.map { it.id },
            currentIndex = index,
            positionMs = (player?.currentPosition
                ?: _playbackState.value.positionMs).coerceAtLeast(0L),
            shuffleEnabled = player?.shuffleModeEnabled
                ?: _playbackState.value.shuffleEnabled,
            repeatMode = player?.repeatMode
                ?: _playbackState.value.repeatMode
        )
        viewModelScope.launch {
            settingsRepository.savePlaybackRestoreState(state)
        }
    }

    /**
     * Restore the last queue in a paused, ready-to-resume state so
     * the mini player shows immediately when the app is reopened
     * after being closed. Runs once, as soon as the library, the
     * controller, and the saved state are all available. Does
     * nothing when the service is already playing (that queue wins)
     * or when the user already started something. Songs that were
     * deleted from the library are skipped safely.
     */
    private fun maybeRestorePlayback() {
        if (restoreAttempted) return
        val saved = savedRestoreState ?: return
        val player = controller ?: return
        if (_allSongs.value.isEmpty() && _isLoading.value) return
        restoreAttempted = true
        if (saved.queueSongIds.isEmpty()) return
        if (player.mediaItemCount > 0 || _queue.value.isNotEmpty()) return

        val songsById = _allSongs.value.associateBy { it.id }
        val restored = mutableListOf<Song>()
        var restoredIndex = -1
        saved.queueSongIds.forEachIndexed { index, id ->
            val song = songsById[id] ?: return@forEachIndexed
            if (index == saved.currentIndex) restoredIndex = restored.size
            restored.add(song)
        }
        if (restored.isEmpty()) {
            // Nothing resolved (e.g. library permission not granted
            // yet): keep the saved state for a later launch instead
            // of wiping it.
            return
        }
        val safeIndex = if (restoredIndex >= 0) restoredIndex
        else saved.currentIndex.coerceIn(0, restored.lastIndex)
        val current = restored[safeIndex]
        val position = saved.positionMs
            .coerceIn(0L, current.durationMs.coerceAtLeast(0L))

        restoring = true
        _queue.value = restored
        player.shuffleModeEnabled = saved.shuffleEnabled
        player.repeatMode = saved.repeatMode
        player.setMediaItems(
            restored.map { songToMediaItem(it) }, safeIndex, position
        )
        player.prepare()
        player.pause()
        _playbackState.value = _playbackState.value.copy(
            isPlaying = false,
            currentIndex = safeIndex,
            currentSongId = current.id,
            positionMs = position,
            durationMs = current.durationMs,
            shuffleEnabled = saved.shuffleEnabled,
            repeatMode = saved.repeatMode
        )
        restoring = false
        persistPlaybackState()
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _playbackState.value = _playbackState.value.copy(isPlaying = isPlaying)
            // Save where we left off whenever playback pauses, so
            // closing the app afterwards loses nothing.
            if (!isPlaying) persistPlaybackState()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val player = controller ?: return
            val songId = mediaItem?.mediaId?.toLongOrNull()
            _playbackState.value = _playbackState.value.copy(
                currentIndex = player.currentMediaItemIndex,
                currentSongId = songId,
                positionMs = 0L,
                durationMs = player.duration.coerceAtLeast(0L)
            )
            if (songId != null && !restoring) {
                viewModelScope.launch { repository.recordPlay(songId) }
            }
            if (!restoring) persistPlaybackState()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _playbackState.value = _playbackState.value.copy(repeatMode = repeatMode)
            if (!restoring) persistPlaybackState()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _playbackState.value =
                _playbackState.value.copy(shuffleEnabled = shuffleModeEnabled)
            if (!restoring) persistPlaybackState()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _playbackState.value = _playbackState.value.copy(
                isBuffering = playbackState == Player.STATE_BUFFERING
            )
        }

        override fun onPlaybackParametersChanged(
            playbackParameters: androidx.media3.common.PlaybackParameters
        ) {
            _playbackState.value =
                _playbackState.value.copy(playbackSpeed = playbackParameters.speed)
        }
    }

    init {
        loadLibrary()
        connectController()
        startPositionPolling()
        viewModelScope.launch {
            savedRestoreState =
                settingsRepository.playbackRestoreState.first()
            maybeRestorePlayback()
        }
    }

    private fun connectController() {
        val app = getApplication<Application>()
        val sessionToken = SessionToken(
            app,
            ComponentName(app, PlaybackService::class.java)
        )
        val future = MediaController.Builder(app, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                try {
                    val mediaController = future.get()
                    controller = mediaController
                    mediaController.addListener(playerListener)
                    syncFromController()
                } catch (_: Exception) {
                    controller = null
                }
            },
            ContextCompat.getMainExecutor(app)
        )
    }

    private fun syncFromController() {
        val player = controller ?: return
        _playbackState.value = PlaybackState(
            isPlaying = player.isPlaying,
            currentIndex = player.currentMediaItemIndex,
            currentSongId = player.currentMediaItem?.mediaId?.toLongOrNull(),
            positionMs = player.currentPosition.coerceAtLeast(0L),
            durationMs = player.duration.coerceAtLeast(0L),
            shuffleEnabled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            playbackSpeed = player.playbackParameters.speed,
            isBuffering = player.playbackState == Player.STATE_BUFFERING
        )
        rebuildQueueFromController()
        maybeRestorePlayback()
    }

    /**
     * Rebuild the queue mirror from the player's media items when this
     * ViewModel starts empty but the service is already playing (the
     * app was reopened from the media notification or relaunched
     * while music kept playing). Without this, [currentSong] stays
     * null and Now Playing / the mini player cannot show the song
     * that is actually playing. A live queue is never clobbered, and
     * the rebuild only applies when every media item resolves to a
     * library song (retried after the library loads otherwise).
     */
    private fun rebuildQueueFromController() {
        val player = controller ?: return
        if (player.mediaItemCount == 0 || _queue.value.isNotEmpty()) return
        val songsById = _allSongs.value.associateBy { it.id }
        if (songsById.isEmpty()) return
        val rebuilt = (0 until player.mediaItemCount).mapNotNull { index ->
            player.getMediaItemAt(index).mediaId.toLongOrNull()
                ?.let { songsById[it] }
        }
        if (rebuilt.size != player.mediaItemCount) return
        _queue.value = rebuilt
        _playbackState.value = _playbackState.value.copy(
            currentIndex = player.currentMediaItemIndex,
            currentSongId = player.currentMediaItem?.mediaId?.toLongOrNull()
        )
    }

    /** Poll position/duration every 500 ms while the controller is ready. */
    private fun startPositionPolling() {
        viewModelScope.launch {
            var tick = 0
            while (true) {
                delay(500L)
                val player = controller ?: continue
                val duration = player.duration
                _playbackState.value = _playbackState.value.copy(
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    durationMs = if (duration > 0L) duration
                    else _playbackState.value.durationMs,
                    currentIndex = player.currentMediaItemIndex,
                    isPlaying = player.isPlaying
                )
                // Keep the saved restore position fresh while playing
                // (every ~5 s), so even a force-close loses little.
                tick++
                if (tick % 10 == 0 && player.isPlaying) {
                    persistPlaybackState()
                }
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

    /**
     * Play [songs] as the new queue, starting at [startIndex].
     * When [shuffle] is true, shuffle mode is enabled before playback.
     */
    fun playSongs(songs: List<Song>, startIndex: Int, shuffle: Boolean = false) {
        if (songs.isEmpty()) return
        val player = controller ?: return
        val safeIndex = startIndex.coerceIn(0, songs.lastIndex)
        _queue.value = songs
        val items = songs.map { songToMediaItem(it) }
        player.shuffleModeEnabled = shuffle
        player.setMediaItems(items, safeIndex, 0L)
        player.prepare()
        player.play()
        _playbackState.value = _playbackState.value.copy(
            currentIndex = safeIndex,
            currentSongId = songs[safeIndex].id,
            shuffleEnabled = shuffle,
            positionMs = 0L,
            durationMs = songs[safeIndex].durationMs
        )
        // A fresh queue supersedes any pending startup restore.
        restoreAttempted = true
        persistPlaybackState()
    }

    /** Shuffle-play the whole library, starting from a random song. */
    fun playAllShuffled() {
        val songs = _allSongs.value
        if (songs.isEmpty()) return
        playSongs(songs, songs.indices.random(), shuffle = true)
    }

    /** Play [song] within the context of [contextList] (defaults to visible list). */
    fun playSong(song: Song, contextList: List<Song> = visibleSongs.value) {
        val list = contextList.ifEmpty { listOf(song) }
        val index = list.indexOfFirst { it.id == song.id }
        playSongs(list, if (index >= 0) index else 0)
    }

    fun togglePlayPause() {
        val player = controller ?: return
        if (player.isPlaying) player.pause() else player.play()
    }

    fun pause() {
        controller?.pause()
    }

    fun next() {
        controller?.seekToNextMediaItem()
    }

    fun previous() {
        val player = controller ?: return
        // Restart the song if we are more than 3 seconds in, else go back.
        if (player.currentPosition > 3_000L) {
            player.seekTo(0L)
        } else {
            player.seekToPreviousMediaItem()
        }
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
        _playbackState.value = _playbackState.value.copy(positionMs = positionMs)
        persistPlaybackState()
    }

    fun jumpToQueueIndex(index: Int) {
        val player = controller ?: return
        if (index !in _queue.value.indices) return
        player.seekTo(index, 0L)
        player.play()
        persistPlaybackState()
    }

    /** Remove the queue item at [index]. Removing the playing song advances playback. */
    fun removeFromQueue(index: Int) {
        val player = controller ?: return
        if (index !in _queue.value.indices) return
        val newQueue = _queue.value.toMutableList().apply { removeAt(index) }
        _queue.value = newQueue
        player.removeMediaItem(index)
        _playbackState.value = _playbackState.value.copy(
            currentIndex = player.currentMediaItemIndex,
            currentSongId = player.currentMediaItem?.mediaId?.toLongOrNull()
        )
        persistPlaybackState()
    }

    /**
     * Clear the queue. The song that is playing keeps playing: it becomes
     * the only remaining item. With nothing playing, the queue empties.
     */
    fun clearQueue() {
        val player = controller ?: return
        val currentIndex = player.currentMediaItemIndex
        val current = _queue.value.getOrNull(currentIndex)
        if (current == null) {
            _queue.value = emptyList()
            player.clearMediaItems()
            _playbackState.value = _playbackState.value.copy(
                currentIndex = -1,
                currentSongId = null
            )
            persistPlaybackState()
            return
        }
        val count = player.mediaItemCount
        if (currentIndex + 1 < count) {
            player.removeMediaItems(currentIndex + 1, count)
        }
        if (currentIndex > 0) {
            player.removeMediaItems(0, currentIndex)
        }
        _queue.value = listOf(current)
        _playbackState.value = _playbackState.value.copy(
            currentIndex = 0,
            currentSongId = current.id
        )
        persistPlaybackState()
    }

    /** Insert [song] right after the current item ("Play next"). */
    fun playNext(song: Song) {
        val player = controller ?: return
        if (_queue.value.isEmpty()) {
            playSongs(listOf(song), 0)
            return
        }
        val insertAt = (player.currentMediaItemIndex + 1).coerceAtMost(_queue.value.size)
        val newQueue = _queue.value.toMutableList().apply { add(insertAt, song) }
        _queue.value = newQueue
        player.addMediaItem(insertAt, songToMediaItem(song))
        persistPlaybackState()
    }

    fun toggleShuffle() {
        val player = controller ?: return
        player.shuffleModeEnabled = !player.shuffleModeEnabled
    }

    /** Cycle repeat: off -> all -> one -> off. */
    fun cycleRepeat() {
        val player = controller ?: return
        player.repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    /** Set playback speed, clamped to 0.5x..2.0x. */
    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        controller?.setPlaybackSpeed(clamped)
        _playbackState.value = _playbackState.value.copy(playbackSpeed = clamped)
    }

    // -----------------------------------------------------------------------
    // Sleep timer
    // -----------------------------------------------------------------------

    private var sleepJob: Job? = null

    private val _sleepTimerRemainingSec = MutableStateFlow<Long?>(null)
    val sleepTimerRemainingSec: StateFlow<Long?> = _sleepTimerRemainingSec.asStateFlow()

    /** Pause playback after [minutes]. Pass 0 or call cancel to stop. */
    fun startSleepTimer(minutes: Int) {
        cancelSleepTimer()
        if (minutes <= 0) return
        var remaining = minutes * 60L
        _sleepTimerRemainingSec.value = remaining
        sleepJob = viewModelScope.launch {
            while (remaining > 0L) {
                delay(1_000L)
                remaining -= 1L
                _sleepTimerRemainingSec.value = remaining
            }
            controller?.pause()
            _sleepTimerRemainingSec.value = null
        }
    }

    fun cancelSleepTimer() {
        sleepJob?.cancel()
        sleepJob = null
        _sleepTimerRemainingSec.value = null
    }

    override fun onCleared() {
        persistPlaybackState()
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        super.onCleared()
    }
}
