package com.tapetelo.nada.ui.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tapetelo.nada.PlaybackService
import com.tapetelo.nada.eq.EqBand
import com.tapetelo.nada.eq.EqualizerController
import com.tapetelo.nada.lyrics.LrcLine
import com.tapetelo.nada.lyrics.LrcParser
import com.tapetelo.nada.ui.components.SongCover
import com.tapetelo.nada.ui.theme.NadaAmber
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close")
                }
            }
            Spacer(Modifier.height(8.dp))
            content()
            Spacer(Modifier.height(24.dp))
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
            LazyColumn(modifier = Modifier.height(420.dp)) {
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
                                color = if (isActive) NadaAmber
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
                                tint = NadaAmber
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
                    modifier = Modifier.height(420.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(lyricLines, key = { index, line -> "${line.timeMs}-$index" }) { index, line ->
                        val isActive = index == activeIndex
                        Text(
                            text = line.text,
                            style = if (isActive)
                                MaterialTheme.typography.titleLarge
                            else MaterialTheme.typography.bodyLarge,
                            fontFamily = FontFamily.Serif,
                            color = if (isActive) NadaAmber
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

@Composable
fun EqualizerSheet(onDismiss: () -> Unit) {
    val audioSessionId by PlaybackService.audioSessionId.collectAsState()
    val controller = remember { EqualizerController() }
    var bands by remember { mutableStateOf<List<EqBand>>(emptyList()) }
    var available by remember { mutableStateOf(false) }
    var bassEnabled by remember { mutableStateOf(false) }
    var bassStrength by remember { mutableFloatStateOf(500f) }
    var virtualizerEnabled by remember { mutableStateOf(false) }
    var virtualizerStrength by remember { mutableFloatStateOf(500f) }

    LaunchedEffect(audioSessionId) {
        controller.attach(audioSessionId)
        available = controller.isAvailable
        bands = controller.bands()
    }
    DisposableEffect(Unit) {
        onDispose { controller.release() }
    }

    NadaSheet(title = "Equalizer", onDismiss = onDismiss) {
        if (!available) {
            Text(
                text = "The equalizer is not available right now. Start playing a song, then try again — some devices also do not support audio effects.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@NadaSheet
        }

        if (controller.presetNames.isNotEmpty()) {
            Text(
                text = "Presets",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                controller.presetNames.take(4).forEachIndexed { index, name ->
                    FilterChip(
                        selected = controller.currentPreset.toInt() == index,
                        onClick = {
                            controller.usePreset(index.toShort())
                            bands = controller.bands()
                        },
                        label = { Text(name) }
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        bands.forEach { band ->
            var level by remember(band.index, band.levelMilliBel) {
                mutableFloatStateOf(band.levelMilliBel.toFloat())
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
                        controller.setBandLevel(band.index, level.toInt().toShort())
                    },
                    valueRange = controller.bandLevelRange.first.toFloat()..
                        controller.bandLevelRange.last.toFloat(),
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

        if (controller.bassBoostAvailable) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Bass boost", style = MaterialTheme.typography.titleMedium)
                Switch(
                    checked = bassEnabled,
                    onCheckedChange = {
                        bassEnabled = it
                        controller.setBassBoost(it, bassStrength.toInt().toShort())
                    }
                )
            }
            if (bassEnabled) {
                Slider(
                    value = bassStrength,
                    onValueChange = { bassStrength = it },
                    onValueChangeFinished = {
                        controller.setBassBoost(true, bassStrength.toInt().toShort())
                    },
                    valueRange = 0f..1000f
                )
            }
        }

        if (controller.virtualizerAvailable) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Virtualizer", style = MaterialTheme.typography.titleMedium)
                Switch(
                    checked = virtualizerEnabled,
                    onCheckedChange = {
                        virtualizerEnabled = it
                        controller.setVirtualizer(it, virtualizerStrength.toInt().toShort())
                    }
                )
            }
            if (virtualizerEnabled) {
                Slider(
                    value = virtualizerStrength,
                    onValueChange = { virtualizerStrength = it },
                    onValueChangeFinished = {
                        controller.setVirtualizer(true, virtualizerStrength.toInt().toShort())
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
                color = NadaAmber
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
