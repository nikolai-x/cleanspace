package com.cleanspace.app.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleanspace.app.ui.CleanSpaceUiState
import com.cleanspace.app.ui.Formatters
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.DecisionState
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.model.SuggestedItem
import com.cleanspace.core.ports.ShrinkTarget
import com.cleanspace.core.rules.DateAndSourceRules
import com.cleanspace.platform.analyzer.AndroidAnalyzer

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun CardListScreen(
    card: CleanupCard,
    showSkippedOnly: Boolean,
    state: CleanSpaceUiState,
    analyzer: AndroidAnalyzer,
    onBack: () -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAll: (Collection<String>) -> Unit,
    onSetDecision: (MediaItem, DecisionState) -> Unit,
    onClearDecision: (String) -> Unit,
    onShrinkVideo: (MediaItem, ShrinkTarget) -> Unit,
    onOpenSetGroup: (CleanupCard, String) -> Unit
) {
    var sortByDate by remember { mutableStateOf(card == CleanupCard.SCREENSHOTS) }
    var swipeMode by remember { mutableStateOf(false) }
    var protectDialogItem by remember { mutableStateOf<MediaItem?>(null) }
    var fullScreenItem by remember { mutableStateOf<MediaItem?>(null) }
    var shrinkDialogItem by remember { mutableStateOf<MediaItem?>(null) }

    val snap = state.snapshot
    val rawItems: List<SuggestedItem> = remember(snap, card, showSkippedOnly) {
        if (showSkippedOnly) {
            val skipped = snap?.skippedItemIds.orEmpty()
            skipped.mapNotNull { state.allItemsById[it] }.map {
                SuggestedItem(it, card, chips = listOf("Skipped"))
            }
        } else {
            when (card) {
                CleanupCard.LARGE_VIDEOS -> snap?.largeVideos.orEmpty()
                CleanupCard.NOT_FROM_CAMERA -> snap?.notFromCameraItems.orEmpty()
                CleanupCard.SCREENSHOTS -> snap?.screenshotItems.orEmpty()
                CleanupCard.PROBABLY_NOT_KEEPERS -> snap?.probablyNotKeeperItems.orEmpty()
                CleanupCard.FILES -> snap?.fileItems.orEmpty()
                else -> emptyList()
            }
        }
    }

    val sortedItems = remember(rawItems, sortByDate) {
        if (sortByDate) rawItems.sortedBy { DateAndSourceRules.effectiveDateMillis(it.item) }
        else rawItems.sortedByDescending { it.item.sizeBytes }
    }

    val summary = snap?.cardSummaries?.firstOrNull { it.card == card }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (showSkippedOnly) "Skipped items" else card.title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    FilterChip(
                        selected = sortByDate,
                        onClick = { sortByDate = !sortByDate },
                        label = { Text(if (sortByDate) "Date" else "Size") }
                    )
                    Spacer(Modifier.width(4.dp))
                    IconButton(onClick = { swipeMode = !swipeMode }) {
                        Icon(
                            Icons.Default.Swipe,
                            contentDescription = "Swipe mode",
                            tint = if (swipeMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Shrink progress banner
            state.shrinkProgress?.let { sp ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Shrinking ${sp.displayName} (${(sp.progress * 100).toInt()}%)", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(progress = { sp.progress }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            // Warning banner (e.g. WhatsApp/Telegram)
            summary?.warningBanner?.let { warn ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(
                        warn,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            if (sortedItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Nothing left to review here.", style = MaterialTheme.typography.bodyLarge)
                }
            } else if (swipeMode) {
                SwipeReviewPane(
                    items = sortedItems,
                    onRemove = { item -> onToggleSelect(item.id) },
                    onKeep = { item -> onSetDecision(item, DecisionState.KEEP) },
                    onSkip = { item -> onSetDecision(item, DecisionState.SKIPPED) },
                    onUndo = { item ->
                        onClearDecision(item.id)
                        if (item.id in state.selectedForRemoval) onToggleSelect(item.id)
                    }
                )
            } else {
                val grouped = remember(sortedItems) {
                    sortedItems.groupBy { it.subGroup.ifBlank { "All items" } }
                }

                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Video takes section at top of Large Videos card
                    if (card == CleanupCard.LARGE_VIDEOS && !snap?.videoTakeGroups.isNullOrEmpty()) {
                        item {
                            Text("Multiple takes (compare side by side)", style = MaterialTheme.typography.titleMedium)
                        }
                        items(snap!!.videoTakeGroups, key = { it.id }) { takeGroup ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(onClick = { onOpenSetGroup(CleanupCard.LARGE_VIDEOS, takeGroup.id) })
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(takeGroup.title, style = MaterialTheme.typography.titleSmall)
                                        Text(takeGroup.subtitle, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text(Formatters.formatBytes(takeGroup.totalReclaimableBytes), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    grouped.forEach { (groupName, groupItems) ->
                        item(key = "hdr_$groupName") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "$groupName (${groupItems.size})",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    TextButton(onClick = { onSelectAll(groupItems.map { it.item.id }) }) {
                                        Text("Select all")
                                    }
                                }
                                // Quick 1-tap action for WhatsApp Sent items with "Original in Camera"
                                val waOriginals = groupItems.filter { "Original in Camera" in it.chips }
                                if (waOriginals.isNotEmpty()) {
                                    val bytes = waOriginals.sumOf { it.item.sizeBytes }
                                    OutlinedButton(
                                        onClick = { onSelectAll(waOriginals.map { it.item.id }) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Select all with Original in Camera (${waOriginals.size} · ${Formatters.formatBytes(bytes)})")
                                    }
                                }
                            }
                        }

                        items(groupItems, key = { it.item.id }) { suggested ->
                            val item = suggested.item
                            val isSelected = item.id in state.selectedForRemoval
                            SuggestedItemCard(
                                suggested = suggested,
                                isSelected = isSelected,
                                analyzer = analyzer,
                                showShrinkAction = card == CleanupCard.LARGE_VIDEOS && item.type == MediaType.VIDEO,
                                onToggleSelect = { onToggleSelect(item.id) },
                                onLongPress = { protectDialogItem = item },
                                onTapPreview = { fullScreenItem = item },
                                onShrink = { shrinkDialogItem = item }
                            )
                        }
                    }

                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
    }

    // Long-press "Protect forever" dialog
    protectDialogItem?.let { item ->
        AlertDialog(
            onDismissRequest = { protectDialogItem = null },
            icon = { Icon(Icons.Default.Lock, contentDescription = null) },
            title = { Text("Protect forever?") },
            text = { Text("${item.displayName} will never be suggested for cleanup again.") },
            confirmButton = {
                Button(onClick = {
                    onSetDecision(item, DecisionState.PROTECTED)
                    protectDialogItem = null
                }) {
                    Text("Protect forever")
                }
            },
            dismissButton = {
                TextButton(onClick = { protectDialogItem = null }) { Text("Cancel") }
            }
        )
    }

    // Full-screen preview dialog
    fullScreenItem?.let { item ->
        AlertDialog(
            onDismissRequest = { fullScreenItem = null },
            title = { Text(item.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (item.type != MediaType.FILE) {
                        AsyncImage(
                            model = Uri.parse(item.uri),
                            contentDescription = item.displayName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    }
                    Text("${Formatters.formatBytes(item.sizeBytes)} · ${Formatters.formatShortDate(DateAndSourceRules.effectiveDateMillis(item))}")
                    Text(item.folderPath, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(onClick = { fullScreenItem = null }) { Text("Close") }
            }
        )
    }

    // Video Shrink quality picker dialog (1080p / 720p / 480p)
    shrinkDialogItem?.let { video ->
        val minDim = minOf(video.width, video.height)
        val defaultTarget = if (minDim in 1..1080) ShrinkTarget.P720 else ShrinkTarget.P1080
        var chosen by remember(video.id) { mutableStateOf(defaultTarget) }

        AlertDialog(
            onDismissRequest = { shrinkDialogItem = null },
            title = { Text("Shrink video") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "${video.displayName} (${Formatters.formatBytes(video.sizeBytes)})",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    ShrinkTarget.entries.forEach { target ->
                        val isRec = target == defaultTarget
                        FilterChip(
                            selected = chosen == target,
                            onClick = { chosen = target },
                            label = {
                                Text(
                                    buildString {
                                        append(target.label)
                                        if (isRec) append(" (Recommended)")
                                        append(" — ${target.note}")
                                    }
                                )
                            }
                        )
                    }
                    Text(
                        "Note: The original stays untouched until the new video is verified to play and saves at least 15%. Google Photos treats a shrunk video as a new file.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onShrinkVideo(video, chosen)
                    shrinkDialogItem = null
                }) {
                    Text("Shrink to ${chosen.label}")
                }
            },
            dismissButton = {
                TextButton(onClick = { shrinkDialogItem = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun SuggestedItemCard(
    suggested: SuggestedItem,
    isSelected: Boolean,
    analyzer: AndroidAnalyzer,
    showShrinkAction: Boolean,
    onToggleSelect: () -> Unit,
    onLongPress: () -> Unit,
    onTapPreview: () -> Unit,
    onShrink: () -> Unit
) {
    val item = suggested.item
    Card(
        colors = if (isSelected) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f))
        } else CardDefaults.cardColors(),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onToggleSelect,
                onLongClick = onLongPress
            )
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (item.type == MediaType.VIDEO) {
                VideoFilmstripPreview(item = item, analyzer = analyzer, onClick = onTapPreview)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (item.type == MediaType.PHOTO) {
                    AsyncImage(
                        model = Uri.parse(item.uri),
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .combinedClickable(onClick = onTapPreview, onLongClick = onLongPress)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(item.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                    Text(
                        buildString {
                            append(Formatters.formatBytes(item.sizeBytes))
                            if (item.durationMillis > 0L) append(" · ${Formatters.formatDuration(item.durationMillis)}")
                            append(" · ${Formatters.formatShortDate(DateAndSourceRules.effectiveDateMillis(item))}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        suggested.chips.forEach { chip ->
                            AssistChip(
                                onClick = {},
                                label = { Text(chip, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
            }
            if (showShrinkAction) {
                OutlinedButton(onClick = onShrink, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Compress, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Shrink video (1080p / 720p / 480p)")
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoFilmstripPreview(
    item: MediaItem,
    analyzer: AndroidAnalyzer,
    onClick: () -> Unit
) {
    var frames by remember(item.id) { mutableStateOf<List<Bitmap>>(emptyList()) }
    LaunchedEffect(item.id) {
        frames = analyzer.extractFilmstripFrames(item, count = 4)
    }
    if (frames.isNotEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .clip(RoundedCornerShape(8.dp))
                .combinedClickable(onClick = onClick),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            frames.forEach { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwipeReviewPane(
    items: List<SuggestedItem>,
    onRemove: (MediaItem) -> Unit,
    onKeep: (MediaItem) -> Unit,
    onSkip: (MediaItem) -> Unit,
    onUndo: (MediaItem) -> Unit
) {
    var index by remember { mutableIntStateOf(0) }
    val history = remember { mutableStateListOf<MediaItem>() }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }

    val current = items.getOrNull(index)
    if (current == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                Text("Swipe review complete!", style = MaterialTheme.typography.titleMedium)
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${index + 1} / ${items.size}", style = MaterialTheme.typography.labelLarge)
            TextButton(
                enabled = history.isNotEmpty(),
                onClick = {
                    val last = history.removeAt(history.lastIndex)
                    onUndo(last)
                    index = (index - 1).coerceAtLeast(0)
                }
            ) {
                Icon(Icons.Default.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Undo last swipe")
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(vertical = 12.dp)
                .pointerInput(current.item.id) {
                    detectDragGestures(
                        onDragEnd = {
                            when {
                                dragX < -120f -> {
                                    history.add(current.item)
                                    onRemove(current.item)
                                    index++
                                }
                                dragX > 120f -> {
                                    history.add(current.item)
                                    onKeep(current.item)
                                    index++
                                }
                                dragY < -120f -> {
                                    history.add(current.item)
                                    onSkip(current.item)
                                    index++
                                }
                            }
                            dragX = 0f
                            dragY = 0f
                        },
                        onDrag = { _, dragAmount ->
                            dragX += dragAmount.x
                            dragY += dragAmount.y
                        }
                    )
                }
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = Uri.parse(current.item.uri),
                        contentDescription = current.item.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Text(
                    "${current.item.displayName} · ${Formatters.formatBytes(current.item.sizeBytes)}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    current.chips.forEach { chip ->
                        AssistChip(onClick = {}, label = { Text(chip) })
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            OutlinedButton(onClick = {
                history.add(current.item)
                onRemove(current.item)
                index++
            }) { Text("← Remove") }

            TextButton(onClick = {
                history.add(current.item)
                onSkip(current.item)
                index++
            }) { Text("↑ Skip") }

            Button(onClick = {
                history.add(current.item)
                onKeep(current.item)
                index++
            }) { Text("Keep →") }
        }
    }
}
