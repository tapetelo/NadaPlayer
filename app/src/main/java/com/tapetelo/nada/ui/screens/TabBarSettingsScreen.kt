package com.tapetelo.nada.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.tapetelo.nada.ui.NadaTab
import kotlinx.coroutines.delay
import kotlin.math.abs

/** Maximum tabs that fit in the bottom bar. */
const val MAX_BOTTOM_BAR_TABS = 5

/** Minimum tabs that must stay in the bottom bar. */
const val MIN_BOTTOM_BAR_TABS = 2

/**
 * Tab bar customization screen (Settings → Tab bar).
 *
 * Changes are staged locally: nothing is saved until Save is tapped,
 * and Cancel discards them. Tabs in the bar can be reordered by
 * dragging the handle, hidden with "−", and shown again with "+"
 * from the Available chips (2–5 tabs).
 *
 * Reordering is built on keyed [LazyColumn] items with
 * `Modifier.animateItem()`: the dragged row follows the finger with
 * an opaque, elevated surface while the rows it displaces glide to
 * their new slots instead of jumping or overlapping. Slot labels are
 * always derived from the single staged list, so they can never
 * duplicate mid-drag.
 */
@Composable
fun TabBarSettingsScreen(
    initialTabs: List<NadaTab>,
    onSave: (List<NadaTab>) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val staged = remember {
        mutableStateListOf<NadaTab>().apply { addAll(initialTabs) }
    }
    var draggingTab by remember { mutableStateOf<NadaTab?>(null) }
    var isSettling by remember { mutableStateOf(false) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    // Follows the finger instantly while dragging, then springs the
    // released row the rest of the way into its slot.
    val animatedDragOffset by animateFloatAsState(
        targetValue = if (isSettling) 0f else dragOffset,
        animationSpec = if (isSettling) {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            )
        } else {
            snap()
        },
        finishedListener = {
            if (isSettling) {
                isSettling = false
                draggingTab = null
                dragOffset = 0f
            }
        },
        label = "tabDragOffset"
    )

    // Safety net: never leave the screen stuck in the settling state.
    LaunchedEffect(isSettling) {
        if (isSettling) {
            delay(800)
            if (isSettling) {
                isSettling = false
                draggingTab = null
                dragOffset = 0f
            }
        }
    }

    val rowHeight = 72.dp
    val rowHeightPx = with(LocalDensity.current) { rowHeight.toPx() }
    val haptics = LocalHapticFeedback.current

    val available = NadaTab.entries.filter { it !in staged }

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
                text = "Tab bar",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            userScrollEnabled = draggingTab == null
        ) {
            item(key = "header") {
                Column(Modifier.animateItem()) {
                    Text(
                        text = "Five fit at the bottom of every screen. " +
                            "Drag to reorder. Tap − to hide, + to show.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "IN YOUR BAR",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${staged.size}/$MAX_BOTTOM_BAR_TABS",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }

            itemsIndexed(
                staged,
                key = { _, tab -> "bar-${tab.name}" }
            ) { index, tab ->
                val isDragging = tab == draggingTab
                TabBarRow(
                    tab = tab,
                    slot = index + 1,
                    isDragging = isDragging,
                    isFirst = index == 0,
                    isLast = index == staged.lastIndex,
                    dragOffset = if (isDragging) animatedDragOffset else 0f,
                    canHide = staged.size > MIN_BOTTOM_BAR_TABS,
                    rowHeight = rowHeight,
                    onHide = { staged.remove(tab) },
                    onDragStart = {
                        if (draggingTab == null) {
                            draggingTab = tab
                            isSettling = false
                            dragOffset = 0f
                        }
                    },
                    onDrag = { amount ->
                        if (draggingTab == tab && !isSettling) {
                            dragOffset += amount
                            // Keep the row within the list bounds.
                            val startIndex = staged.indexOf(tab)
                            dragOffset = dragOffset.coerceIn(
                                -startIndex * rowHeightPx,
                                (staged.lastIndex - startIndex) * rowHeightPx
                            )
                            var swapped = false
                            while (true) {
                                val currentIndex = staged.indexOf(tab)
                                if (dragOffset > rowHeightPx / 2f &&
                                    currentIndex < staged.lastIndex
                                ) {
                                    staged.removeAt(currentIndex)
                                    staged.add(currentIndex + 1, tab)
                                    dragOffset -= rowHeightPx
                                    swapped = true
                                } else if (dragOffset < -rowHeightPx / 2f &&
                                    currentIndex > 0
                                ) {
                                    staged.removeAt(currentIndex)
                                    staged.add(currentIndex - 1, tab)
                                    dragOffset += rowHeightPx
                                    swapped = true
                                } else {
                                    break
                                }
                            }
                            if (swapped) {
                                haptics.performHapticFeedback(
                                    HapticFeedbackType.TextHandleMove
                                )
                            }
                        }
                    },
                    onDragEnd = {
                        if (draggingTab == tab && !isSettling) {
                            if (abs(dragOffset) < 1f) {
                                draggingTab = null
                                dragOffset = 0f
                            } else {
                                isSettling = true
                            }
                        }
                    },
                    modifier = Modifier.animateItem(
                        // The dragged row is positioned by the finger
                        // (graphicsLayer translation), so it must not
                        // also run a placement animation — that double
                        // movement is what made rows overlap. Every
                        // other row glides to its new slot.
                        placementSpec = if (isDragging) {
                            null
                        } else {
                            spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        }
                    )
                )
            }

            item(key = "available-header") {
                Column(Modifier.animateItem()) {
                    Spacer(Modifier.height(24.dp))
                    Text(
                        text = "AVAILABLE",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }

            if (available.isEmpty()) {
                item(key = "available-empty") {
                    Text(
                        text = "Every tab is already in your bar.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.animateItem()
                    )
                }
            } else {
                itemsIndexed(
                    available.chunked(2),
                    key = { _, row -> "avail-" + row.joinToString("-") { it.name } }
                ) { _, rowTabs ->
                    Row(
                        modifier = Modifier
                            .animateItem()
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowTabs.forEach { tab ->
                            AvailableTabChip(
                                tab = tab,
                                canShow = staged.size < MAX_BOTTOM_BAR_TABS,
                                onShow = { staged.add(tab) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowTabs.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp),
                shape = RoundedCornerShape(28.dp)
            ) {
                Text("Cancel")
            }
            Button(
                onClick = { onSave(staged.toList()) },
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp),
                shape = RoundedCornerShape(28.dp)
            ) {
                Text("Save")
            }
        }
    }
}

/** One row in "IN YOUR BAR": icon, name, slot label, drag handle, hide button. */
@Composable
private fun TabBarRow(
    tab: NadaTab,
    slot: Int,
    isDragging: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    dragOffset: Float,
    canHide: Boolean,
    rowHeight: Dp,
    onHide: () -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Rows together form one rounded card; the dragged row lifts out
    // as its own opaque, elevated card above the others.
    val shape = when {
        isDragging -> RoundedCornerShape(16.dp)
        isFirst && isLast -> RoundedCornerShape(24.dp)
        isFirst -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        isLast -> RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
        else -> RoundedCornerShape(0.dp)
    }
    val backgroundColor = if (isDragging) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surface
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(rowHeight)
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer {
                translationY = dragOffset
                shadowElevation = if (isDragging) 12.dp.toPx() else 0f
                scaleX = if (isDragging) 1.02f else 1f
                scaleY = if (isDragging) 1.02f else 1f
                this.shape = shape
                clip = true
            }
            .background(backgroundColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Slot %02d".format(slot),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .pointerInput(tab) {
                        detectVerticalDragGestures(
                            onDragStart = { onDragStart() },
                            onDragEnd = { onDragEnd() },
                            onDragCancel = { onDragEnd() },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                onDrag(dragAmount)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.DragHandle,
                    contentDescription = "Drag to reorder ${tab.label}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (canHide) MaterialTheme.colorScheme.surfaceVariant
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    )
                    .clickable(enabled = canHide) { onHide() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Remove,
                    contentDescription = "Hide ${tab.label}",
                    tint = if (canHide) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        if (!isLast && !isDragging) {
            HorizontalDivider(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }
    }
}

/** Dashed chip in "AVAILABLE" with a "+" button to show the tab. */
@Composable
private fun AvailableTabChip(
    tab: NadaTab,
    canShow: Boolean,
    onShow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = MaterialTheme.colorScheme.outline
    Row(
        modifier = modifier
            .height(56.dp)
            .drawBehind {
                val stroke = Stroke(
                    width = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(
                        floatArrayOf(10f, 7f), 0f
                    )
                )
                drawRoundRect(
                    color = borderColor,
                    style = stroke,
                    cornerRadius = CornerRadius(size.height / 2f)
                )
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = tab.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = tab.label,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(
                    if (canShow) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant
                )
                .clickable(enabled = canShow) { onShow() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = "Show ${tab.label}",
                tint = if (canShow) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
