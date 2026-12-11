package com.tapetelo.nada.ui.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateBottomPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tapetelo.nada.eq.AudioEffectsManager
import com.tapetelo.nada.lyrics.LrcLine
import com.tapetelo.nada.lyrics.LrcParser
import com.tapetelo.nada.ui.components.SongCover
import com.tapetelo.nada.util.formatDuration
import com.tapetelo.nada.viewmodel.PlayerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NadaSheet(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        // Cap the sheet below the full screen height and make the content
        // area scrollable, so tall content (e.g. the Equalizer) is never
        // cut off at the bottom edge: the header stays fixed while the
        // controls below scroll, and the last control can always be
        // scrolled fully into view above the navigation bar.
        val maxSheetHeight = (LocalConfiguration.current.screenHeightDp * 0.92f).dp
        val navBarBottomPadding =
            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close")
                }
            }
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
            ) {
                content()
                Spacer(Modifier.height(24.dp + navBarBottomPadding))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Queue
// ---------------------------------------------------------------------------

@Composable
fun QueueSheet(
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit
) {
    val queue by viewModel.queue.collectAsState()
    val playback by viewModel.playbackState.collectAsState()

    NadaSheet(title = "Queue", onDismiss = onDismiss) {
        if (queue.isEmpty()) {
            Text(
                text = "The queue is empty. Play a song and it will show up here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                itemsIndexed(queue, key = { index, song -> "${song.id}-$index" }) { index, song ->
                    val isActive = index == playback.currentIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isActive)
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                else Color.Transparent
                            )
                            .clickable { viewModel.jumpToQueueIndex(index) }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(30.dp),
                            textAlign = TextAlign.Center
                        )
                        SongCover(song = song, modifier = Modifier.size(46.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isActive) MaterialTheme.colorScheme.primary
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
                        } else {
                            Text(
                                text = formatDuration(song.durationMs),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Lyrics
// ---------------------------------------------------------------------------

@Composable
fun LyricsSheet(
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit
) {
    val song by viewModel.currentSong.collectAsState()
    val playback by viewModel.playbackState.collectAsState()
    var lines by remember { mutableStateOf<List<LrcLine>?>(null) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(song?.id) {
        loaded = false
        lines = song?.let { LrcParser.loadForSong(it) }
        loaded = true
    }

    NadaSheet(title = "Lyrics", onDismiss = onDismiss) {
        when {
            song == null -> Text(
                text = "Nothing is playing.",
                style = MaterialTheme.typography.bodyMedium
            )
            !loaded -> Text(
                text = "Looking for lyrics…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            lines.isNullOrEmpty() -> Column {
                Text(
                    text = "Lyrics not found for \"${song!!.title}\".",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Place an .lrc file with the same name next to the music file (for example song.mp3 and song.lrc), then reopen this sheet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            else -> {
                val lyricLines = lines!!
                val activeIndex = LrcParser.activeIndex(lyricLines, playback.positionMs)
                val listState = rememberLazyListState()
                LaunchedEffect(activeIndex) {
                    if (activeIndex >= 0) {
                        listState.animateScrollToItem(
                            (activeIndex - 2).coerceAtLeast(0)
                        )
                    }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(lyricLines, key = { index, line -> "${line.timeMs}-$index" }) { index, line ->
                        val isActive = index == activeIndex
                        Text(
                            text = line.text,
                            style = if (isActive)
                                MaterialTheme.typography.titleLarge
                            else MaterialTheme.typography.bodyLarge,
                            color = if (isActive) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.seekTo(line.timeMs) }
                                .padding(vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Equalizer
// ---------------------------------------------------------------------------

/**
 * Equalizer screen.
 *
 * This UI only reads/writes [AudioEffectsManager] state — it does not
 * own the audio effects and never releases them. Closing this sheet
 * therefore leaves the EQ running exactly as configured, and every
 * change is persisted by the manager immediately.
 */
@Composable
fun EqualizerSheet(onDismiss: () -> Unit) {
    val eqState by AudioEffectsManager.state.collectAsState()
    val available by AudioEffectsManager.available.collectAsState()
    val bands by AudioEffectsManager.bands.collectAsState()
    val presetNames by AudioEffectsManager.presetNames.collectAsState()
    val bandRange by AudioEffectsManager.bandLevelRange.collectAsState()
    val bassAvailable by AudioEffectsManager.bassAvailable.collectAsState()
    val virtualizerAvailable by AudioEffectsManager.virtualizerAvailable.collectAsState()

    NadaSheet(title = "Equalizer", onDismiss = onDismiss) {
        if (!available) {
            Text(
                text = "The equalizer is not available right now. Start playing a song, then try again — some devices also do not support audio effects. Your saved EQ settings are kept and will apply automatically once playback starts.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@NadaSheet
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Equalizer enabled", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Settings are saved automatically",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = eqState.enabled,
                onCheckedChange = { AudioEffectsManager.setEnabled(it) }
            )
        }

        if (!eqState.enabled) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = "The equalizer is off. Turn it on to adjust presets, bands, bass boost, and virtualizer.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@NadaSheet
        }

        Spacer(Modifier.height(16.dp))

        if (presetNames.isNotEmpty()) {
            Text(
                text = "Presets",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(8.dp))
            // Presets in a single horizontally scrollable row (like v1.0.0),
            // which keeps the sheet compact; the selected chip is scrolled
            // into view automatically.
            val presetListState = rememberLazyListState()
            LaunchedEffect(eqState.presetIndex) {
                val selected = eqState.presetIndex
                if (selected in presetNames.indices) {
                    presetListState.animateScrollToItem(selected)
                }
            }
            LazyRow(
                state = presetListState,
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(presetNames, key = { index, name -> "$index-$name" }) { index, name ->
                    FilterChip(
                        selected = eqState.presetIndex == index,
                        onClick = { AudioEffectsManager.usePreset(index) },
                        label = { Text(name) }
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        bands.forEach { band ->
            val storedLevel = eqState.bandLevels.getOrElse(band.index.toInt()) {
                band.levelMilliBel.toInt()
            }
            var level by remember(band.index, storedLevel) {
                mutableFloatStateOf(storedLevel.toFloat())
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatFrequency(band.centerFreqHz),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.width(64.dp)
                )
                Slider(
                    value = level,
                    onValueChange = { level = it },
                    onValueChangeFinished = {
                        AudioEffectsManager.setBandLevel(band.index.toInt(), level.toInt())
                    },
                    valueRange = bandRange.first.toFloat()..bandRange.last.toFloat(),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${(level / 100f).toInt()} dB",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.width(48.dp),
                    textAlign = TextAlign.End
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        if (bassAvailable) {
            var bassStrength by remember(eqState.bassStrength) {
                mutableFloatStateOf(eqState.bassStrength.toFloat())
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Bass boost", style = MaterialTheme.typography.titleMedium)
                Switch(
                    checked = eqState.bassEnabled,
                    onCheckedChange = {
                        AudioEffectsManager.setBassBoost(it, bassStrength.toInt())
                    }
                )
            }
            if (eqState.bassEnabled) {
                Slider(
                    value = bassStrength,
                    onValueChange = { bassStrength = it },
                    onValueChangeFinished = {
                        AudioEffectsManager.setBassBoost(true, bassStrength.toInt())
                    },
                    valueRange = 0f..1000f
                )
            }
        }

        if (virtualizerAvailable) {
            var virtualizerStrength by remember(eqState.virtualizerStrength) {
                mutableFloatStateOf(eqState.virtualizerStrength.toFloat())
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Virtualizer", style = MaterialTheme.typography.titleMedium)
                Switch(
                    checked = eqState.virtualizerEnabled,
                    onCheckedChange = {
                        AudioEffectsManager.setVirtualizer(it, virtualizerStrength.toInt())
                    }
                )
            }
            if (eqState.virtualizerEnabled) {
                Slider(
                    value = virtualizerStrength,
                    onValueChange = { virtualizerStrength = it },
                    onValueChangeFinished = {
                        AudioEffectsManager.setVirtualizer(true, virtualizerStrength.toInt())
                    },
                    valueRange = 0f..1000f
                )
            }
        }
    }
}

private fun formatFrequency(hz: Int): String =
    if (hz >= 1000) "${hz / 1000} kHz" else "$hz Hz"

// ---------------------------------------------------------------------------
// Playback speed
// ---------------------------------------------------------------------------

@Composable
fun SpeedSheet(
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit
) {
    val playback by viewModel.playbackState.collectAsState()
    var speed by remember(playback.playbackSpeed) {
        mutableFloatStateOf(playback.playbackSpeed)
    }
    val presets = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

    NadaSheet(title = "Playback speed", onDismiss = onDismiss) {
        Text(
            text = "Current speed: ${"%.2f".format(speed)}x",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.take(3).forEach { preset ->
                FilterChip(
                    selected = speed == preset,
                    onClick = {
                        speed = preset
                        viewModel.setPlaybackSpeed(preset)
                    },
                    label = { Text("${preset}x") }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.drop(3).forEach { preset ->
                FilterChip(
                    selected = speed == preset,
                    onClick = {
                        speed = preset
                        viewModel.setPlaybackSpeed(preset)
                    },
                    label = { Text("${preset}x") }
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Slider(
            value = speed,
            onValueChange = { speed = it },
            onValueChangeFinished = { viewModel.setPlaybackSpeed(speed) },
            valueRange = 0.5f..2.0f,
            steps = 14
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("0.5x", style = MaterialTheme.typography.bodySmall)
            Text("2.0x", style = MaterialTheme.typography.bodySmall)
        }
    }
}

// ---------------------------------------------------------------------------
// Sleep timer
// ---------------------------------------------------------------------------

@Composable
fun SleepTimerSheet(
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit
) {
    val remaining by viewModel.sleepTimerRemainingSec.collectAsState()
    val options = listOf(5, 10, 15, 30, 45, 60)

    NadaSheet(title = "Sleep timer", onDismiss = onDismiss) {
        if (remaining != null) {
            val mins = (remaining!! / 60L).toInt()
            val secs = (remaining!! % 60L).toInt()
            Text(
                text = "Music will pause in ${"%d:%02d".format(mins, secs)}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(12.dp))
            TextButton(
                onClick = {
                    viewModel.cancelSleepTimer()
                    onDismiss()
                }
            ) {
                Text("Cancel timer")
            }
            Spacer(Modifier.height(8.dp))
        } else {
            Text(
                text = "Pause playback after:",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.take(3).forEach { minutes ->
                FilterChip(
                    selected = false,
                    onClick = {
                        viewModel.startSleepTimer(minutes)
                        onDismiss()
                    },
                    label = { Text("$minutes min") }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.drop(3).forEach { minutes ->
                FilterChip(
                    selected = false,
                    onClick = {
                        viewModel.startSleepTimer(minutes)
                        onDismiss()
                    },
                    label = { Text("$minutes min") }
                )
            }
        }
    }
}
