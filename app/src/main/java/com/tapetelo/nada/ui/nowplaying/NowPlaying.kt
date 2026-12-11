package com.tapetelo.nada.ui.nowplaying

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.tapetelo.nada.audio.VisualizerTap
import com.tapetelo.nada.data.NowPlayingStyle
import com.tapetelo.nada.data.Song
import com.tapetelo.nada.ui.theme.NadaAmber
import com.tapetelo.nada.ui.theme.NadaBurntOrange
import com.tapetelo.nada.ui.theme.NadaCream
import com.tapetelo.nada.ui.theme.NadaGold
import com.tapetelo.nada.util.placeholderAccentColor
import com.tapetelo.nada.util.extractCoverColor
import com.tapetelo.nada.util.formatDuration
import com.tapetelo.nada.util.warmTint
import com.tapetelo.nada.viewmodel.PlayerViewModel
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.random.Random

/**
 * Full-screen Now Playing.
 *
 * Hero element: a warm retro vinyl record — dark brown-black disc with
 * groove rings and a soft sheen, the album cover as the center label,
 * a spindle hole, and a decorative tonearm that swings in while playing.
 * The record spins while music plays. A toggle switches to a large
 * square cover instead. Swipe the artwork left/right for next/previous,
 * swipe down (or tap the chevron) to close.
 */
@Composable
fun NowPlayingScreen(
    viewModel: PlayerViewModel,
    onClose: () -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onDeleteSong: (Song) -> Unit,
    onBarAppearance: (topLight: Boolean, bottomLight: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val song by viewModel.currentSong.collectAsState()
    val playback by viewModel.playbackState.collectAsState()
    // Real bass level from the audio tap, gently smoothed so the
    // vinyl glow breathes with the music instead of flickering.
    val bassLevel by VisualizerTap.bassLevel.collectAsState()
    val bassPulse by animateFloatAsState(
        targetValue = if (playback.isPlaying) bassLevel else 0f,
        animationSpec = tween(durationMillis = 140),
        label = "bassPulse"
    )
    val favoriteIds by viewModel.favoriteIds.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val context = LocalContext.current

    // Artwork style comes from Settings; the toggle below writes back to
    // the same setting so both stay in sync.
    val vinylMode = settings.nowPlayingStyle == NowPlayingStyle.VINYL
    var showQueue by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var showSleepTimer by remember { mutableStateOf(false) }

    var coverColor by remember { mutableStateOf<Color?>(null) }
    LaunchedEffect(song?.id) {
        val current = song
        coverColor = if (current != null) extractCoverColor(context, current) else null
    }
    val warmAccent = coverColor?.let { warmTint(it) }
        ?: song?.let { placeholderAccentColor(it) }
        ?: NadaAmber

    // Report how light the gradient is at the top and bottom edges so
    // the (transparent) system bars get readable icons: dark icons on
    // a light gradient, light icons on a dark one. The top color is
    // the cover accent at 45% over the theme background; the bottom
    // of the gradient is the theme background itself.
    val themeBackground = MaterialTheme.colorScheme.background
    LaunchedEffect(warmAccent, themeBackground) {
        val topColor = lerp(themeBackground, warmAccent, 0.45f)
        onBarAppearance(
            topColor.luminance() > 0.4f,
            themeBackground.luminance() > 0.4f
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            // Fully opaque base first, so the library underneath can
            // never peek through; the warm gradient is painted on top.
            // Colors come from the theme, so this works in the dark warm
            // theme and the warm cream light theme alike.
            .background(MaterialTheme.colorScheme.background)
            .background(
                Brush.verticalGradient(
                    listOf(
                        warmAccent.copy(alpha = 0.45f),
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
    ) {
        if (song == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "Nothing is playing",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Pick a song from your library to start the record.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(16.dp))
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Close")
                }
            }
            return@Box
        }

        val currentSong = song!!

        Column(
            modifier = Modifier
                .fillMaxSize()
                // Keep every control inside the safe area: below the
                // status bar and fully above the navigation bar.
                .safeDrawingPadding()
                .padding(horizontal = 20.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Close Now Playing",
                        modifier = Modifier.size(30.dp)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Now Playing",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = currentSong.album,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            viewModel.setNowPlayingStyle(
                                if (vinylMode) NowPlayingStyle.COVER
                                else NowPlayingStyle.VINYL
                            )
                        }
                    ) {
                        Icon(
                            Icons.Filled.Album,
                            contentDescription = if (vinylMode)
                                "Show square cover" else "Show vinyl record",
                            tint = if (vinylMode) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    var menuExpanded by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = "More options"
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            DropdownMenuItem(
                                text = { Text("Add to playlist") },
                                leadingIcon = {
                                    Icon(Icons.Filled.PlaylistAdd, contentDescription = null)
                                },
                                onClick = {
                                    menuExpanded = false
                                    onAddToPlaylist(currentSong)
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Delete",
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDeleteSong(currentSong)
                                }
                            )
                        }
                    }
                }
            }

            // Artwork (vinyl hero / square cover) with swipe gestures
            var dragX by remember { mutableFloatStateOf(0f) }
            var dragY by remember { mutableFloatStateOf(0f) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(currentSong.id) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                when {
                                    dragX < -90f -> viewModel.next()
                                    dragX > 90f -> viewModel.previous()
                                }
                                dragX = 0f
                            },
                            onHorizontalDrag = { _, amount -> dragX += amount }
                        )
                    }
                    .pointerInput(currentSong.id) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (dragY > 120f) onClose()
                                dragY = 0f
                            },
                            onVerticalDrag = { _, amount ->
                                if (amount > 0f) dragY += amount
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                if (vinylMode) {
                    VinylRecord(
                        song = currentSong,
                        isPlaying = playback.isPlaying,
                        accent = warmAccent,
                        bassPulse = bassPulse,
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .aspectRatio(1f)
                    )
                } else {
                    SquareCover(
                        song = currentSong,
                        accent = warmAccent,
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .aspectRatio(1f)
                    )
                }
            }

            // Title / artist / favorite
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentSong.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentSong.artist,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { viewModel.toggleFavorite(currentSong.id) }) {
                    val isFavorite = currentSong.id in favoriteIds
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Favorite
                        else Icons.Filled.FavoriteBorder,
                        contentDescription = if (isFavorite)
                            "Remove from favorites" else "Add to favorites",
                        tint = if (isFavorite) NadaBurntOrange
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // Real visualizer bars, driven by the actual PCM signal
            // tapped inside ExoPlayer (VisualizerTap) — still no
            // RECORD_AUDIO permission involved.
            AnimatedBars(
                isPlaying = playback.isPlaying,
                accent = warmAccent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
            )

            Spacer(Modifier.height(4.dp))

            // Seek bar: slim 4 dp track with a round thumb.
            var scrubbing by remember { mutableStateOf(false) }
            var scrubValue by remember { mutableFloatStateOf(0f) }
            val duration = playback.durationMs.coerceAtLeast(1L)
            val sliderValue = if (scrubbing) scrubValue
            else playback.positionMs.toFloat() / duration.toFloat()
            SlimSeekBar(
                fraction = sliderValue.coerceIn(0f, 1f),
                onScrub = { fraction ->
                    scrubbing = true
                    scrubValue = fraction
                },
                onScrubFinished = {
                    viewModel.seekTo((scrubValue * duration.toFloat()).toLong())
                    scrubbing = false
                },
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDuration(
                        if (scrubbing) (scrubValue * duration).toLong()
                        else playback.positionMs
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatDuration(playback.durationMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Transport controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(onClick = { viewModel.toggleShuffle() }) {
                    Icon(
                        Icons.Filled.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (playback.shuffleEnabled)
                            MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { viewModel.previous() }) {
                    Icon(
                        Icons.Filled.SkipPrevious,
                        contentDescription = "Previous",
                        modifier = Modifier.size(38.dp)
                    )
                }
                FilledIconButton(
                    onClick = { viewModel.togglePlayPause() },
                    modifier = Modifier.size(72.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Filled.Pause
                        else Icons.Filled.PlayArrow,
                        contentDescription = if (playback.isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(40.dp)
                    )
                }
                IconButton(onClick = { viewModel.next() }) {
                    Icon(
                        Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        modifier = Modifier.size(38.dp)
                    )
                }
                IconButton(onClick = { viewModel.cycleRepeat() }) {
                    Icon(
                        imageVector = if (playback.repeatMode == Player.REPEAT_MODE_ONE)
                            Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        contentDescription = when (playback.repeatMode) {
                            Player.REPEAT_MODE_ONE -> "Repeat one"
                            Player.REPEAT_MODE_ALL -> "Repeat all"
                            else -> "Repeat off"
                        },
                        tint = if (playback.repeatMode != Player.REPEAT_MODE_OFF)
                            MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Secondary actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ActionButton(
                    label = "Queue",
                    onClick = { showQueue = true }
                ) {
                    Icon(Icons.Filled.QueueMusic, contentDescription = "Queue")
                }
                ActionButton(
                    label = "Lyrics",
                    onClick = { showLyrics = true }
                ) {
                    Icon(Icons.Filled.Subtitles, contentDescription = "Lyrics")
                }
                ActionButton(
                    label = "Equalizer",
                    onClick = { showEqualizer = true }
                ) {
                    Icon(Icons.Filled.GraphicEq, contentDescription = "Equalizer")
                }
                ActionButton(
                    label = "${playback.playbackSpeed}x",
                    onClick = { showSpeed = true }
                ) {
                    Icon(Icons.Filled.Speed, contentDescription = "Playback speed")
                }
                ActionButton(
                    label = "Sleep",
                    onClick = { showSleepTimer = true }
                ) {
                    Icon(Icons.Filled.Bedtime, contentDescription = "Sleep timer")
                }
            }
        }
    }

    if (showQueue) {
        QueueSheet(viewModel = viewModel, onDismiss = { showQueue = false })
    }
    if (showLyrics) {
        LyricsSheet(viewModel = viewModel, onDismiss = { showLyrics = false })
    }
    if (showEqualizer) {
        EqualizerSheet(onDismiss = { showEqualizer = false })
    }
    if (showSpeed) {
        SpeedSheet(viewModel = viewModel, onDismiss = { showSpeed = false })
    }
    if (showSleepTimer) {
        SleepTimerSheet(viewModel = viewModel, onDismiss = { showSleepTimer = false })
    }
}

/**
 * Slim seek bar: a 4 dp rounded track with a round 16 dp thumb.
 *
 * The touch area stays 28 dp tall so dragging and tapping remain
 * comfortable even though the visible track is thin. Colors follow
 * the theme (amber accent, dimmed inactive track) in both the dark
 * warm theme and the warm cream light theme.
 */
@Composable
private fun SlimSeekBar(
    fraction: Float,
    onScrub: (Float) -> Unit,
    onScrubFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clamped = fraction.coerceIn(0f, 1f)
    BoxWithConstraints(
        modifier = modifier
            .height(28.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onScrub((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                    onScrubFinished()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        onScrub(
                            (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        )
                    },
                    onDragEnd = { onScrubFinished() },
                    onDragCancel = { onScrubFinished() },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        onScrub(
                            (change.position.x / size.width.toFloat())
                                .coerceIn(0f, 1f)
                        )
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        // Inactive track.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
        // Active track.
        Box(
            modifier = Modifier
                .width(maxWidth * clamped)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.primary)
        )
        // Round thumb.
        Box(
            modifier = Modifier
                .offset(x = (maxWidth * clamped - 8.dp).coerceAtLeast(0.dp))
                .size(16.dp)
                .shadow(3.dp, CircleShape)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
        )
    }
}

@Composable
private fun ActionButton(
    label: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick) { icon() }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Spinning warm vinyl: groove rings, soft sheen, cover label, tonearm.
 *
 * Glow treatment (what makes the spin read as real):
 * - a soft warm halo behind the disc, tinted by the cover accent
 *   (Palette warm tint, amber fallback), fading to transparent;
 * - a stationary light overlay above the disc — a cream wedge/sheen
 *   and rim light that do NOT rotate, while the grooves and label
 *   spin underneath, like a fixed light source over a real record;
 * - the glow dims while paused and is full while playing.
 *
 * All of it is plain Canvas gradients (no blur), and the existing
 * rotation animation is untouched.
 */
@Composable
private fun VinylRecord(
    song: Song,
    isPlaying: Boolean,
    accent: Color,
    bassPulse: Float = 0f,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "vinylSpin")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "vinylRotation"
    )
    val spin = if (isPlaying) rotation else 0f

    // Glow is full while playing, dimmer while paused, and breathes
    // very gently with the real bass level while music plays.
    val glowBase by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.45f,
        animationSpec = tween(durationMillis = 600),
        label = "vinylGlow"
    )
    val glow = glowBase * (0.85f + 0.30f * bassPulse.coerceIn(0f, 1f))

    // Tonearm swings onto the record while playing, rests aside when paused.
    val armAngle by animateFloatAsState(
        targetValue = if (isPlaying) 24f else 6f,
        animationSpec = tween(durationMillis = 700),
        label = "tonearm"
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        // Warm halo behind the disc: the cover accent radiating out
        // and fading to transparent, with a tighter amber core.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.55f * glow),
                        accent.copy(alpha = 0.22f * glow),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        NadaAmber.copy(alpha = 0.28f * glow),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius * 0.62f
                ),
                radius = radius * 0.62f,
                center = center
            )
        }

        // The disc itself (rotates). Slightly smaller than the box so
        // the halo has room to breathe around it.
        Box(
            modifier = Modifier
                .fillMaxSize(0.88f)
                .rotate(spin)
                .shadow(18.dp, CircleShape)
                .clip(CircleShape)
                .background(Color(0xFF120B06))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f
                val center = Offset(size.width / 2f, size.height / 2f)
                // Vinyl body: warm near-black with a soft sweep sheen.
                drawCircle(color = Color(0xFF17100B), radius = radius, center = center)
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color(0x00FFFFFF),
                            Color(0x33F5E9D3),
                            Color(0x00FFFFFF),
                            Color(0x22E8A33D),
                            Color(0x00FFFFFF)
                        ),
                        center = center
                    ),
                    startAngle = -40f,
                    sweepAngle = 360f,
                    useCenter = true,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2f, radius * 2f)
                )
                // Groove rings.
                var r = radius * 0.96f
                var ring = 0
                while (r > radius * 0.42f) {
                    drawCircle(
                        color = if (ring % 4 == 0) Color(0xFF3A2A1B) else Color(0xFF241811),
                        radius = r,
                        center = center,
                        style = Stroke(width = 2.2f)
                    )
                    r -= radius * 0.045f
                    ring++
                }
                // Golden rim.
                drawCircle(
                    color = NadaGold.copy(alpha = 0.65f),
                    radius = radius * 0.995f,
                    center = center,
                    style = Stroke(width = 3f)
                )
            }
            // Center label: the album cover.
            Box(
                modifier = Modifier
                    .fillMaxSize(0.38f)
                    .align(Alignment.Center)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(listOf(accent, NadaBurntOrange))
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (song.coverUri != null) {
                    AsyncImage(
                        model = song.coverUri,
                        contentDescription = "Cover of ${song.album}",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        Icons.Filled.Album,
                        contentDescription = null,
                        tint = NadaCream,
                        modifier = Modifier.size(44.dp)
                    )
                }
                // Spindle hole.
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF120B06))
                )
            }
        }

        // Stationary light over the spinning disc: a fixed cream wedge
        // and sheen (light source stays put while grooves and label
        // rotate underneath), plus rim light on the disc edge. This
        // layer deliberately does NOT rotate with the record.
        Canvas(
            modifier = Modifier
                .fillMaxSize(0.88f)
                .clip(CircleShape)
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f
            // Light wedge across the grooves.
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xFFF5E9D3).copy(alpha = 0.16f * glow),
                        Color.Transparent,
                        Color(0xFFF5E9D3).copy(alpha = 0.07f * glow),
                        Color.Transparent
                    ),
                    center = center
                ),
                startAngle = -150f,
                sweepAngle = 360f,
                useCenter = true,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2f, radius * 2f)
            )
            // Soft sheen from the top-left.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFF5E9D3).copy(alpha = 0.20f * glow),
                        Color.Transparent
                    ),
                    center = Offset(center.x - radius * 0.35f, center.y - radius * 0.42f),
                    radius = radius * 1.05f
                ),
                radius = radius,
                center = center
            )
            // Rim light: bright arc top-left, faint warm arc bottom-right.
            drawArc(
                color = Color(0xFFF5E9D3).copy(alpha = 0.50f * glow),
                startAngle = 185f,
                sweepAngle = 80f,
                useCenter = false,
                topLeft = Offset(center.x - radius * 0.995f, center.y - radius * 0.995f),
                size = Size(radius * 1.99f, radius * 1.99f),
                style = Stroke(width = 3f, cap = StrokeCap.Round)
            )
            drawArc(
                color = accent.copy(alpha = 0.30f * glow),
                startAngle = 5f,
                sweepAngle = 80f,
                useCenter = false,
                topLeft = Offset(center.x - radius * 0.995f, center.y - radius * 0.995f),
                size = Size(radius * 1.99f, radius * 1.99f),
                style = Stroke(width = 3f, cap = StrokeCap.Round)
            )
        }

        // Decorative tonearm (top right), drawn above the disc.
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-6).dp, y = 4.dp)
                .size(120.dp)
                .rotate(armAngle)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val pivot = Offset(size.width * 0.82f, size.height * 0.16f)
                val needle = Offset(size.width * 0.30f, size.height * 0.78f)
                // Arm tube.
                drawLine(
                    color = Color(0xFFC9A227),
                    start = pivot,
                    end = needle,
                    strokeWidth = 9f,
                    cap = StrokeCap.Round
                )
                // Headshell.
                drawLine(
                    color = Color(0xFF3A2A1B),
                    start = needle,
                    end = Offset(needle.x - 14f, needle.y + 16f),
                    strokeWidth = 14f,
                    cap = StrokeCap.Round
                )
                // Pivot base.
                drawCircle(color = Color(0xFF2A1D13), radius = 20f, center = pivot)
                drawCircle(
                    color = NadaGold,
                    radius = 20f,
                    center = pivot,
                    style = Stroke(width = 3f)
                )
                drawCircle(color = NadaGold, radius = 6f, center = pivot)
            }
        }
    }
}

/** Large square cover alternative to the vinyl. */
@Composable
private fun SquareCover(
    song: Song,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .shadow(18.dp, RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(accent, NadaBurntOrange, Color(0xFF3A2412)))),
        contentAlignment = Alignment.Center
    ) {
        if (song.coverUri != null) {
            AsyncImage(
                model = song.coverUri,
                contentDescription = "Cover of ${song.album}",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Filled.Album,
                    contentDescription = null,
                    tint = NadaCream,
                    modifier = Modifier.size(72.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = NadaCream,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
    }
}

/**
 * Real visualizer bars: heights come from [VisualizerTap], which
 * FFT-analyzes the PCM signal ExoPlayer is actually playing, so the
 * bars move with the rhythm of the music. Each bar carries a small
 * peak-hold dot that falls back slowly. If the audio tap has not
 * produced samples (e.g. an unsupported encoding), the bars fall
 * back to the gentle idle animation. No microphone permission is
 * involved either way.
 */
@Composable
private fun AnimatedBars(
    isPlaying: Boolean,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val barCount = VisualizerTap.BAND_COUNT
    val bands by VisualizerTap.bands.collectAsState()
    val tapActive by VisualizerTap.active.collectAsState()
    val heights = remember {
        mutableStateListOf<Float>().apply { repeat(barCount) { add(0.12f) } }
    }
    val peaks = remember {
        mutableStateListOf<Float>().apply { repeat(barCount) { add(0.12f) } }
    }

    LaunchedEffect(isPlaying, tapActive) {
        while (true) {
            val liveBands = bands
            for (i in 0 until barCount) {
                val target = when {
                    !isPlaying -> 0.12f
                    tapActive -> 0.10f + 0.90f * liveBands.getOrElse(i) { 0f }
                    else -> 0.15f + Random.nextFloat() * 0.85f
                }
                val current = heights[i]
                val rate = if (target > current) 0.65f else 0.30f
                val next = current + (target - current) * rate
                heights[i] = next
                peaks[i] = if (next >= peaks[i]) next
                else maxOf(next, peaks[i] - 0.010f)
            }
            delay(33L)
        }
    }

    val barColor = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier) {
        if (size.width <= 0f) return@Canvas
        val slot = size.width / barCount
        val barWidth = slot * 0.55f
        heights.forEachIndexed { index, fraction ->
            val h = (size.height * fraction).coerceAtLeast(4f)
            val x = slot * index + (slot - barWidth) / 2f
            val isAccentBar = abs(index - barCount / 2) < 4
            val color = if (isAccentBar) accent else barColor.copy(alpha = 0.75f)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, size.height - h),
                size = Size(barWidth, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f)
            )
            // Peak-hold dot floating at the recent maximum.
            val peakH = (size.height * peaks[index]).coerceAtLeast(4f)
            if (peakH > h + 2f) {
                drawCircle(
                    color = color.copy(alpha = 0.9f),
                    radius = barWidth * 0.30f,
                    center = Offset(x + barWidth / 2f, size.height - peakH)
                )
            }
        }
    }
}
