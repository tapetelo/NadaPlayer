package com.tapetelo.nada.ui.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.Button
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.tapetelo.nada.eq.AudioEffectsManager
import com.tapetelo.nada.eq.EqBand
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
    val surfaceColor = MaterialTheme.colorScheme.surface
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = surfaceColor
    ) {
        // The sheet lives in its own dialog window, which does not
        // inherit the activity's transparent bars or icon appearance —
        // left alone, the navigation bar turns bright white with dark
        // icons under a dark sheet. Match the dialog window's bars to
        // the sheet surface so the bottom edge is seamless in both
        // themes (dark brown + light icons, cream + dark icons).
        val view = LocalView.current
        SideEffect {
            var parent = view.parent
            var dialogWindow: android.view.Window? = null
            while (parent != null) {
                if (parent is DialogWindowProvider) {
                    dialogWindow = parent.window
                    break
                }
                parent = (parent as? android.view.View)?.parent
            }
            dialogWindow?.let { window ->
                @Suppress("DEPRECATION")
                window.navigationBarColor = surfaceColor.toArgb()
                val lightBars = surfaceColor.luminance() > 0.5f
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightNavigationBars = lightBars
                    isAppearanceLightStatusBars = lightBars
                }
            }
        }
        // Cap the sheet below the full screen height and make the content
        // area scrollable, so tall content (e.g. the Equalizer) is never
        // cut off at the bottom edge: the header stays fixed while the
        // controls below scroll, and the last control can always be
        // scrolled fully into view above the navigation bar.
        val maxSheetHeight = (LocalConfiguration.current.screenHeightDp * 0.92f).dp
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
                // A little breathing room plus the navigation-bar
                // inset, inside the scrollable area so the last
                // control clears the bar without leaving a thick
                // empty strip along the sheet's bottom edge.
                Spacer(Modifier.navigationBarsPadding().height(12.dp))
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

        // Bands standing upright like a classic equalizer: one slim
        // vertical slider column per band, frequency below, level on top.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            bands.forEach { band ->
                EqBandColumn(
                    band = band,
                    storedLevel = eqState.bandLevels.getOrElse(band.index.toInt()) {
                        band.levelMilliBel.toInt()
                    },
                    range = bandRange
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
                SlimHorizontalSlider(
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
                SlimHorizontalSlider(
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

private fun formatFrequencyShort(hz: Int): String = when {
    hz >= 10000 -> "${hz / 1000}k"
    hz >= 1000 -> {
        val k = hz / 1000f
        if (k % 1f == 0f) "${k.toInt()}k" else "${"%.1f".format(k)}k"
    }
    else -> "$hz"
}

/**
 * One upright equalizer band: dB value on top, a slim vertical
 * progress-bar style slider in the middle, frequency below.
 */
@Composable
private fun EqBandColumn(band: EqBand, storedLevel: Int, range: IntRange) {
    var level by remember(band.index, storedLevel) {
        mutableFloatStateOf(storedLevel.toFloat())
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(52.dp)
    ) {
        Text(
            text = "${(level / 100f).toInt()}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "dB",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        VerticalSlimSlider(
            value = level,
            onValueChange = { level = it },
            onValueChangeFinished = {
                AudioEffectsManager.setBandLevel(band.index.toInt(), level.toInt())
            },
            valueRange = range.first.toFloat()..range.last.toFloat()
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = formatFrequencyShort(band.centerFreqHz),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "Hz",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Slim vertical slider: a 4 dp rounded-end track with a round 16 dp
 * thumb, matching the Now Playing seek bar. The amber fill runs all
 * the way from the bottom of the track up to the thumb — the same
 * filled-line look as the horizontal Virtualizer/Bass sliders — with
 * a small tick marking the center (0 dB). The touch area is a
 * comfortable 44 dp wide and 180 dp tall; tap or drag.
 */
@Composable
private fun VerticalSlimSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val centerFraction =
        ((0f - valueRange.start) / span).coerceIn(0f, 1f)

    fun fractionAt(y: Float, heightPx: Int): Float =
        (1f - y / heightPx.toFloat()).coerceIn(0f, 1f)

    fun emit(f: Float) =
        onValueChange(valueRange.start + f * span)

    BoxWithConstraints(
        modifier = modifier
            .width(44.dp)
            .height(180.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    emit(fractionAt(offset.y, size.height))
                    onValueChangeFinished()
                }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        emit(fractionAt(offset.y, size.height))
                    },
                    onDragEnd = { onValueChangeFinished() },
                    onDragCancel = { onValueChangeFinished() },
                    onVerticalDrag = { change, _ ->
                        change.consume()
                        emit(fractionAt(change.position.y, size.height))
                    }
                )
            },
        contentAlignment = Alignment.TopCenter
    ) {
        val trackHeight = maxHeight
        // Inactive track with rounded ends.
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(trackHeight)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
        // Amber fill from the bottom of the track up to the thumb,
        // like the horizontal Virtualizer slider's filled line.
        val fillTop = trackHeight * (1f - fraction)
        val fillHeight = trackHeight * fraction
        Box(
            modifier = Modifier
                .offset(y = fillTop)
                .width(4.dp)
                .height(fillHeight.coerceAtLeast(4.dp))
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.primary)
        )
        // Center (0 dB) tick.
        Box(
            modifier = Modifier
                .offset(y = trackHeight * (1f - centerFraction) - 1.dp)
                .width(14.dp)
                .height(2.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                )
        )
        // Round thumb.
        Box(
            modifier = Modifier
                .offset(
                    y = (trackHeight * (1f - fraction) - 8.dp)
                        .coerceIn(0.dp, trackHeight - 16.dp)
                )
                .size(16.dp)
                .shadow(3.dp, CircleShape)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
        )
    }
}

/**
 * Slim horizontal slider in the same progress-bar style (4 dp rounded
 * track, round 16 dp thumb), used for Bass boost and Virtualizer.
 */
@Composable
private fun SlimHorizontalSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    fun emit(f: Float) =
        onValueChange(valueRange.start + f.coerceIn(0f, 1f) * span)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    emit(offset.x / size.width.toFloat())
                    onValueChangeFinished()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        emit(offset.x / size.width.toFloat())
                    },
                    onDragEnd = { onValueChangeFinished() },
                    onDragCancel = { onValueChangeFinished() },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        emit(change.position.x / size.width.toFloat())
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
        Box(
            modifier = Modifier
                .width(maxWidth * fraction)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.primary)
        )
        Box(
            modifier = Modifier
                .offset(
                    x = (maxWidth * fraction - 8.dp)
                        .coerceIn(0.dp, maxWidth - 16.dp)
                )
                .size(16.dp)
                .shadow(3.dp, CircleShape)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
        )
    }
}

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

        Spacer(Modifier.height(20.dp))
        Text(
            text = "Custom",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.height(4.dp))

        // Manual duration: stepper plus a slim rounded slider, 1-180 min.
        var customMinutes by rememberSaveable { mutableFloatStateOf(30f) }
        val customValue = customMinutes.toInt().coerceIn(1, 180)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(
                onClick = {
                    customMinutes = (customValue - 1).coerceAtLeast(1).toFloat()
                }
            ) {
                Text("−", style = MaterialTheme.typography.headlineSmall)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "$customValue",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (customValue == 1) "minute" else "minutes",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(
                onClick = {
                    customMinutes = (customValue + 1).coerceAtMost(180).toFloat()
                }
            ) {
                Text("+", style = MaterialTheme.typography.headlineSmall)
            }
        }
        SlimHorizontalSlider(
            value = customMinutes,
            onValueChange = { customMinutes = it },
            onValueChangeFinished = {},
            valueRange = 1f..180f
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("1 min", style = MaterialTheme.typography.bodySmall)
            Text("180 min", style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                viewModel.startSleepTimer(customValue)
                onDismiss()
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Set timer")
        }
    }
}
