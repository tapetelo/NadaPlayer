package com.tapetelo.nada.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tapetelo.nada.data.Song
import com.tapetelo.nada.ui.components.AddToPlaylistDialog
import com.tapetelo.nada.ui.components.SongCover
import com.tapetelo.nada.ui.nowplaying.NowPlayingScreen
import com.tapetelo.nada.ui.screens.AlbumsScreen
import com.tapetelo.nada.ui.screens.ArtistsScreen
import com.tapetelo.nada.ui.screens.FoldersScreen
import com.tapetelo.nada.ui.screens.HomeScreen
import com.tapetelo.nada.ui.screens.PlaylistDetailScreen
import com.tapetelo.nada.ui.screens.PlaylistsScreen
import com.tapetelo.nada.ui.screens.SongListDetailScreen
import com.tapetelo.nada.ui.screens.SongsScreen
import com.tapetelo.nada.ui.theme.NadaAmber
import com.tapetelo.nada.viewmodel.PlayerViewModel
import kotlinx.coroutines.launch

enum class NadaTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Filled.Home),
    SONGS("Songs", Icons.Filled.MusicNote),
    ALBUMS("Albums", Icons.Filled.Album),
    ARTISTS("Artists", Icons.Filled.Person),
    FOLDERS("Folders", Icons.Filled.Folder),
    PLAYLISTS("Playlists", Icons.Filled.PlaylistPlay)
}

/**
 * Root composable: state-based navigation (tabs + detail selections +
 * Now Playing overlay) with a persistent mini player.
 */
@Composable
fun NadaApp(viewModel: PlayerViewModel) {
    var selectedTab by remember { mutableStateOf(NadaTab.HOME) }
    var selectedAlbum by remember { mutableStateOf<String?>(null) }
    var selectedArtist by remember { mutableStateOf<String?>(null) }
    var selectedFolderPath by remember { mutableStateOf<String?>(null) }
    var selectedPlaylistId by remember { mutableStateOf<Long?>(null) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var songForPlaylist by remember { mutableStateOf<Song?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val currentSong by viewModel.currentSong.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val albums by viewModel.albums.collectAsState()
    val artists by viewModel.artists.collectAsState()
    val folders by viewModel.folders.collectAsState()

    fun showMessage(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun onSongClick(song: Song, contextList: List<Song>) {
        viewModel.playSong(song, contextList)
    }

    BackHandler(enabled = showNowPlaying) { showNowPlaying = false }
    BackHandler(
        enabled = !showNowPlaying &&
            (selectedAlbum != null || selectedArtist != null ||
                selectedFolderPath != null || selectedPlaylistId != null)
    ) {
        selectedAlbum = null
        selectedArtist = null
        selectedFolderPath = null
        selectedPlaylistId = null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            // Content must stay inside the safe drawing area: below the
            // status bar and above the navigation bar.
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                Column {
                    if (currentSong != null && !showNowPlaying) {
                        MiniPlayer(
                            viewModel = viewModel,
                            onOpen = { showNowPlaying = true }
                        )
                    }
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        NadaTab.values().forEach { tab ->
                            NavigationBarItem(
                                selected = selectedTab == tab &&
                                    selectedAlbum == null &&
                                    selectedArtist == null &&
                                    selectedFolderPath == null &&
                                    selectedPlaylistId == null,
                                onClick = {
                                    selectedTab = tab
                                    selectedAlbum = null
                                    selectedArtist = null
                                    selectedFolderPath = null
                                    selectedPlaylistId = null
                                },
                                icon = {
                                    Icon(tab.icon, contentDescription = tab.label)
                                },
                                label = {
                                    Text(
                                        tab.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = NadaAmber,
                                    selectedTextColor = NadaAmber,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                val albumName = selectedAlbum
                val artistName = selectedArtist
                val folderPath = selectedFolderPath
                val playlistId = selectedPlaylistId
                when {
                    albumName != null -> {
                        val album = albums.firstOrNull { it.name == albumName }
                        SongListDetailScreen(
                            title = albumName,
                            subtitle = album?.artist ?: "Album",
                            songs = album?.songs ?: emptyList(),
                            coverUri = album?.coverUri,
                            viewModel = viewModel,
                            onBack = { selectedAlbum = null },
                            onAddToPlaylist = { songForPlaylist = it }
                        )
                    }
                    artistName != null -> {
                        val artist = artists.firstOrNull { it.name == artistName }
                        SongListDetailScreen(
                            title = artistName,
                            subtitle = "Artist",
                            songs = artist?.songs ?: emptyList(),
                            coverUri = artist?.coverUri,
                            viewModel = viewModel,
                            onBack = { selectedArtist = null },
                            onAddToPlaylist = { songForPlaylist = it }
                        )
                    }
                    folderPath != null -> {
                        val folder = folders.firstOrNull { it.path == folderPath }
                        SongListDetailScreen(
                            title = folder?.name ?: "Folder",
                            subtitle = folder?.displayPath ?: "Folder",
                            songs = folder?.songs ?: emptyList(),
                            coverUri = folder?.coverUri,
                            viewModel = viewModel,
                            onBack = { selectedFolderPath = null },
                            onAddToPlaylist = { songForPlaylist = it }
                        )
                    }
                    playlistId != null -> {
                        PlaylistDetailScreen(
                            playlistId = playlistId,
                            viewModel = viewModel,
                            onBack = { selectedPlaylistId = null },
                            onAddToPlaylist = { songForPlaylist = it }
                        )
                    }
                    else -> when (selectedTab) {
                        NadaTab.HOME -> HomeScreen(
                            viewModel = viewModel,
                            onSongClick = ::onSongClick,
                            onAddToPlaylist = { songForPlaylist = it }
                        )
                        NadaTab.SONGS -> SongsScreen(
                            viewModel = viewModel,
                            onSongClick = ::onSongClick,
                            onAddToPlaylist = { songForPlaylist = it }
                        )
                        NadaTab.ALBUMS -> AlbumsScreen(
                            viewModel = viewModel,
                            onAlbumClick = { selectedAlbum = it }
                        )
                        NadaTab.ARTISTS -> ArtistsScreen(
                            viewModel = viewModel,
                            onArtistClick = { selectedArtist = it }
                        )
                        NadaTab.FOLDERS -> FoldersScreen(
                            viewModel = viewModel,
                            onFolderClick = { selectedFolderPath = it }
                        )
                        NadaTab.PLAYLISTS -> PlaylistsScreen(
                            viewModel = viewModel,
                            onPlaylistClick = { selectedPlaylistId = it }
                        )
                    }
                }
            }
        }

        // Now Playing overlay
        AnimatedVisibility(
            visible = showNowPlaying,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            NowPlayingScreen(
                viewModel = viewModel,
                onClose = { showNowPlaying = false }
            )
        }
    }

    // Add-to-playlist dialog (shared by all screens)
    val targetSong = songForPlaylist
    if (targetSong != null) {
        AddToPlaylistDialog(
            song = targetSong,
            playlists = playlists,
            onDismiss = { songForPlaylist = null },
            onPickPlaylist = { playlist ->
                viewModel.addToPlaylist(playlist.id, targetSong.id)
                showMessage("Added \"${targetSong.title}\" to ${playlist.name}")
                songForPlaylist = null
            },
            onCreatePlaylist = { name ->
                viewModel.createPlaylist(name) { newId ->
                    viewModel.addToPlaylist(newId, targetSong.id)
                    showMessage("Created playlist \"$name\" and added the song")
                }
                songForPlaylist = null
            }
        )
    }
}

/** Persistent mini player above the bottom navigation. */
@Composable
private fun MiniPlayer(
    viewModel: PlayerViewModel,
    onOpen: () -> Unit
) {
    val song by viewModel.currentSong.collectAsState()
    val playback by viewModel.playbackState.collectAsState()
    val current = song ?: return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable { onOpen() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Small spinning-style disc thumb: circular cover.
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF17100B)),
                contentAlignment = Alignment.Center
            ) {
                SongCover(
                    song = current,
                    modifier = Modifier.size(34.dp),
                    cornerRadius = 17.dp
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = current.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = current.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { viewModel.previous() }) {
                Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous")
            }
            IconButton(onClick = { viewModel.togglePlayPause() }) {
                Icon(
                    imageVector = if (playback.isPlaying) Icons.Filled.Pause
                    else Icons.Filled.PlayArrow,
                    contentDescription = if (playback.isPlaying) "Pause" else "Play",
                    tint = NadaAmber,
                    modifier = Modifier.size(30.dp)
                )
            }
            IconButton(onClick = { viewModel.next() }) {
                Icon(Icons.Filled.SkipNext, contentDescription = "Next")
            }
        }
        val progress = if (playback.durationMs > 0L) {
            (playback.positionMs.toFloat() / playback.durationMs.toFloat())
                .coerceIn(0f, 1f)
        } else {
            0f
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp),
            color = NadaAmber,
            trackColor = Color.Transparent
        )
    }
}
