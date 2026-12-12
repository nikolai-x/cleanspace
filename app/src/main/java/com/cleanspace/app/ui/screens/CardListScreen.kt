package com.cleanspace.app.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleanspace.app.ui.CleanSpaceUiState
import com.cleanspace.app.ui.Formatters
import com.cleanspace.app.ui.components.CleanCard
import com.cleanspace.app.ui.components.CompactTag
import com.cleanspace.app.ui.components.EmptyStateView
import com.cleanspace.app.ui.components.LiveAnalysisBanner
import com.cleanspace.app.ui.components.cardDependsOnDeepAnalysis
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.DecisionState
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.model.SuggestedItem
import com.cleanspace.core.ports.ShrinkTarget
import com.cleanspace.core.rules.DateAndSourceRules
import com.cleanspace.platform.analyzer.AndroidAnalyzer
import kotlin.math.abs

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
    onDeselectAll: (Collection<String>) -> Unit,
    onSetDecision: (MediaItem, DecisionState) -> Unit,
    onClearDecision: (String) -> Unit,
    onShrinkVideo: (MediaItem, ShrinkTarget) -> Unit,
    onOpenSetGroup: (CleanupCard, String) -> Unit
) {
    val supportsPhotoGrid = card == CleanupCard.SCREENSHOTS ||
        card == CleanupCard.NOT_FROM_CAMERA ||
        card == CleanupCard.PROBABLY_NOT_KEEPERS
    var sortByDate by remember { mutableStateOf(card == CleanupCard.SCREENSHOTS) }
    var gridMode by remember { mutableStateOf(supportsPhotoGrid && !showSkippedOnly) }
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

    val totalBytes = remember(sortedItems) { sortedItems.sumOf { it.item.sizeBytes } }
    val summary = snap?.cardSummaries?.firstOrNull { it.card == card }
    val ext = CleanSpaceTheme.extended

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Column {
                        Text(
                            if (showSkippedOnly) "Skipped items" else card.title,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (sortedItems.isNotEmpty()) {
                            Text(
                                "${sortedItems.size} items · ${Formatters.formatBytes(totalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (sortedItems.isNotEmpty()) {
                        FilterChip(
                            selected = sortByDate,
                            onClick = { sortByDate = !sortByDate },
                            label = { Text(if (sortByDate) "Oldest" else "Largest") }
                        )
                        if (supportsPhotoGrid && !swipeMode) {
                            IconButton(onClick = { gridMode = !gridMode }) {
                                Icon(
                                    imageVector = if (gridMode) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
                                    contentDescription = if (gridMode) "List view" else "Grid view"
                                )
                            }
                        }
                        IconButton(onClick = { swipeMode = !swipeMode }) {
                            Icon(
                                Icons.Outlined.Swipe,
                                contentDescription = "Swipe review",
                                tint = if (swipeMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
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
                CleanCard(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Shrinking ${sp.displayName} · ${(sp.progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge
                        )
                        LinearProgressIndicator(
                            progress = { sp.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                    }
                }
            }

            // Warning banner (e.g. WhatsApp/Telegram)
            summary?.warningBanner?.let { warn ->
                CleanCard(
                    containerColor = ext.warningContainer.copy(alpha = 0.55f),
                    borderColor = ext.warning.copy(alpha = 0.35f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(
                        warn,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (state.isAnalyzing && cardDependsOnDeepAnalysis(card)) {
                LiveAnalysisBanner(
                    isScanning = false,
                    analyzedCount = state.analyzedMediaCount,
                    totalMediaCount = state.totalMediaCount,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            if (sortedItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyStateView(
                        icon = Icons.Outlined.AutoAwesome,
                        title = if (state.isAnalyzing && cardDependsOnDeepAnalysis(card)) {
                            "Still analyzing your library"
                        } else {
                            "Nothing to clean here"
                        },
                        subtitle = if (state.isAnalyzing && cardDependsOnDeepAnalysis(card)) {
                            "Suggestions will appear automatically as CleanSpace finishes checking your photos."
                        } else {
                            "All items in this category have been reviewed or none were found."
                        }
                    )
                }
            } else if (swipeMode) {
                SwipeReviewPane(
                    sessionKey = "${card.name}_${showSkippedOnly}_$sortByDate",
                    initialItems = sortedItems,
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
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Video takes section at top of Large Videos card
                    if (card == CleanupCard.LARGE_VIDEOS && !snap?.videoTakeGroups.isNullOrEmpty()) {
                        item(key = "takes_hdr") {
                            Text(
                                "Multiple takes (compare side by side)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        items(snap!!.videoTakeGroups, key = { it.id }) { takeGroup ->
                            CleanCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .combinedClickable(onClick = { onOpenSetGroup(CleanupCard.LARGE_VIDEOS, takeGroup.id) })
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(takeGroup.title, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            takeGroup.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            Formatters.formatBytes(takeGroup.totalReclaimableBytes),
                                            fontWeight = FontWeight.Bold
                                        )
                                        Icon(
                                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    grouped.forEach { (groupName, groupItems) ->
                        val groupIds = groupItems.map { it.item.id }
                        val allSelected = groupIds.all { it in state.selectedForRemoval }
                        val groupBytes = groupItems.sumOf { it.item.sizeBytes }

                        item(key = "hdr_$groupName") {
                            Column(
                                modifier = Modifier.padding(top = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = groupName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${groupItems.size} items · ${Formatters.formatBytes(groupBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            if (allSelected) onDeselectAll(groupIds) else onSelectAll(groupIds)
                                        }
                                    ) {
                                        Text(if (allSelected) "Deselect" else "Select all")
                                    }
                                }

                                val waOriginals = groupItems.filter { "Original in Camera" in it.chips }
                                if (waOriginals.isNotEmpty()) {
                                    val bytes = waOriginals.sumOf { it.item.sizeBytes }
                                    OutlinedButton(
                                        onClick = { onSelectAll(waOriginals.map { it.item.id }) },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Select all with Original in Camera (${waOriginals.size} · ${Formatters.formatBytes(bytes)})")
                                    }
                                }
                            }
                        }

                        if (gridMode) {
                            val rows = groupItems.chunked(3)
                            items(rows, key = { row -> "grid_${groupName}_${row.first().item.id}" }) { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowItems.forEach { suggested ->
                                        val item = suggested.item
                                        val isSelected = item.id in state.selectedForRemoval
                                        PhotoGridTile(
                                            suggested = suggested,
                                            isSelected = isSelected,
                                            modifier = Modifier.weight(1f),
                                            onToggleSelect = { onToggleSelect(item.id) },
                                            onLongPress = { protectDialogItem = item },
                                            onTapPreview = { fullScreenItem = item }
                                        )
                                    }
                                    repeat((3 - rowItems.size).coerceAtLeast(0)) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        } else {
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
                    }

                    item { Spacer(Modifier.height(92.dp)) }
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
        val isSelected = item.id in state.selectedForRemoval
        AlertDialog(
            onDismissRequest = { fullScreenItem = null },
            title = { Text(item.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (item.type != MediaType.FILE) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(300.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0E1412)),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = Uri.parse(item.uri),
                                contentDescription = item.displayName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Text(
                        "${Formatters.formatBytes(item.sizeBytes)} · ${Formatters.formatShortDate(DateAndSourceRules.effectiveDateMillis(item))}",
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        item.folderPath,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onToggleSelect(item.id)
                    fullScreenItem = null
                }) {
                    Text(if (isSelected) "Unselect" else "Select for trash")
                }
            },
            dismissButton = {
                TextButton(onClick = { fullScreenItem = null }) { Text("Close") }
            }
        )
    }

    // Video Shrink quality picker dialog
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
                                        if (isRec) append(" · Recommended")
                                        append(" (${target.note})")
                                    }
                                )
                            }
                        )
                    }
                    Text(
                        "The original stays safe until the shrunk video is verified to play and saves at least 15%.",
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoGridTile(
    suggested: SuggestedItem,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onToggleSelect: () -> Unit,
    onLongPress: () -> Unit,
    onTapPreview: () -> Unit
) {
    val item = suggested.item
    val ext = CleanSpaceTheme.extended

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(
                if (isSelected) {
                    Modifier.border(2.5.dp, ext.danger, RoundedCornerShape(14.dp))
                } else {
                    Modifier.border(1.dp, ext.cardBorder, RoundedCornerShape(14.dp))
                }
            )
            .combinedClickable(
                onClick = onToggleSelect,
                onLongClick = onLongPress
            )
    ) {
        AsyncImage(
            model = Uri.parse(item.uri),
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (item.type == MediaType.VIDEO && item.durationMillis > 0L) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.Center)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        Icons.Outlined.Videocam,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        Formatters.formatDuration(item.durationMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }

        // Bottom readability scrim with size & first tag
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                    )
                )
                .padding(horizontal = 6.dp, vertical = 5.dp)
        ) {
            Column {
                Text(
                    text = Formatters.formatBytes(item.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                suggested.chips.firstOrNull()?.let { chip ->
                    Text(
                        text = chip,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Preview zoom button top-left
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f))
                .combinedClickable(onClick = onTapPreview, onLongClick = onLongPress),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Outlined.ZoomIn,
                contentDescription = "Preview",
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
        }

        // Selection circle top-right
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(if (isSelected) ext.danger else Color.Black.copy(alpha = 0.35f))
                .border(1.5.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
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
    val ext = CleanSpaceTheme.extended

    CleanCard(
        containerColor = if (isSelected) {
            ext.dangerContainer.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        borderColor = if (isSelected) ext.danger.copy(alpha = 0.6f) else ext.cardBorder,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(
                onClick = onToggleSelect,
                onLongClick = onLongPress
            )
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (item.type == MediaType.VIDEO) {
                VideoFilmstripPreview(item = item, analyzer = analyzer, onClick = onTapPreview)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (item.type) {
                    MediaType.PHOTO -> AsyncImage(
                        model = Uri.parse(item.uri),
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .combinedClickable(onClick = onTapPreview, onLongClick = onLongPress)
                    )
                    MediaType.FILE -> Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ext.slateContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.InsertDriveFile, contentDescription = null, tint = ext.slate)
                    }
                    MediaType.VIDEO -> Unit
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        item.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        buildString {
                            append(Formatters.formatBytes(item.sizeBytes))
                            if (item.durationMillis > 0L) append(" · ${Formatters.formatDuration(item.durationMillis)}")
                            append(" · ${Formatters.formatShortDate(DateAndSourceRules.effectiveDateMillis(item))}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (suggested.chips.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            suggested.chips.forEach { chip ->
                                CompactTag(text = chip)
                            }
                        }
                    }
                }
                Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
            }
            if (showShrinkAction) {
                OutlinedButton(
                    onClick = onShrink,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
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
                .height(74.dp)
                .clip(RoundedCornerShape(12.dp))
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
    sessionKey: String,
    initialItems: List<SuggestedItem>,
    onRemove: (MediaItem) -> Unit,
    onKeep: (MediaItem) -> Unit,
    onSkip: (MediaItem) -> Unit,
    onUndo: (MediaItem) -> Unit
) {
    val ext = CleanSpaceTheme.extended
    // Freeze the queue for this swipe session so reactive DB updates (KEEP/SKIP) never skip the next photo
    val items = remember(sessionKey) { initialItems }
    var index by remember(sessionKey) { mutableIntStateOf(0) }
    val history = remember(sessionKey) { mutableStateListOf<MediaItem>() }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }

    val current = items.getOrNull(index)
    if (current == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyStateView(
                icon = Icons.Default.CheckCircle,
                title = "Swipe review complete",
                subtitle = "You reviewed all ${items.size} items in this category."
            )
        }
        return
    }

    val swipeStamp = when {
        dragX < -60f -> Triple("REMOVE", ext.danger, (abs(dragX) / 160f).coerceIn(0f, 1f))
        dragX > 60f -> Triple("KEEP", ext.success, (abs(dragX) / 160f).coerceIn(0f, 1f))
        dragY < -60f -> Triple("SKIP", ext.warning, (abs(dragY) / 160f).coerceIn(0f, 1f))
        else -> null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CompactTag(
                text = "${index + 1} of ${items.size}",
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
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
                Text("Undo")
            }
        }

        CleanCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(vertical = 8.dp)
                .graphicsLayer {
                    translationX = dragX * 0.45f
                    translationY = dragY * 0.25f
                    rotationZ = (dragX / 35f).coerceIn(-10f, 10f)
                }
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
                        onDragCancel = {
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0E1412)),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = Uri.parse(current.item.uri),
                        contentDescription = current.item.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (swipeStamp != null) {
                        val (label, color, alpha) = swipeStamp
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = color.copy(alpha = 0.2f * alpha),
                            border = BorderStroke(2.dp, color.copy(alpha = alpha)),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = color.copy(alpha = alpha),
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
                Text(
                    "${current.item.displayName} · ${Formatters.formatBytes(current.item.sizeBytes)}",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    current.chips.forEach { chip -> CompactTag(text = chip) }
                }
            }
        }

        // Tactile circular action controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledTonalIconButton(
                    onClick = {
                        history.add(current.item)
                        onRemove(current.item)
                        index++
                    },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = ext.dangerContainer,
                        contentColor = ext.danger
                    ),
                    modifier = Modifier.size(60.dp)
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove", modifier = Modifier.size(26.dp))
                }
                Text("Remove", style = MaterialTheme.typography.labelSmall, color = ext.danger)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledTonalIconButton(
                    onClick = {
                        history.add(current.item)
                        onSkip(current.item)
                        index++
                    },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Skip", modifier = Modifier.size(22.dp))
                }
                Text("Skip", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledTonalIconButton(
                    onClick = {
                        history.add(current.item)
                        onKeep(current.item)
                        index++
                    },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = ext.successContainer,
                        contentColor = ext.success
                    ),
                    modifier = Modifier.size(60.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = "Keep", modifier = Modifier.size(26.dp))
                }
                Text("Keep", style = MaterialTheme.typography.labelSmall, color = ext.success)
            }
        }
    }
}
