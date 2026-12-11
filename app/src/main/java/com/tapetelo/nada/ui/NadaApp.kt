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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tapetelo.nada.data.Song
import com.tapetelo.nada.ui.components.AddToPlaylistDialog
import com.tapetelo.nada.ui.components.SongCover
import com.tapetelo.nada.ui.nowplaying.EqualizerSheet
import com.tapetelo.nada.ui.nowplaying.NowPlayingScreen
import com.tapetelo.nada.data.DefaultBottomBarTabs
import com.tapetelo.nada.ui.screens.AlbumsScreen
import com.tapetelo.nada.ui.screens.ArtistsScreen
import com.tapetelo.nada.ui.screens.FavoritesScreen
import com.tapetelo.nada.ui.screens.FoldersScreen
import com.tapetelo.nada.ui.screens.GenresScreen
import com.tapetelo.nada.ui.screens.HomeScreen
import com.tapetelo.nada.ui.screens.MAX_BOTTOM_BAR_TABS
import com.tapetelo.nada.ui.screens.MIN_BOTTOM_BAR_TABS
import com.tapetelo.nada.ui.screens.PlaylistDetailScreen
import com.tapetelo.nada.ui.screens.PlaylistsScreen
import com.tapetelo.nada.ui.screens.QueueScreen
import com.tapetelo.nada.ui.screens.SettingsScreen
import com.tapetelo.nada.ui.screens.SongListDetailScreen
import com.tapetelo.nada.ui.screens.SongsScreen
import com.tapetelo.nada.ui.screens.TabBarSettingsScreen
import com.tapetelo.nada.viewmodel.PlayerViewModel
import kotlinx.coroutines.launch

enum class NadaTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Filled.Home),
    SONGS("Songs", Icons.Filled.MusicNote),
    ALBUMS("Albums", Icons.Filled.Album),
    ARTISTS("Artists", Icons.Filled.Person),
    FOLDERS("Folders", Icons.Filled.Folder),
    PLAYLISTS("Playlists", Icons.Filled.PlaylistPlay),
    FAVORITES("Favorites", Icons.Filled.Favorite),
    GENRES("Genres", Icons.Filled.Category),
    QUEUE("Queue", Icons.Filled.QueueMusic)
}

/**
 * Tabs shown in the sidebar (drawer), in order. Home, Albums, Artists,
 * and Playlists live in the bottom bar (or its customization) instead.
 */
private val DrawerTabs = listOf(
    NadaTab.SONGS,
    NadaTab.FOLDERS,
    NadaTab.GENRES,
    NadaTab.FAVORITES,
    NadaTab.QUEUE
)

/**
 * Resolve persisted bottom-bar tab keys to tabs: unknown keys are
 * dropped, duplicates removed, at most [MAX_BOTTOM_BAR_TABS] kept.
 * Falls back to the defaults when fewer than [MIN_BOTTOM_BAR_TABS]
 * valid tabs remain.
 */
private fun List<String>.toBottomBarTabs(): List<NadaTab> {
    val tabs = mapNotNull { key ->
        NadaTab.entries.firstOrNull { it.name == key }
    }.distinct().take(MAX_BOTTOM_BAR_TABS)
    return if (tabs.size >= MIN_BOTTOM_BAR_TABS) {
        tabs
    } else {
        DefaultBottomBarTabs.mapNotNull { key ->
            NadaTab.entries.firstOrNull { it.name == key }
        }
    }
}

/**
 * Root composable: a modal navigation drawer (sidebar) plus state-based
 * navigation (tabs + Favorites + Settings + detail selections + Now
 * Playing overlay) with a persistent mini player.
 *
 * The bottom navigation bar can be hidden from Settings; the drawer
 * (hamburger button or edge swipe) then becomes the way to move between
 * categories. The mini player stays visible either way.
 */
@Composable
fun NadaApp(viewModel: PlayerViewModel) {
    var selectedTab by remember { mutableStateOf(NadaTab.HOME) }
    var selectedAlbum by remember { mutableStateOf<String?>(null) }
    var selectedArtist by remember { mutableStateOf<String?>(null) }
    var selectedFolderPath by remember { mutableStateOf<String?>(null) }
    var selectedGenre by remember { mutableStateOf<String?>(null) }
    var selectedPlaylistId by remember { mutableStateOf<Long?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showTabBarSettings by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var songForPlaylist by remember { mutableStateOf<Song?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val settings by viewModel.settings.collectAsState()
    val currentSong by viewModel.currentSong.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val albums by viewModel.albums.collectAsState()
    val artists by viewModel.artists.collectAsState()
    val folders by viewModel.folders.collectAsState()
    val genres by viewModel.genres.collectAsState()

    val bottomBarTabs = remember(settings.bottomBarTabs) {
        settings.bottomBarTabs.toBottomBarTabs()
    }

    fun showMessage(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun onSongClick(song: Song, contextList: List<Song>) {
        viewModel.playSong(song, contextList)
    }

    fun clearDetails() {
        selectedAlbum = null
        selectedArtist = null
        selectedFolderPath = null
        selectedGenre = null
        selectedPlaylistId = null
    }

    fun openDrawer() {
        scope.launch { drawerState.open() }
    }

    fun closeDrawer() {
        scope.launch { drawerState.close() }
    }

    fun selectTab(tab: NadaTab) {
        selectedTab = tab
        clearDetails()
        showSettings = false
        showTabBarSettings = false
        closeDrawer()
    }

    val hasDetail = selectedAlbum != null || selectedArtist != null ||
        selectedFolderPath != null || selectedGenre != null ||
        selectedPlaylistId != null

    BackHandler(enabled = showNowPlaying) { showNowPlaying = false }
    BackHandler(enabled = !showNowPlaying && showTabBarSettings) {
        showTabBarSettings = false
    }
    BackHandler(enabled = !showNowPlaying && !showTabBarSettings && showSettings) {
        showSettings = false
    }
    BackHandler(
        enabled = !showNowPlaying && !showTabBarSettings && !showSettings && hasDetail
    ) {
        clearDetails()
    }
    // Registered last so it wins while the drawer is open.
    BackHandler(enabled = drawerState.isOpen) { closeDrawer() }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !showNowPlaying,
        drawerContent = {
            NadaDrawerContent(
                selectedTab = selectedTab,
                hasDetail = hasDetail,
                showSettings = showSettings || showTabBarSettings,
                onSelectTab = ::selectTab,
                onEqualizerClick = {
                    closeDrawer()
                    showEqualizer = true
                },
                onSettingsClick = {
                    showSettings = true
                    showTabBarSettings = false
                    closeDrawer()
                }
            )
        }
    ) {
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
                        if (settings.showBottomBar) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                bottomBarTabs.forEach { tab ->
                                    NavigationBarItem(
                                        selected = selectedTab == tab &&
                                            !hasDetail && !showSettings &&
                                            !showTabBarSettings,
                                        onClick = { selectTab(tab) },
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
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    )
                                }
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
                    val genreName = selectedGenre
                    val playlistId = selectedPlaylistId
                    when {
                        showTabBarSettings -> TabBarSettingsScreen(
                            initialTabs = bottomBarTabs,
                            onSave = { tabs ->
                                viewModel.setBottomBarTabs(tabs.map { it.name })
                                showTabBarSettings = false
                            },
                            onBack = { showTabBarSettings = false }
                        )
                        showSettings -> SettingsScreen(
                            viewModel = viewModel,
                            onBack = { showSettings = false },
                            onTabBarClick = { showTabBarSettings = true }
                        )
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
                        genreName != null -> {
                            val genre = genres.firstOrNull { it.name == genreName }
                            SongListDetailScreen(
                                title = genreName,
                                subtitle = "Genre",
                                songs = genre?.songs ?: emptyList(),
                                coverUri = genre?.coverUri,
                                viewModel = viewModel,
                                onBack = { selectedGenre = null },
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
                                onAddToPlaylist = { songForPlaylist = it },
                                onMenuClick = ::openDrawer
                            )
                            NadaTab.SONGS -> SongsScreen(
                                viewModel = viewModel,
                                onSongClick = ::onSongClick,
                                onAddToPlaylist = { songForPlaylist = it },
                                onMenuClick = ::openDrawer
                            )
                            NadaTab.ALBUMS -> AlbumsScreen(
                                viewModel = viewModel,
                                onAlbumClick = { selectedAlbum = it },
                                onMenuClick = ::openDrawer
                            )
                            NadaTab.ARTISTS -> ArtistsScreen(
                                viewModel = viewModel,
                                onArtistClick = { selectedArtist = it },
                                onMenuClick = ::openDrawer
                            )
                            NadaTab.FOLDERS -> FoldersScreen(
                                viewModel = viewModel,
                                onFolderClick = { selectedFolderPath = it },
                                onMenuClick = ::openDrawer
                            )
                            NadaTab.PLAYLISTS -> PlaylistsScreen(
                                viewModel = viewModel,
                                onPlaylistClick = { selectedPlaylistId = it },
                                onMenuClick = ::openDrawer
                            )
                            NadaTab.FAVORITES -> FavoritesScreen(
                                viewModel = viewModel,
                                onSongClick = ::onSongClick,
                                onAddToPlaylist = { songForPlaylist = it },
                                onMenuClick = ::openDrawer
                            )
                            NadaTab.GENRES -> GenresScreen(
                                viewModel = viewModel,
                                onGenreClick = { selectedGenre = it },
                                onMenuClick = ::openDrawer
                            )
                            NadaTab.QUEUE -> QueueScreen(
                                viewModel = viewModel,
                                onMenuClick = ::openDrawer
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
    }

    // Equalizer opened from the drawer (same sheet as in Now Playing)
    if (showEqualizer) {
        EqualizerSheet(onDismiss = { showEqualizer = false })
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

/**
 * Sidebar content: app header, navigation items, version footer.
 *
 * Drawer entries: Songs, Folders, Genres, Favorites, Queue, then
 * Equalizer and Settings. Home, Albums, Artists, and Playlists are
 * reached from the bottom bar instead.
 */
@Composable
private fun NadaDrawerContent(
    selectedTab: NadaTab,
    hasDetail: Boolean,
    showSettings: Boolean,
    onSelectTab: (NadaTab) -> Unit,
    onEqualizerClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val context = LocalContext.current
    val versionName = remember {
        runCatching {
            context.packageManager
                .getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: ""
    }
    val itemColors = NavigationDrawerItemDefaults.colors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedIconColor = MaterialTheme.colorScheme.primary,
        selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurface
    )

    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF17100B)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Album,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Nada Player",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Warm tunes, spinning vinyl.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            DrawerTabs.forEach { tab ->
                NavigationDrawerItem(
                    label = { Text(tab.label) },
                    selected = selectedTab == tab && !hasDetail && !showSettings,
                    onClick = { onSelectTab(tab) },
                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                    colors = itemColors,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(8.dp))

            NavigationDrawerItem(
                label = { Text("Equalizer") },
                selected = false,
                onClick = onEqualizerClick,
                icon = { Icon(Icons.Filled.GraphicEq, contentDescription = "Equalizer") },
                colors = itemColors,
                modifier = Modifier.padding(vertical = 2.dp)
            )

            NavigationDrawerItem(
                label = { Text("Settings") },
                selected = showSettings,
                onClick = onSettingsClick,
                icon = { Icon(Icons.Filled.Settings, contentDescription = "Settings") },
                colors = itemColors,
                modifier = Modifier.padding(vertical = 2.dp)
            )

            Spacer(Modifier.weight(1f))

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Nada Player",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Text(
                text = "Version $versionName",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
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
                    tint = MaterialTheme.colorScheme.primary,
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
            color = MaterialTheme.colorScheme.primary,
            trackColor = Color.Transparent
        )
    }
}
