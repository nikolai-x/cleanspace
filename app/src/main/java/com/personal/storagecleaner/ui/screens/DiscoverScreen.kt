package com.personal.storagecleaner.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VideoSettings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.domain.DuplicateGroup
import com.personal.storagecleaner.domain.WhatsAppSentMatch
import com.personal.storagecleaner.domain.phase3.SmartBucket
import com.personal.storagecleaner.domain.phase3.SmartCleanupItem
import com.personal.storagecleaner.ui.CleanerUiState
import com.personal.storagecleaner.ui.Formatters
import com.personal.storagecleaner.ui.components.FullScreenPhotoPreviewDialog
import com.personal.storagecleaner.ui.components.MediaThumbnail
import com.personal.storagecleaner.ui.theme.CleanSpaceColors
import kotlin.math.ceil

enum class DiscoverFilter(val label: String) {
    ALL("All impact"),
    SHRINK_VIDEOS("Shrink videos"),
    QUICK_WINS("Verified copies"),
    S23_SMART("S23 smart coverage"),
    CROSS_ALBUM("Cross-album"),
    SCREENSHOTS_DOWNLOADS("Screenshots & Downloads")
}

/**
 * Tab 2 — Discover (Linear × Nothing OS × Apple Photos):
 * Media-first cards with real thumbnails, tap-to-inspect preview, Keep / Protect actions,
 * and counterpart attribution ("Preserved by ...").
 */
@Composable
fun DiscoverScreen(
    state: CleanerUiState,
    selectedFilter: DiscoverFilter,
    onSelectFilter: (DiscoverFilter) -> Unit,
    onStageAllVerifiedQuickWins: () -> Unit,
    onToggleStage: (String) -> Unit,
    onStageFiles: (List<String>) -> Unit,
    onMarkKept: (List<String>) -> Unit,
    onProtectForever: (String) -> Unit,
    onKeepCrossAlbumInBoth: (DuplicateGroup) -> Unit,
    onStartVideoShrink: (fileKey: String, toneMapHdrToSdr: Boolean) -> Unit,
    onCancelVideoShrink: () -> Unit,
    onDismissVideoShrinkResult: () -> Unit
) {
    var previewFile by remember { mutableStateOf<FileRecordEntity?>(null) }

    if (selectedFilter == DiscoverFilter.SHRINK_VIDEOS) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(CleanSpaceColors.ObsidianBg)
        ) {
            DiscoverFilterBar(selectedFilter = selectedFilter, onSelectFilter = onSelectFilter)
            VideoShrinkScreen(
                candidates = state.videoShrinkCandidates,
                jobState = state.videoShrinkJobState,
                stagedKeys = state.stagedFileKeys,
                onStartShrink = onStartVideoShrink,
                onCancelShrink = onCancelVideoShrink,
                onStageOriginalForTrash = { onStageFiles(listOf(it)) },
                onDismissCompleted = onDismissVideoShrinkResult
            )
        }
        return
    }

    val smartByBucket = state.s23SmartItems.groupBy { it.bucket }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CleanSpaceColors.ObsidianBg)
    ) {
        DiscoverFilterBar(selectedFilter = selectedFilter, onSelectFilter = onSelectFilter)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (selectedFilter == DiscoverFilter.ALL && state.videoShrinkCandidates.isNotEmpty()) {
                item(key = "discover_video_shrink_banner") {
                    val estMin = ceil(state.videoShrinkCandidates.size * 0.4).toInt().coerceAtLeast(1)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = CleanSpaceColors.SurfaceCard)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Compress ${state.videoShrinkCandidates.size} large videos",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = Formatters.formatBytes(state.projectedVideoShrinkSavingsBytes),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = CleanSpaceColors.Mint
                                )
                            }
                            Text(
                                text = "About $estMin min to review • Keep the memory, shrink 4K → 1080p HEVC",
                                style = MaterialTheme.typography.bodySmall,
                                color = CleanSpaceColors.TextSecondary
                            )
                            Button(
                                onClick = { onSelectFilter(DiscoverFilter.SHRINK_VIDEOS) },
                                shape = RoundedCornerShape(99.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CleanSpaceColors.Mint,
                                    contentColor = CleanSpaceColors.OnMint
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.VideoSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("  Open Video Shrinker", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            if ((selectedFilter == DiscoverFilter.ALL || selectedFilter == DiscoverFilter.QUICK_WINS) &&
                state.verifiedQuickWinsBytes > 0L
            ) {
                item(key = "stage_verified_cta") {
                    Button(
                        onClick = onStageAllVerifiedQuickWins,
                        shape = RoundedCornerShape(99.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CleanSpaceColors.Mint,
                            contentColor = CleanSpaceColors.OnMint
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Stage Verified Copies (${Formatters.formatBytes(state.verifiedQuickWinsBytes)})",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (selectedFilter == DiscoverFilter.ALL || selectedFilter == DiscoverFilter.QUICK_WINS) {
                if (state.exactDuplicates.isNotEmpty()) {
                    item(key = "disc_hdr_dups") {
                        DiscoverSectionHeader(
                            title = "Exact Duplicates (${state.exactDuplicates.size})",
                            subtitle = "Byte-for-byte SHA-256 verified"
                        )
                    }
                    items(state.exactDuplicates, key = { "d_dup_${it.sha256}" }) { group ->
                        DiscoverDuplicateCard(
                            group = group,
                            stagedKeys = state.stagedFileKeys,
                            onPreview = { previewFile = it },
                            onToggleStage = onToggleStage,
                            onStageGroup = { onStageFiles(group.duplicates.map { it.fileKey }) },
                            onProtectForever = onProtectForever
                        )
                    }
                }

                if (state.whatsAppSentMatches.isNotEmpty()) {
                    item(key = "disc_hdr_wa") {
                        DiscoverSectionHeader(
                            title = "WhatsApp Sent Copies (${state.whatsAppSentMatches.size})",
                            subtitle = "Original confirmed present in DCIM/Camera"
                        )
                    }
                    items(state.whatsAppSentMatches, key = { "d_wa_${it.sentFile.fileKey}" }) { match ->
                        DiscoverWhatsAppCard(
                            match = match,
                            isStaged = match.sentFile.fileKey in state.stagedFileKeys,
                            onPreview = { previewFile = match.sentFile },
                            onToggleStage = { onToggleStage(match.sentFile.fileKey) },
                            onKeep = { onMarkKept(listOf(match.sentFile.fileKey)) },
                            onProtectForever = { onProtectForever(match.sentFile.fileKey) }
                        )
                    }
                }
            }

            if (selectedFilter == DiscoverFilter.ALL ||
                selectedFilter == DiscoverFilter.S23_SMART ||
                selectedFilter == DiscoverFilter.QUICK_WINS
            ) {
                SmartBucket.entries.forEach { bucket ->
                    val itemsInBucket = smartByBucket[bucket].orEmpty()
                    val visibleItems = if (selectedFilter == DiscoverFilter.QUICK_WINS) {
                        itemsInBucket.filter { it.preSelected }
                    } else {
                        itemsInBucket
                    }
                    if (visibleItems.isNotEmpty()) {
                        val bucketBytes = visibleItems.sumOf { it.file.sizeBytes }
                        item(key = "smart_hdr_${bucket.name}") {
                            DiscoverSectionHeader(
                                title = "${bucket.title} (${visibleItems.size}) · ${Formatters.formatBytes(bucketBytes)}",
                                subtitle = bucket.subtitle
                            )
                        }
                        items(visibleItems, key = { "smart_${it.file.fileKey}" }) { item ->
                            SmartCleanupItemCard(
                                item = item,
                                isStaged = item.file.fileKey in state.stagedFileKeys,
                                onPreview = { previewFile = item.file },
                                onToggleStage = { onToggleStage(item.file.fileKey) },
                                onKeep = { onMarkKept(listOf(item.file.fileKey)) },
                                onProtectForever = { onProtectForever(item.file.fileKey) }
                            )
                        }
                    }
                }
            }

            if (selectedFilter == DiscoverFilter.ALL || selectedFilter == DiscoverFilter.CROSS_ALBUM) {
                if (state.crossAlbumCopies.isNotEmpty()) {
                    item(key = "disc_hdr_xalbum") {
                        DiscoverSectionHeader(
                            title = "Cross-Album Copies (${state.crossAlbumCopies.size})",
                            subtitle = "Unchecked by default • Identical files in two separate albums"
                        )
                    }
                    items(state.crossAlbumCopies, key = { "d_xa_${it.sha256}" }) { group ->
                        DiscoverCrossAlbumCard(
                            group = group,
                            stagedKeys = state.stagedFileKeys,
                            onPreview = { previewFile = it },
                            onToggleStage = onToggleStage,
                            onKeepInBoth = { onKeepCrossAlbumInBoth(group) }
                        )
                    }
                }
            }

            if (selectedFilter == DiscoverFilter.SCREENSHOTS_DOWNLOADS) {
                item(key = "disc_hdr_ss") {
                    DiscoverSectionHeader(
                        title = "Screenshots (${state.oldScreenshots.size})",
                        subtitle = "Unchecked by default • Tap thumbnail to inspect"
                    )
                }
                items(state.oldScreenshots.take(40), key = { "d_ss_${it.fileKey}" }) { shot ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = CleanSpaceColors.SurfaceCard)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = shot.fileKey in state.stagedFileKeys,
                                onCheckedChange = { onToggleStage(shot.fileKey) }
                            )
                            MediaThumbnail(
                                path = shot.absolutePath,
                                mimeType = shot.mimeType,
                                size = 48.dp,
                                onClick = { previewFile = shot }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(shot.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${Formatters.formatBytes(shot.sizeBytes)} • ${Formatters.formatAge(shot.dateTakenMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CleanSpaceColors.TextSecondary
                                )
                            }
                            IconButton(onClick = { onMarkKept(listOf(shot.fileKey)) }) {
                                Icon(Icons.Default.Check, contentDescription = "Keep", modifier = Modifier.size(18.dp), tint = CleanSpaceColors.Mint)
                            }
                            IconButton(onClick = { onProtectForever(shot.fileKey) }) {
                                Icon(Icons.Default.Lock, contentDescription = "Protect Forever", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    previewFile?.let { file ->
        FullScreenPhotoPreviewDialog(file = file, onDismiss = { previewFile = null })
    }
}

@Composable
private fun DiscoverFilterBar(
    selectedFilter: DiscoverFilter,
    onSelectFilter: (DiscoverFilter) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DiscoverFilter.entries.forEach { filter ->
            FilterChip(
                selected = selectedFilter == filter,
                onClick = { onSelectFilter(filter) },
                label = { Text(filter.label) }
            )
        }
    }
}

@Composable
private fun DiscoverSectionHeader(title: String, subtitle: String) {
    Column(modifier = Modifier.padding(top = 6.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = CleanSpaceColors.TextPrimary)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = CleanSpaceColors.TextSecondary)
    }
}

@Composable
private fun DiscoverDuplicateCard(
    group: DuplicateGroup,
    stagedKeys: Set<String>,
    onPreview: (FileRecordEntity) -> Unit,
    onToggleStage: (String) -> Unit,
    onStageGroup: () -> Unit,
    onProtectForever: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CleanSpaceColors.SurfaceCard)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssistChip(onClick = {}, label = { Text("Exact duplicate") })
                Text(
                    text = "Save ${Formatters.formatBytes(group.reclaimableBytes)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = CleanSpaceColors.Mint
                )
            }
            Text(
                text = "Preserved by: ${group.keeper.displayName} (${Formatters.shortFolderPath(group.keeper.parentFolderPath)})",
                style = MaterialTheme.typography.bodySmall,
                color = CleanSpaceColors.TextSecondary
            )
            group.duplicates.forEach { dup ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = dup.fileKey in stagedKeys,
                        onCheckedChange = { onToggleStage(dup.fileKey) }
                    )
                    MediaThumbnail(
                        path = dup.absolutePath,
                        mimeType = dup.mimeType,
                        size = 44.dp,
                        onClick = { onPreview(dup) }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(dup.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "${Formatters.formatBytes(dup.sizeBytes)} • ${Formatters.shortFolderPath(dup.parentFolderPath)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = CleanSpaceColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { onProtectForever(dup.fileKey) }) {
                        Icon(Icons.Default.Lock, contentDescription = "Protect Forever", modifier = Modifier.size(18.dp))
                    }
                }
            }
            OutlinedButton(onClick = onStageGroup, modifier = Modifier.fillMaxWidth()) {
                Text("Stage ${group.duplicates.size} Duplicate Copy(s)")
            }
        }
    }
}

@Composable
private fun DiscoverWhatsAppCard(
    match: WhatsAppSentMatch,
    isStaged: Boolean,
    onPreview: () -> Unit,
    onToggleStage: () -> Unit,
    onKeep: () -> Unit,
    onProtectForever: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CleanSpaceColors.SurfaceCard)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Checkbox(checked = isStaged, onCheckedChange = { onToggleStage() })
            MediaThumbnail(
                path = match.sentFile.absolutePath,
                mimeType = match.sentFile.mimeType,
                size = 48.dp,
                onClick = onPreview
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(match.sentFile.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = "${Formatters.formatBytes(match.sentFile.sizeBytes)} • Preserved by ${match.cameraOriginal.displayName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = CleanSpaceColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onKeep) {
                Icon(Icons.Default.Check, contentDescription = "Keep", modifier = Modifier.size(18.dp), tint = CleanSpaceColors.Mint)
            }
            IconButton(onClick = onProtectForever) {
                Icon(Icons.Default.Lock, contentDescription = "Protect Forever", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun SmartCleanupItemCard(
    item: SmartCleanupItem,
    isStaged: Boolean,
    onPreview: () -> Unit,
    onToggleStage: () -> Unit,
    onKeep: () -> Unit,
    onProtectForever: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CleanSpaceColors.SurfaceCard)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Checkbox(checked = isStaged, onCheckedChange = { onToggleStage() })
            MediaThumbnail(
                path = item.file.absolutePath,
                mimeType = item.file.mimeType,
                size = 48.dp,
                onClick = onPreview
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(item.file.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = "${Formatters.formatBytes(item.file.sizeBytes)} • ${item.reasonLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = CleanSpaceColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onKeep) {
                Icon(Icons.Default.Check, contentDescription = "Keep", modifier = Modifier.size(18.dp), tint = CleanSpaceColors.Mint)
            }
            IconButton(onClick = onProtectForever) {
                Icon(Icons.Default.Lock, contentDescription = "Protect Forever", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun DiscoverCrossAlbumCard(
    group: DuplicateGroup,
    stagedKeys: Set<String>,
    onPreview: (FileRecordEntity) -> Unit,
    onToggleStage: (String) -> Unit,
    onKeepInBoth: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CleanSpaceColors.SurfaceCard)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssistChip(onClick = {}, label = { Text("Cross-Album • Review") })
                TextButton(onClick = onKeepInBoth) { Text("Keep in Both") }
            }
            group.allFiles.forEach { file ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = file.fileKey in stagedKeys,
                        onCheckedChange = { onToggleStage(file.fileKey) }
                    )
                    MediaThumbnail(
                        path = file.absolutePath,
                        mimeType = file.mimeType,
                        size = 44.dp,
                        onClick = { onPreview(file) }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(file.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "${Formatters.shortFolderPath(file.parentFolderPath)} • ${Formatters.formatBytes(file.sizeBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = CleanSpaceColors.TextSecondary
                        )
                    }
                }
            }
        }
    }
}
