package com.tapetelo.nada.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tapetelo.nada.data.FolderGroup
import com.tapetelo.nada.data.GenreGroup
import com.tapetelo.nada.data.Playlist
import com.tapetelo.nada.data.Song
import com.tapetelo.nada.ui.components.CoverImage
import com.tapetelo.nada.ui.components.EmptyState
import com.tapetelo.nada.ui.components.PlaylistNameDialog
import com.tapetelo.nada.ui.components.SearchField
import com.tapetelo.nada.ui.components.SectionHeader
import com.tapetelo.nada.ui.components.SongCover
import com.tapetelo.nada.ui.components.SongRow
import com.tapetelo.nada.ui.components.SortMenu
import com.tapetelo.nada.ui.components.TopMenuBar
import com.tapetelo.nada.util.formatCountAndDuration
import com.tapetelo.nada.viewmodel.PlayerViewModel

// ---------------------------------------------------------------------------
// Home
// ---------------------------------------------------------------------------

@Composable
fun HomeScreen(
    viewModel: PlayerViewModel,
    onSongClick: (Song, List<Song>) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onDeleteSong: (Song) -> Unit,
    onMenuClick: () -> Unit,
    onHistoryClick: () -> Unit = {},
    onFavoritesClick: () -> Unit = {},
    onMostPlayedClick: () -> Unit = {},
    onRecentlyAddedClick: () -> Unit = {},
    onSmartMixClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val recentlyAdded by viewModel.recentlyAdded.collectAsState()
    val smartMix by viewModel.smartMix.collectAsState()
    val allSongs by viewModel.allSongs.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val favoriteIds by viewModel.favoriteIds.collectAsState()
    val playback by viewModel.playbackState.collectAsState()

    if (isLoading) {
        LoadingBox(modifier)
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onMenuClick) {
                    Icon(
                        imageVector = Icons.Filled.Menu,
                        contentDescription = "Open menu",
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
                Column {
                    Text(
                        text = "Nada Player",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Warm tunes, spinning vinyl.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Quick actions: pastel circles like the reference design.
        // History / Most played open their lists, Favorites opens the
        // Favorites screen, Shuffle plays the whole library shuffled.
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                QuickActionButton(
                    label = "History",
                    icon = Icons.Filled.History,
                    circleColor = Color(0xFFCFE8F7),
                    iconColor = Color(0xFF0B4F6C),
                    onClick = onHistoryClick
                )
                QuickActionButton(
                    label = "Favorites",
                    icon = Icons.Filled.FavoriteBorder,
                    circleColor = Color(0xFFF9D7F2),
                    iconColor = Color(0xFF7B2D8B),
                    onClick = onFavoritesClick
                )
                QuickActionButton(
                    label = "Most played",
                    icon = Icons.Filled.TrendingUp,
                    circleColor = Color(0xFFFDE3CF),
                    iconColor = Color(0xFF8A4B08),
                    onClick = onMostPlayedClick
                )
                QuickActionButton(
                    label = "Shuffle",
                    icon = Icons.Filled.Shuffle,
                    circleColor = Color(0xFFD3F2C2),
                    iconColor = Color(0xFF1E6B1E),
                    onClick = { viewModel.playAllShuffled() }
                )
            }
        }

        if (allSongs.isEmpty()) {
            item {
                EmptyState(
                    title = "No songs found on this device yet",
                    message = "Add music files to your device storage and they will appear here. If you denied the audio permission, grant it to see your library."
                )
            }
        } else {
            // Recently added: two-row horizontal preview with an
            // arrow to the full list (like the reference design).
            item {
                SectionHeader(
                    title = "Recently added",
                    action = {
                        IconButton(onClick = onRecentlyAddedClick) {
                            Icon(
                                imageVector = Icons.Filled.ArrowForward,
                                contentDescription = "See all recently added",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                )
            }
            item {
                SongPreviewGrid(
                    songs = recentlyAdded.take(20),
                    favoriteIds = favoriteIds,
                    currentSongId = playback.currentSongId,
                    onSongClick = { song ->
                        onSongClick(song, recentlyAdded.take(100))
                    }
                )
            }

            // Smart mix below it, same two-row preview: favorites +
            // most played + recently played + random, refreshed daily.
            if (smartMix.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Smart mix",
                        action = {
                            IconButton(onClick = onSmartMixClick) {
                                Icon(
                                    imageVector = Icons.Filled.ArrowForward,
                                    contentDescription = "See all smart mix",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    )
                }
                item {
                    SongPreviewGrid(
                        songs = smartMix,
                        favoriteIds = favoriteIds,
                        currentSongId = playback.currentSongId,
                        onSongClick = { song -> onSongClick(song, smartMix) }
                    )
                }
            }
        }
    }
}

/**
 * Two-row horizontal preview (Recently added / Smart mix on Home),
 * after the user's reference: wide rounded cards scrolling sideways
 * in two rows, cover (or the warm ♪ default art) on the left,
 * title + artist on the right. Tapping a card plays it with the
 * section list as the queue; the header arrow opens the full list.
 */
@Composable
private fun SongPreviewGrid(
    songs: List<Song>,
    favoriteIds: Set<Long>,
    currentSongId: Long?,
    onSongClick: (Song) -> Unit
) {
    LazyHorizontalGrid(
        rows = GridCells.Fixed(2),
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 2.dp)
    ) {
        items(songs, key = { it.id }) { song ->
            SongPreviewCard(
                song = song,
                isFavorite = song.id in favoriteIds,
                isCurrent = song.id == currentSongId,
                onClick = { onSongClick(song) }
            )
        }
    }
}

@Composable
private fun SongPreviewCard(
    song: Song,
    isFavorite: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .width(292.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(
                if (isCurrent)
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.surfaceContainerHigh
            )
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            SongCover(
                song = song,
                modifier = Modifier.size(52.dp),
                cornerRadius = 12.dp
            )
            if (isFavorite) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(3.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = "Favorite",
                        tint = Color(0xFFFFC7D6),
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (isCurrent) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** One pastel-circle quick action on Home (icon circle + label below). */
@Composable
private fun QuickActionButton(
    label: String,
    icon: ImageVector,
    circleColor: Color,
    iconColor: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(circleColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconColor,
                modifier = Modifier.size(25.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

/**
 * Simple song-list screen behind the Home quick actions
 * (History = recently played, Most played). Back arrow, Play all /
 * Shuffle, then the songs as rows.
 */
@Composable
fun QuickListScreen(
    title: String,
    songs: List<Song>,
    emptyTitle: String,
    emptyMessage: String,
    viewModel: PlayerViewModel,
    onBack: () -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onDeleteSong: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    val favoriteIds by viewModel.favoriteIds.collectAsState()
    val playback by viewModel.playbackState.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = "${songs.size} songs",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp)
            )
            if (songs.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(start = 12.dp)
                ) {
                    Button(onClick = { viewModel.playSongs(songs, 0) }) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Play all")
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.playSongs(
                                songs,
                                songs.indices.random(),
                                shuffle = true
                            )
                        }
                    ) {
                        Icon(Icons.Filled.Shuffle, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Shuffle")
                    }
                }
            }
        }
        if (isLoading) {
            LoadingBox(Modifier.fillMaxSize())
        } else if (songs.isEmpty()) {
            EmptyState(title = emptyTitle, message = emptyMessage)
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(songs, key = { it.id }) { song ->
                    SongRow(
                        song = song,
                        isFavorite = song.id in favoriteIds,
                        isCurrent = song.id == playback.currentSongId,
                        onClick = { viewModel.playSong(song, songs) },
                        onToggleFavorite = { viewModel.toggleFavorite(song.id) },
                        onPlayNext = { viewModel.playNext(song) },
                        onAddToPlaylist = { onAddToPlaylist(song) },
                        onDelete = { onDeleteSong(song) }
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Songs
// ---------------------------------------------------------------------------

@Composable
fun SongsScreen(
    viewModel: PlayerViewModel,
    onSongClick: (Song, List<Song>) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onDeleteSong: (Song) -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val songs by viewModel.visibleSongs.collectAsState()
    val query by viewModel.searchQuery.collectAsState()
    val sortMode by viewModel.sortMode.collectAsState()
    val favoriteIds by viewModel.favoriteIds.collectAsState()
    val playback by viewModel.playbackState.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            TopMenuBar(title = "Songs", onMenuClick = onMenuClick)
            Spacer(Modifier.height(10.dp))
            SearchField(query = query, onQueryChange = { viewModel.setSearchQuery(it) })
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${songs.size} songs",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SortMenu(current = sortMode, onSelect = { viewModel.setSortMode(it) })
            }
        }
        if (isLoading) {
            LoadingBox(Modifier.fillMaxSize())
        } else if (songs.isEmpty()) {
            EmptyState(
                title = "No songs found",
                message = if (query.isBlank())
                    "No music was found on this device. Add music files to your storage and they will appear here."
                else
                    "Nothing matches \"$query\". Try a different search."
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(songs, key = { it.id }) { song ->
                    SongRow(
                        song = song,
                        isFavorite = song.id in favoriteIds,
                        isCurrent = song.id == playback.currentSongId,
                        onClick = { onSongClick(song, songs) },
                        onToggleFavorite = { viewModel.toggleFavorite(song.id) },
                        onPlayNext = { viewModel.playNext(song) },
                        onAddToPlaylist = { onAddToPlaylist(song) },
                                onDelete = { onDeleteSong(song) }
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Albums
// ---------------------------------------------------------------------------

@Composable
fun AlbumsScreen(
    viewModel: PlayerViewModel,
    onAlbumClick: (String) -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val albums by viewModel.albums.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    var query by remember { mutableStateOf("") }

    val visibleAlbums = if (query.isBlank()) {
        albums
    } else {
        val q = query.trim().lowercase()
        albums.filter {
            it.name.lowercase().contains(q) ||
                it.artist.lowercase().contains(q)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            TopMenuBar(title = "Albums", onMenuClick = onMenuClick)
            Spacer(Modifier.height(10.dp))
            SearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = "Search albums"
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${visibleAlbums.size} albums",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (isLoading) {
            LoadingBox(Modifier.fillMaxSize())
        } else if (visibleAlbums.isEmpty()) {
            EmptyState(
                title = "No albums found",
                message = if (query.isBlank())
                    "Albums from your device library will appear here."
                else
                    "Nothing matches \"$query\". Try a different search."
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(visibleAlbums, key = { it.name }) { album ->
                    Card(
                        modifier = Modifier.clickable { onAlbumClick(album.name) },
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            CoverImage(
                                coverUri = album.coverUri,
                                contentDescription = "Cover of ${album.name}",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = album.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${album.artist} • ${album.songs.size} songs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Artists
// ---------------------------------------------------------------------------

@Composable
fun ArtistsScreen(
    viewModel: PlayerViewModel,
    onArtistClick: (String) -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val artists by viewModel.artists.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    Column(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            TopMenuBar(title = "Artists", onMenuClick = onMenuClick)
        }
        if (isLoading) {
            LoadingBox(Modifier.fillMaxSize())
        } else if (artists.isEmpty()) {
            EmptyState(
                title = "No artists found",
                message = "Artists from your device library will appear here."
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(artists, key = { it.name }) { artist ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onArtistClick(artist.name) },
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CoverImage(
                                coverUri = artist.coverUri,
                                contentDescription = null,
                                modifier = Modifier.size(56.dp),
                                cornerRadius = 28.dp
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = artist.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${artist.albumCount} albums • ${artist.songs.size} songs",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = "Play ${artist.name}",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Folders
// ---------------------------------------------------------------------------

@Composable
fun FoldersScreen(
    viewModel: PlayerViewModel,
    onFolderClick: (String) -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val folders by viewModel.folders.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    var query by remember { mutableStateOf("") }

    val visibleFolders = if (query.isBlank()) {
        folders
    } else {
        val q = query.trim().lowercase()
        folders.filter {
            it.name.lowercase().contains(q) ||
                it.displayPath.lowercase().contains(q)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            TopMenuBar(title = "Folders", onMenuClick = onMenuClick)
            Spacer(Modifier.height(10.dp))
            SearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = "Search folders"
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${visibleFolders.size} folders",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (isLoading) {
            LoadingBox(Modifier.fillMaxSize())
        } else if (visibleFolders.isEmpty()) {
            EmptyState(
                title = "No folders found",
                message = if (query.isBlank())
                    "Folders from your device library will appear here."
                else
                    "Nothing matches \"$query\". Try a different search."
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(visibleFolders, key = { it.path }) { folder ->
                    FolderRow(
                        folder = folder,
                        onClick = { onFolderClick(folder.path) },
                        onPlayAll = { viewModel.playSongs(folder.songs, 0) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderRow(
    folder: FolderGroup,
    onClick: () -> Unit,
    onPlayAll: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = folder.displayPath,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatCountAndDuration(
                        folder.songs.size,
                        folder.totalDurationMs
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onPlayAll) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = "Play all songs in ${folder.name}",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Playlists
// ---------------------------------------------------------------------------

@Composable
fun PlaylistsScreen(
    viewModel: PlayerViewModel,
    onPlaylistClick: (Long) -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val playlists by viewModel.playlists.collectAsState()
    val counts by viewModel.playlistCounts.collectAsState()
    val favoriteSongs by viewModel.favoriteSongs.collectAsState()
    var showCreateDialog by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    val visiblePlaylists = if (query.isBlank()) {
        playlists
    } else {
        val q = query.trim().lowercase()
        playlists.filter { it.name.lowercase().contains(q) }
    }
    val showFavoritesCard = query.isBlank() ||
        "favorites".contains(query.trim().lowercase())

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            TopMenuBar(
                title = "Playlists",
                onMenuClick = onMenuClick,
                action = {
                    Button(onClick = { showCreateDialog = true }) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("New playlist")
                    }
                }
            )
            Spacer(Modifier.height(10.dp))
            SearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = "Search playlists"
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (showFavoritesCard) item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Favorites",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "${favoriteSongs.size} songs",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (favoriteSongs.isNotEmpty()) {
                            IconButton(
                                onClick = { viewModel.playSongs(favoriteSongs, 0) }
                            ) {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = "Play favorites",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            if (visiblePlaylists.isEmpty()) {
                item {
                    EmptyState(
                        title = if (query.isBlank()) "No playlists yet"
                        else "No playlists found",
                        message = if (query.isBlank())
                            "Tap \"New playlist\" to create your first one, then add songs from the song menu."
                        else
                            "Nothing matches \"$query\". Try a different search."
                    )
                }
            } else {
                items(visiblePlaylists, key = { it.id }) { playlist ->
                    PlaylistRow(
                        playlist = playlist,
                        songCount = counts[playlist.id] ?: 0,
                        onClick = { onPlaylistClick(playlist.id) },
                        onDelete = { viewModel.deletePlaylist(playlist.id) }
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        PlaylistNameDialog(
            title = "New playlist",
            confirmLabel = "Create",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                viewModel.createPlaylist(name)
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun PlaylistRow(
    playlist: Playlist,
    songCount: Int,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.QueueMusic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$songCount songs",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "Delete playlist ${playlist.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Favorites (reached from the navigation drawer)
// ---------------------------------------------------------------------------

@Composable
fun FavoritesScreen(
    viewModel: PlayerViewModel,
    onSongClick: (Song, List<Song>) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onDeleteSong: (Song) -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val favoriteSongs by viewModel.favoriteSongs.collectAsState()
    val favoriteIds by viewModel.favoriteIds.collectAsState()
    val playback by viewModel.playbackState.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            TopMenuBar(title = "Favorites", onMenuClick = onMenuClick)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${favoriteSongs.size} songs",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (favoriteSongs.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { viewModel.playSongs(favoriteSongs, 0) }) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Play all")
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.playSongs(
                                favoriteSongs,
                                favoriteSongs.indices.random(),
                                shuffle = true
                            )
                        }
                    ) {
                        Icon(Icons.Filled.Shuffle, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Shuffle")
                    }
                }
            }
        }
        if (isLoading) {
            LoadingBox(Modifier.fillMaxSize())
        } else if (favoriteSongs.isEmpty()) {
            EmptyState(
                title = "No favorites yet",
                message = "Tap the heart on any song and it will show up here."
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(favoriteSongs, key = { it.id }) { song ->
                    SongRow(
                        song = song,
                        isFavorite = song.id in favoriteIds,
                        isCurrent = song.id == playback.currentSongId,
                        onClick = { onSongClick(song, favoriteSongs) },
                        onToggleFavorite = { viewModel.toggleFavorite(song.id) },
                        onPlayNext = { viewModel.playNext(song) },
                        onAddToPlaylist = { onAddToPlaylist(song) },
                                onDelete = { onDeleteSong(song) }
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Detail (album / artist / playlist)
// ---------------------------------------------------------------------------

@Composable
fun SongListDetailScreen(
    title: String,
    subtitle: String,
    songs: List<Song>,
    coverUri: Any?,
    viewModel: PlayerViewModel,
    onBack: () -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onDeleteSong: (Song) -> Unit,
    onRemoveFromPlaylist: ((Song) -> Unit)? = null,
    onRenamePlaylist: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val favoriteIds by viewModel.favoriteIds.collectAsState()
    val playback by viewModel.playbackState.collectAsState()

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (onRenamePlaylist != null) {
                IconButton(onClick = onRenamePlaylist) {
                    Icon(Icons.Filled.Edit, contentDescription = "Rename playlist")
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CoverImage(
                        coverUri = coverUri,
                        contentDescription = "Cover of $title",
                        modifier = Modifier.size(96.dp),
                        cornerRadius = 16.dp
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formatCountAndDuration(
                                songs.size,
                                songs.sumOf { it.durationMs }
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { viewModel.playSongs(songs, 0) },
                        enabled = songs.isNotEmpty()
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Play all")
                    }
                    OutlinedButton(
                        onClick = {
                            if (songs.isNotEmpty()) {
                                viewModel.playSongs(
                                    songs,
                                    songs.indices.random(),
                                    shuffle = true
                                )
                            }
                        },
                        enabled = songs.isNotEmpty()
                    ) {
                        Icon(Icons.Filled.Shuffle, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Shuffle")
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            if (songs.isEmpty()) {
                item {
                    EmptyState(
                        title = "Nothing here yet",
                        message = "Songs you add will show up in this list."
                    )
                }
            } else {
                items(songs, key = { it.id }) { song ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.weight(1f)) {
                            SongRow(
                                song = song,
                                isFavorite = song.id in favoriteIds,
                                isCurrent = song.id == playback.currentSongId,
                                onClick = { viewModel.playSong(song, songs) },
                                onToggleFavorite = { viewModel.toggleFavorite(song.id) },
                                onPlayNext = { viewModel.playNext(song) },
                                onAddToPlaylist = { onAddToPlaylist(song) },
                                onDelete = { onDeleteSong(song) }
                            )
                        }
                        if (onRemoveFromPlaylist != null) {
                            IconButton(onClick = { onRemoveFromPlaylist(song) }) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "Remove ${song.title} from playlist",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistDetailScreen(
    playlistId: Long,
    viewModel: PlayerViewModel,
    onBack: () -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onDeleteSong: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    val playlists by viewModel.playlists.collectAsState()
    val playlist = playlists.firstOrNull { it.id == playlistId }
    val songs by viewModel.playlistSongs(playlistId).collectAsState()
    var showRenameDialog by remember { mutableStateOf(false) }

    if (playlist == null) {
        EmptyState(
            title = "Playlist not found",
            message = "This playlist may have been deleted.",
            modifier = modifier
        )
        return
    }

    SongListDetailScreen(
        title = playlist.name,
        subtitle = "Playlist",
        songs = songs,
        coverUri = songs.firstOrNull()?.coverUri,
        viewModel = viewModel,
        onBack = onBack,
        onAddToPlaylist = onAddToPlaylist,
        onDeleteSong = onDeleteSong,
        onRemoveFromPlaylist = { song ->
            viewModel.removeFromPlaylist(playlistId, song.id)
        },
        onRenamePlaylist = { showRenameDialog = true },
        modifier = modifier
    )

    if (showRenameDialog) {
        PlaylistNameDialog(
            title = "Rename playlist",
            confirmLabel = "Save",
            initialName = playlist.name,
            onDismiss = { showRenameDialog = false },
            onConfirm = { name ->
                viewModel.renamePlaylist(playlist, name)
                showRenameDialog = false
            }
        )
    }
}

// ---------------------------------------------------------------------------
// Genres
// ---------------------------------------------------------------------------

@Composable
fun GenresScreen(
    viewModel: PlayerViewModel,
    onGenreClick: (String) -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val genres by viewModel.genres.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    var query by remember { mutableStateOf("") }

    val visibleGenres = if (query.isBlank()) {
        genres
    } else {
        val q = query.trim().lowercase()
        genres.filter { it.name.lowercase().contains(q) }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            TopMenuBar(title = "Genres", onMenuClick = onMenuClick)
            Spacer(Modifier.height(10.dp))
            SearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = "Search genres"
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${visibleGenres.size} genres",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (isLoading) {
            LoadingBox(Modifier.fillMaxSize())
        } else if (visibleGenres.isEmpty()) {
            EmptyState(
                title = "No genres found",
                message = if (query.isBlank())
                    "No genres found in your music files"
                else
                    "Nothing matches \"$query\". Try a different search."
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(visibleGenres, key = { it.name }) { genre ->
                    GenreRow(
                        genre = genre,
                        onClick = { onGenreClick(genre.name) },
                        onPlayAll = { viewModel.playSongs(genre.songs, 0) }
                    )
                }
            }
        }
    }
}

@Composable
private fun GenreRow(
    genre: GenreGroup,
    onClick: () -> Unit,
    onPlayAll: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Category,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = genre.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatCountAndDuration(
                        genre.songs.size,
                        genre.totalDurationMs
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onPlayAll) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = "Play all songs in ${genre.name}",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Queue (play queue)
// ---------------------------------------------------------------------------

/**
 * Full play-queue screen: tap a song to jump to it, remove single
 * songs, or clear the whole queue (the playing song keeps playing).
 * Uses the same queue state as the Now Playing queue sheet.
 */
@Composable
fun QueueScreen(
    viewModel: PlayerViewModel,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val queue by viewModel.queue.collectAsState()
    val playback by viewModel.playbackState.collectAsState()
    val listState = rememberLazyListState()

    LaunchedEffect(playback.currentIndex, queue.size) {
        if (playback.currentIndex in queue.indices) {
            listState.animateScrollToItem(playback.currentIndex)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            TopMenuBar(
                title = "Queue",
                onMenuClick = onMenuClick,
                action = {
                    if (queue.isNotEmpty()) {
                        TextButton(onClick = { viewModel.clearQueue() }) {
                            Text("Clear")
                        }
                    }
                }
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${queue.size} songs in queue",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (queue.isEmpty()) {
            EmptyState(
                title = "Queue is empty",
                message = "Play a song and it will show up here."
            )
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(
                    queue,
                    key = { index, song -> "${song.id}-$index" }
                ) { index, song ->
                    val isActive = index == playback.currentIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isActive)
                                    MaterialTheme.colorScheme.primaryContainer
                                        .copy(alpha = 0.5f)
                                else
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                            )
                            .clickable { viewModel.jumpToQueueIndex(index) }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(30.dp)
                        )
                        SongCover(song = song, modifier = Modifier.size(46.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isActive)
                                    MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = song.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isActive) {
                            Icon(
                                Icons.Filled.GraphicEq,
                                contentDescription = "Now playing",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = { viewModel.removeFromQueue(index) }
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Remove ${song.title} from queue",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Loading your music…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
