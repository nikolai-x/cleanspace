package com.cleanspace.app.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BurstMode
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleanspace.app.ui.CleanSpaceUiState
import com.cleanspace.app.ui.CompressionJobStatus
import com.cleanspace.app.ui.Formatters
import com.cleanspace.app.ui.components.CleanCard
import com.cleanspace.app.ui.components.CompactTag
import com.cleanspace.app.ui.components.CompressionQueueBanner
import com.cleanspace.app.ui.components.EmptyStateView
import com.cleanspace.app.ui.components.MediaPreviewDialog
import com.cleanspace.app.ui.components.ShrinkVideoDialog
import com.cleanspace.app.ui.components.calmFilterChipBorder
import com.cleanspace.app.ui.components.calmFilterChipColors
import com.cleanspace.app.ui.components.calmTopAppBarColors
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.GroupKind
import com.cleanspace.core.model.GroupMember
import com.cleanspace.core.model.ItemGroup
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.ports.ShrinkTarget
import com.cleanspace.core.rules.VideoCompressionEstimator
import com.cleanspace.core.safety.SafetyEngine

private data class MonthSuggestion(
    val item: MediaItem,
    val chips: List<String>
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MonthViewScreen(
    monthKey: String,
    state: CleanSpaceUiState,
    onBack: () -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAll: (Collection<String>) -> Unit,
    onDeselectAll: (Collection<String>) -> Unit,
    onKeepAllMoment: (List<String>) -> Unit,
    onOpenMomentAsSet: (ItemGroup) -> Unit,
    onShrinkVideo: (MediaItem, ShrinkTarget) -> Unit,
    onShrinkVideosBatch: (List<MediaItem>, ShrinkTarget?) -> Unit,
    onOpenCompressions: () -> Unit,
    onMarkMonthDone: (String) -> Unit
) {
    val snap = state.snapshot
    val month = snap?.monthSummaries?.firstOrNull { it.key == monthKey }
    var showAll by remember { mutableStateOf(false) }
    var mediaFilter by remember { mutableStateOf<MediaType?>(null) }
    var largeOnly by remember { mutableStateOf(false) }
    var previewItem by remember { mutableStateOf<MediaItem?>(null) }
    var shrinkDialogItem by remember { mutableStateOf<MediaItem?>(null) }
    val ext = CleanSpaceTheme.extended

    val monthItemIds = remember(month) {
        month?.moments?.flatMap { it.itemIds }?.toSet().orEmpty()
    }
    val suggestedById = remember(snap, monthItemIds) {
        val chipMap = LinkedHashMap<String, MutableSet<String>>()
        fun add(id: String, chips: Collection<String>) {
            if (id in monthItemIds) {
                chipMap.getOrPut(id) { LinkedHashSet() }.addAll(chips)
            }
        }
        snap?.exactDuplicateGroups?.forEach { g ->
            g.members.filter { !it.suggestedKeep }.forEach { add(it.itemId, it.chips.ifEmpty { listOf("Exact copy") }) }
        }
        snap?.largeVideos?.forEach { add(it.item.id, it.chips) }
        snap?.notFromCameraItems?.forEach { add(it.item.id, it.chips) }
        snap?.screenshotItems?.forEach { add(it.item.id, it.chips) }
        snap?.probablyNotKeeperItems?.forEach { add(it.item.id, it.chips) }
        snap?.similarSetGroups?.forEach { g ->
            g.members.filter { !it.suggestedKeep }.forEach { add(it.itemId, it.chips.ifEmpty { listOf("Similar shot") }) }
        }
        chipMap
    }

    val monthSuggestions = remember(suggestedById, state.allItemsById, mediaFilter, largeOnly) {
        val mb20 = 20L * 1024L * 1024L
        suggestedById.mapNotNull { (id, chips) ->
            val item = state.allItemsById[id] ?: return@mapNotNull null
            if (mediaFilter != null && item.type != mediaFilter) return@mapNotNull null
            if (largeOnly && item.sizeBytes < mb20) return@mapNotNull null
            MonthSuggestion(item = item, chips = chips.toList())
        }.sortedByDescending { it.item.sizeBytes }
    }

    // 0 = Suggested items, 1 = Moments & sets
    var activeTab by remember(monthKey) {
        mutableIntStateOf(if (suggestedById.isNotEmpty()) 0 else 1)
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = calmTopAppBarColors(),
                title = {
                    Column {
                        Text(month?.label ?: monthKey, style = MaterialTheme.typography.titleLarge)
                        if (month != null) {
                            Text(
                                "${month.unreviewedItems} left · ${Formatters.formatBytes(month.unreviewedBytes)}",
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
                    if (activeTab == 1) {
                        FilterChip(
                            selected = showAll,
                            onClick = { showAll = !showAll },
                            label = { Text(if (showAll) "All" else "Unreviewed") }
                        )
                    } else if (month != null && !month.isDone) {
                        TextButton(onClick = { onMarkMonthDone(month.key) }) {
                            Text("Mark done")
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (month == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Month not found.")
            }
            return@Scaffold
        }

        val visibleMoments = remember(month.moments, state.allItemsById, state.decisions, showAll, mediaFilter, largeOnly) {
            month.moments.filter { moment ->
                moment.itemIds.any { id ->
                    val item = state.allItemsById[id] ?: return@any false
                    val typeOk = mediaFilter == null || item.type == mediaFilter
                    val sizeOk = !largeOnly || item.sizeBytes >= 20L * 1024L * 1024L
                    val revOk = showAll || SafetyEngine.isEligibleForSuggestion(item, state.decisions[id])
                    typeOk && sizeOk && revOk
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Segmented 2-tab switcher: Suggested vs Moments & sets
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MonthTabPill(
                        label = "Suggested (${monthSuggestions.size})",
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        modifier = Modifier.weight(1f)
                    )
                    MonthTabPill(
                        label = "Moments & sets (${visibleMoments.size})",
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Shared media filters
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = mediaFilter == null && !largeOnly,
                    onClick = { mediaFilter = null; largeOnly = false },
                    colors = calmFilterChipColors(),
                    border = calmFilterChipBorder(mediaFilter == null && !largeOnly),
                    label = { Text("All") }
                )
                FilterChip(
                    selected = mediaFilter == MediaType.VIDEO,
                    onClick = { mediaFilter = if (mediaFilter == MediaType.VIDEO) null else MediaType.VIDEO },
                    colors = calmFilterChipColors(),
                    border = calmFilterChipBorder(mediaFilter == MediaType.VIDEO),
                    label = { Text("Videos") }
                )
                FilterChip(
                    selected = mediaFilter == MediaType.PHOTO,
                    onClick = { mediaFilter = if (mediaFilter == MediaType.PHOTO) null else MediaType.PHOTO },
                    colors = calmFilterChipColors(),
                    border = calmFilterChipBorder(mediaFilter == MediaType.PHOTO),
                    label = { Text("Photos") }
                )
                FilterChip(
                    selected = largeOnly,
                    onClick = { largeOnly = !largeOnly },
                    colors = calmFilterChipColors(),
                    border = calmFilterChipBorder(largeOnly),
                    label = { Text("> 20 MB") }
                )
            }

            // Live compression queue banner if compressing
            if (state.isCompressingOrQueued) {
                val activeJob = state.activeCompressionJob
                CompressionQueueBanner(
                    activeName = activeJob?.let { "${it.item.displayName} (${it.targetLabel})" },
                    activeProgress = activeJob?.progress ?: 0f,
                    queuedCount = state.queuedCompressionJobs.size,
                    completedCount = state.compressedHistory.size,
                    totalReductionText = Formatters.formatBytes(state.totalCompressionReductionBytes),
                    onOpenQueue = onOpenCompressions,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            // Compress-instead-of-trash bar whenever 1+ videos in this month are selected
            val selectedMonthVideos = remember(monthItemIds, state.selectedForRemoval, state.allItemsById) {
                state.selectedForRemoval
                    .filter { it in monthItemIds }
                    .mapNotNull { state.allItemsById[it] }
                    .filter { it.type == MediaType.VIDEO }
            }
            if (selectedMonthVideos.isNotEmpty()) {
                val estSummary = remember(selectedMonthVideos) {
                    VideoCompressionEstimator.estimateLibrarySavings(selectedMonthVideos)
                }
                val label = if (estSummary.totalEstimatedSavedBytes > 0L) {
                    "Compress ${selectedMonthVideos.size} selected video${if (selectedMonthVideos.size == 1) "" else "s"} instead · Save ~${Formatters.formatBytes(estSummary.totalEstimatedSavedBytes)}"
                } else {
                    "Compress ${selectedMonthVideos.size} selected video${if (selectedMonthVideos.size == 1) "" else "s"} instead"
                }
                OutlinedButton(
                    onClick = {
                        onShrinkVideosBatch(selectedMonthVideos, null)
                        onDeselectAll(selectedMonthVideos.map { it.id })
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.Compress, contentDescription = null, tint = ext.success, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(label, textAlign = TextAlign.Center)
                }
            }

            if (activeTab == 0) {
                // Tab 0: Suggested items in this month
                if (monthSuggestions.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyStateView(
                            icon = Icons.Outlined.AutoAwesome,
                            title = "No suggested items here",
                            subtitle = if (mediaFilter != null || largeOnly) {
                                "Try clearing your filter, or switch to Moments & sets to browse everything in ${month.label}."
                            } else {
                                "No clutter flagged in ${month.label}. Switch to Moments & sets to browse all photos and videos."
                            },
                            action = {
                                OutlinedButton(onClick = { activeTab = 1 }, shape = RoundedCornerShape(12.dp)) {
                                    Text("View Moments & sets")
                                }
                            }
                        )
                    }
                } else {
                    val totalSuggestedBytes = remember(monthSuggestions) {
                        monthSuggestions.sumOf { it.item.sizeBytes }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item(key = "suggested_summary") {
                            CleanCard(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${monthSuggestions.size} suggested · ${Formatters.formatBytes(totalSuggestedBytes)}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "Duplicates, large videos, WhatsApp, screenshots & blur — largest first",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Button(
                                        onClick = { onSelectAll(monthSuggestions.map { it.item.id }) },
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Text("Select all")
                                    }
                                }
                            }
                        }

                        items(monthSuggestions, key = { "sug_${it.item.id}" }) { sug ->
                            val isSelected = sug.item.id in state.selectedForRemoval
                            CleanCard(
                                containerColor = if (isSelected) ext.dangerContainer.copy(alpha = 0.42f) else MaterialTheme.colorScheme.surfaceContainerLow,
                                borderColor = if (isSelected) ext.danger.copy(alpha = 0.6f) else ext.cardBorder,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onToggleSelect(sug.item.id) }
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(62.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                .clickable { previewItem = sug.item },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            AsyncImage(
                                                model = Uri.parse(sug.item.uri),
                                                contentDescription = sug.item.displayName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            if (sug.item.type == MediaType.VIDEO) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .background(Color.Black.copy(alpha = 0.65f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        Icons.Default.PlayArrow,
                                                        contentDescription = "Watch video",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(sug.item.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                buildString {
                                                    append(Formatters.formatBytes(sug.item.sizeBytes))
                                                    if (sug.item.durationMillis > 0L) append(" · ${Formatters.formatDuration(sug.item.durationMillis)}")
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                sug.chips.take(3).forEach { chip -> CompactTag(text = chip) }
                                            }
                                        }
                                        Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect(sug.item.id) })
                                    }

                                    if (sug.item.type == MediaType.VIDEO) {
                                        val quickEst = remember(sug.item.id) {
                                            VideoCompressionEstimator.estimate(
                                                sug.item,
                                                VideoCompressionEstimator.recommendedTarget(sug.item)
                                            )
                                        }
                                        val activeJob = state.compressionJobForItem(sug.item.id)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { previewItem = sug.item },
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(17.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Watch")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    if (activeJob != null) onOpenCompressions()
                                                    else shrinkDialogItem = sug.item
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                modifier = Modifier.weight(1.25f)
                                            ) {
                                                Icon(
                                                    Icons.Default.Compress,
                                                    contentDescription = null,
                                                    tint = if (activeJob != null) ext.purple else ext.success,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = when (activeJob?.status) {
                                                        CompressionJobStatus.RUNNING -> "${(activeJob.progress * 100).toInt()}%"
                                                        CompressionJobStatus.QUEUED -> "In queue"
                                                        else -> if (quickEst.likelyWorthwhile) "Save ~${Formatters.formatBytes(quickEst.estimatedSavedBytes)}" else "Compress"
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item { Spacer(Modifier.height(84.dp)) }
                    }
                }
            } else {
                // Tab 1: Moments & sets in this month
                if (visibleMoments.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyStateView(
                            icon = Icons.Outlined.BurstMode,
                            title = "No moments match",
                            subtitle = if (!showAll) {
                                "All moments in ${month.label} have been reviewed. Tap 'All' above to view reviewed moments."
                            } else {
                                "Try clearing your media filter."
                            }
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(visibleMoments, key = { it.id }) { moment ->
                            val isBigMoment = moment.itemIds.size >= 6
                            val suggestedInMoment = moment.itemIds.count { it in suggestedById }
                            val previewUris = remember(moment.id, state.allItemsById) {
                                moment.itemIds
                                    .mapNotNull { state.allItemsById[it] }
                                    .filter { it.type != MediaType.FILE }
                                    .take(4)
                                    .map { it.uri }
                            }

                            CleanCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                Formatters.formatShortDate(moment.startMillis),
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Text(
                                                "${moment.itemIds.size} items · ${Formatters.formatBytes(moment.totalBytes)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (suggestedInMoment > 0) {
                                                CompactTag(
                                                    text = "$suggestedInMoment suggested",
                                                    containerColor = ext.warningContainer,
                                                    contentColor = ext.warning
                                                )
                                            }
                                            if (moment.hasLargeVideo) {
                                                CompactTag(
                                                    text = "Large video",
                                                    containerColor = ext.purpleContainer,
                                                    contentColor = ext.purple
                                                )
                                            }
                                        }
                                    }

                                    if (previewUris.isNotEmpty()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            previewUris.forEach { uri ->
                                                AsyncImage(
                                                    model = Uri.parse(uri),
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(60.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                )
                                            }
                                            repeat((4 - previewUris.size).coerceAtLeast(0)) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        OutlinedButton(
                                            onClick = { onKeepAllMoment(moment.itemIds) },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Keep all")
                                        }
                                        Button(
                                            onClick = {
                                                val members = moment.itemIds.mapIndexed { idx, id ->
                                                    GroupMember(
                                                        groupId = moment.id,
                                                        itemId = id,
                                                        rank = idx,
                                                        suggestedKeep = idx == 0,
                                                        preSelectedRemove = false,
                                                        chips = suggestedById[id]?.toList().orEmpty()
                                                    )
                                                }
                                                onOpenMomentAsSet(
                                                    ItemGroup(
                                                        id = moment.id,
                                                        kind = GroupKind.MOMENT,
                                                        card = CleanupCard.SIMILAR_SETS,
                                                        title = "Moment · ${Formatters.formatShortDate(moment.startMillis)}",
                                                        members = members,
                                                        totalReclaimableBytes = moment.totalBytes
                                                    )
                                                )
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(if (isBigMoment) "Review set" else "Inspect")
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Spacer(Modifier.height(6.dp))
                            Button(
                                onClick = { onMarkMonthDone(month.key) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Mark ${month.label} as done", fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(84.dp))
                        }
                    }
                }
            }
        }
    }

    previewItem?.let { item ->
        MediaPreviewDialog(
            item = item,
            isSelected = item.id in state.selectedForRemoval,
            onDismiss = { previewItem = null },
            onToggleSelect = { onToggleSelect(item.id) },
            onShrinkVideo = if (item.type == MediaType.VIDEO) { { shrinkDialogItem = item } } else null
        )
    }

    shrinkDialogItem?.let { video ->
        ShrinkVideoDialog(
            video = video,
            isQueueBusy = state.isCompressingOrQueued,
            onDismiss = { shrinkDialogItem = null },
            onConfirmShrink = { chosen ->
                onShrinkVideo(video, chosen)
                onDeselectAll(listOf(video.id))
                shrinkDialogItem = null
            }
        )
    }
}

@Composable
private fun MonthTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = CleanSpaceTheme.extended
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) ext.successContainer else Color.Transparent,
        shadowElevation = if (selected) 1.dp else 0.dp,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) ext.success else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
