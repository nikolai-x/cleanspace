package com.cleanspace.app.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleanspace.app.BuildConfig
import com.cleanspace.app.ui.CleanSpaceUiState
import com.cleanspace.app.ui.Formatters
import com.cleanspace.app.ui.components.CleanCard
import com.cleanspace.app.ui.components.CompactTag
import com.cleanspace.app.ui.components.EmptyStateView
import com.cleanspace.app.ui.components.FileTypeIconTile
import com.cleanspace.app.ui.components.calmTopAppBarColors
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.BatchStatus
import com.cleanspace.core.model.CloudTestOutcome
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.model.Sensitivity
import com.cleanspace.core.rules.DateAndSourceRules
import com.cleanspace.core.rules.PreventClutterDefaults
import com.cleanspace.core.rules.VideoCompressionEstimator

private data class ReviewBreakdownBucket(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val accent: Color,
    val items: List<MediaItem>
) {
    val totalBytes: Long get() = items.sumOf { it.sizeBytes }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApplyConfirmationSheet(
    state: CleanSpaceUiState,
    onDismiss: () -> Unit,
    onDeselectItems: (Collection<String>) -> Unit,
    onClearAll: () -> Unit,
    onCompressVideosInstead: (List<MediaItem>) -> Unit,
    onConfirmMoveToTrash: () -> Unit
) {
    val selectedItems = remember(state.selectedForRemoval, state.allItemsById) {
        state.selectedForRemoval
            .mapNotNull { state.allItemsById[it] }
            .sortedByDescending { it.sizeBytes }
    }
    val totalBytes = remember(selectedItems) { selectedItems.sumOf { it.sizeBytes } }
    val ext = CleanSpaceTheme.extended
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var activeTab by remember { mutableIntStateOf(0) } // 0 = By category, 1 = By size, 2 = All items
    var expandedBucketKey by remember { mutableStateOf<String?>(null) }

    val categoryBuckets = remember(selectedItems) {
        val grouped = linkedMapOf<String, MutableList<MediaItem>>()
        selectedItems.forEach { item ->
            val key = when {
                item.type == MediaType.VIDEO -> "videos"
                item.type == MediaType.FILE -> "files"
                DateAndSourceRules.isScreenshot(item) -> "screenshots"
                DateAndSourceRules.isKnownMessengerFolder(item.path) -> "messengers"
                DateAndSourceRules.isInCameraFolder(item.path) -> "camera"
                else -> "saved"
            }
            grouped.getOrPut(key) { mutableListOf() }.add(item)
        }
        grouped.map { (key, list) ->
            when (key) {
                "videos" -> ReviewBreakdownBucket(key, "Videos", Icons.Outlined.Movie, ext.purple, list)
                "files" -> ReviewBreakdownBucket(key, "PDFs & Files", Icons.Outlined.FolderOpen, ext.slate, list)
                "screenshots" -> ReviewBreakdownBucket(key, "Screenshots", Icons.Outlined.Screenshot, ext.cyan, list)
                "messengers" -> ReviewBreakdownBucket(key, "WhatsApp & Messengers", Icons.Outlined.Forum, ext.teal, list)
                "camera" -> ReviewBreakdownBucket(key, "Camera Photos", Icons.Outlined.CameraAlt, ext.blue, list)
                else -> ReviewBreakdownBucket(key, "Saved & Other Photos", Icons.Outlined.PhotoLibrary, ext.warning, list)
            }
        }.sortedByDescending { it.totalBytes }
    }

    val sizeBuckets = remember(selectedItems) {
        val mb = 1024L * 1024L
        val huge = selectedItems.filter { it.sizeBytes >= 100L * mb }
        val large = selectedItems.filter { it.sizeBytes in (10L * mb) until (100L * mb) }
        val medium = selectedItems.filter { it.sizeBytes in mb until (10L * mb) }
        val small = selectedItems.filter { it.sizeBytes < mb }
        listOf(
            ReviewBreakdownBucket("huge", "Huge (> 100 MB)", Icons.Outlined.Movie, ext.danger, huge),
            ReviewBreakdownBucket("large", "Large (10–100 MB)", Icons.Outlined.PhotoLibrary, ext.warning, large),
            ReviewBreakdownBucket("medium", "Medium (1–10 MB)", Icons.Outlined.CameraAlt, ext.blue, medium),
            ReviewBreakdownBucket("small", "Small (< 1 MB)", Icons.Outlined.FolderOpen, ext.slate, small)
        ).filter { it.items.isNotEmpty() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ext.panelMid,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Review before trashing", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "${selectedItems.size} items · ${Formatters.formatBytes(totalBytes)}",
                        style = MaterialTheme.typography.titleSmall,
                        color = ext.success,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (selectedItems.isNotEmpty()) {
                    TextButton(onClick = onClearAll) {
                        Text("Clear all", color = ext.warning)
                    }
                }
            }

            // Segmented breakdown tabs
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF0E1C21).copy(alpha = 0.85f),
                border = BorderStroke(1.dp, ext.glassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("By category", "By size", "All (${selectedItems.size})").forEachIndexed { idx, label ->
                        val isSelected = activeTab == idx
                        Surface(
                            onClick = {
                                activeTab = idx
                                expandedBucketKey = null
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) ext.successContainer else Color.Transparent,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) ext.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Visual stacked storage bar for active breakdown
            val activeBuckets = if (activeTab == 0) categoryBuckets else sizeBuckets
            if (activeTab != 2 && activeBuckets.isNotEmpty() && totalBytes > 0L) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFF0D1A1F)),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    activeBuckets.forEach { bucket ->
                        val frac = (bucket.totalBytes.toFloat() / totalBytes.toFloat()).coerceAtLeast(0.03f)
                        Box(
                            modifier = Modifier
                                .weight(frac)
                                .fillMaxHeight()
                                .background(bucket.accent)
                        )
                    }
                }
            }

            // Breakdown list or individual items
            if (selectedItems.isEmpty()) {
                Text(
                    "No items selected anymore.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                ) {
                    if (activeTab == 0 || activeTab == 1) {
                        items(activeBuckets, key = { "${activeTab}_${it.key}" }) { bucket ->
                            val isExpanded = expandedBucketKey == bucket.key
                            val pct = if (totalBytes > 0L) ((bucket.totalBytes * 100L) / totalBytes).toInt() else 0
                            CleanCard(
                                containerColor = Color(0xFF102026).copy(alpha = 0.92f),
                                borderColor = if (isExpanded) bucket.accent.copy(alpha = 0.55f) else ext.glassBorder,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                expandedBucketKey = if (isExpanded) null else bucket.key
                                            },
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(bucket.accent.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(bucket.icon, contentDescription = null, tint = bucket.accent, modifier = Modifier.size(19.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(bucket.label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                            Text(
                                                "${bucket.items.size} item${if (bucket.items.size == 1) "" else "s"} · ${Formatters.formatBytes(bucket.totalBytes)} ($pct%)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = "Inspect",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        IconButton(
                                            onClick = { onDeselectItems(bucket.items.map { it.id }) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "Keep this group",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    if (isExpanded) {
                                        HorizontalDivider(color = ext.glassBorder)
                                        bucket.items.take(30).forEach { item ->
                                            ReviewSelectedItemRow(
                                                item = item,
                                                onKeep = { onDeselectItems(listOf(item.id)) }
                                            )
                                        }
                                        if (bucket.items.size > 30) {
                                            Text(
                                                "+${bucket.items.size - 30} more items in this group (switch to All tab to see all)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(selectedItems, key = { "rev_${it.id}" }) { item ->
                            CleanCard(
                                containerColor = Color(0xFF102026).copy(alpha = 0.9f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(modifier = Modifier.padding(10.dp)) {
                                    ReviewSelectedItemRow(
                                        item = item,
                                        onKeep = { onDeselectItems(listOf(item.id)) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!state.settings.cloudTestWarningShown && state.settings.cloudTestOutcome != CloudTestOutcome.NOT_TESTED) {
                val msg = when (state.settings.cloudTestOutcome) {
                    CloudTestOutcome.DELETES_CLOUD_TOO ->
                        "Cloud reminder: deleting on this phone also removes cloud copies."
                    CloudTestOutcome.PHONE_ONLY ->
                        "Cloud reminder: deleting on this phone keeps cloud copies."
                    else -> null
                }
                if (msg != null) {
                    CleanCard(
                        containerColor = ext.warningContainer.copy(alpha = 0.55f),
                        borderColor = ext.warning.copy(alpha = 0.35f)
                    ) {
                        Text(msg, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // Offer Compress-instead-of-trash whenever selected items include videos!
            val selectedVideos = remember(selectedItems) {
                selectedItems.filter { it.type == MediaType.VIDEO }
            }
            if (selectedVideos.isNotEmpty()) {
                val estSummary = remember(selectedVideos) {
                    VideoCompressionEstimator.estimateLibrarySavings(selectedVideos)
                }
                CleanCard(
                    containerColor = ext.successContainer.copy(alpha = 0.52f),
                    borderColor = ext.success.copy(alpha = 0.40f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Compress, contentDescription = null, tint = ext.success, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Compress ${selectedVideos.size} video${if (selectedVideos.size == 1) "" else "s"} instead?",
                                style = MaterialTheme.typography.labelLarge,
                                color = ext.success
                            )
                            Text(
                                if (estSummary.totalEstimatedSavedBytes > 0L) {
                                    "Keep memories & save ~${Formatters.formatBytes(estSummary.totalEstimatedSavedBytes)}"
                                } else {
                                    "Shrink in background instead of trashing"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = { onCompressVideosInstead(selectedVideos) }
                        ) {
                            Text("Compress", color = ext.success, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Text(
                "Moves to 30-day reversible trash first — nothing is permanently deleted until you empty the trash.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(0.85f).heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = onConfirmMoveToTrash,
                    enabled = selectedItems.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFA94D58),
                        contentColor = Color(0xFFFFF5F6)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.3f).heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (selectedItems.isEmpty()) "Nothing selected"
                        else "Move ${selectedItems.size} to trash",
                        textAlign = TextAlign.Center
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun ReviewSelectedItemRow(
    item: MediaItem,
    onKeep: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (item.type == MediaType.FILE) {
            FileTypeIconTile(fileName = item.displayName, sizeDp = 40)
        } else {
            AsyncImage(
                model = Uri.parse(item.uri),
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                item.displayName,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val loc = remember(item.folderPath) { Formatters.friendlyLocation(item.folderPath) }
            Text(
                "${Formatters.formatBytes(item.sizeBytes)} · ${loc.title}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextButton(
            onClick = onKeep,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text("Keep", style = MaterialTheme.typography.labelSmall, color = CleanSpaceTheme.extended.success)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(
    state: CleanSpaceUiState,
    onBack: () -> Unit,
    onRestoreEntries: (List<String>) -> Unit,
    onEmptyEntries: (List<String>) -> Unit
) {
    var confirmEmptyIds by remember { mutableStateOf<List<String>?>(null) }
    val active = state.activeTrash
    val groupedByBatch = remember(active) { active.groupBy { it.batchId } }
    val earliestExpiry = active.minOfOrNull { it.expiresAtMillis }
    val ext = CleanSpaceTheme.extended

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = calmTopAppBarColors(),
                title = { Text("Trash (${active.size})", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            CleanCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("In 30-day trash", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                Formatters.formatBytes(state.inTrashBytes),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (earliestExpiry != null) {
                                Text(
                                    "Auto-expires from ${Formatters.formatDayMonth(earliestExpiry)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        CompactTag(
                            text = "Freed ${Formatters.formatBytes(state.permanentlyFreedBytes)}",
                            containerColor = ext.successContainer,
                            contentColor = ext.success
                        )
                    }
                    if (active.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { onRestoreEntries(active.map { it.id }) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Restore all")
                            }
                            Button(
                                colors = ButtonDefaults.buttonColors(containerColor = ext.danger),
                                shape = RoundedCornerShape(12.dp),
                                onClick = { confirmEmptyIds = active.map { it.id } },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Free space now")
                            }
                        }
                    }
                }
            }

            if (active.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyStateView(
                        icon = Icons.Outlined.DeleteOutline,
                        title = "Trash is empty",
                        subtitle = "Items you remove stay here safely for 30 days before permanent deletion."
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    groupedByBatch.forEach { (batchId, entries) ->
                        item(key = "b_$batchId") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Batch · ${entries.size} items (${Formatters.formatBytes(entries.sumOf { it.sizeBytes })})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                TextButton(onClick = { onRestoreEntries(entries.map { it.id }) }) {
                                    Text("Restore batch")
                                }
                            }
                        }
                        items(entries, key = { it.id }) { entry ->
                            CleanCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.displayName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${Formatters.formatBytes(entry.sizeBytes)} · Expires ${Formatters.formatShortDate(entry.expiresAtMillis)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(onClick = { onRestoreEntries(listOf(entry.id)) }) {
                                        Text("Restore")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    confirmEmptyIds?.let { ids ->
        val bytes = active.filter { it.id in ids }.sumOf { it.sizeBytes }
        AlertDialog(
            onDismissRequest = { confirmEmptyIds = null },
            title = { Text("Permanently delete ${ids.size} items?") },
            text = {
                Text("This permanently frees ${Formatters.formatBytes(bytes)} and cannot be undone.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = ext.danger),
                    onClick = {
                        onEmptyEntries(ids)
                        confirmEmptyIds = null
                    }
                ) { Text("Delete permanently") }
            },
            dismissButton = {
                TextButton(onClick = { confirmEmptyIds = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    state: CleanSpaceUiState,
    onBack: () -> Unit,
    onUndoBatch: (String) -> Unit
) {
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = calmTopAppBarColors(),
                title = { Text("Cleanup history", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (state.batches.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyStateView(
                    icon = Icons.Outlined.History,
                    title = "No cleanup batches yet",
                    subtitle = "Every batch you move to trash appears here with 1-tap undo."
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize().padding(padding)
            ) {
                items(state.batches, key = { it.id }) { batch ->
                    CleanCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(batch.label, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${Formatters.formatShortDate(batch.createdAtMillis)} · ${batch.itemCount} items · ${Formatters.formatBytes(batch.totalBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                CompactTag(text = batch.status.name.lowercase().replace('_', ' '))
                            }
                            if (batch.status == BatchStatus.ACTIVE || batch.status == BatchStatus.PARTIALLY_RESTORED) {
                                TextButton(onClick = { onUndoBatch(batch.id) }) {
                                    Text("Undo")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreventClutterScreen(
    state: CleanSpaceUiState,
    onBack: () -> Unit,
    onToggleItem: (String) -> Unit,
    onOpenSettingsTarget: (String) -> Unit
) {
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = calmTopAppBarColors(),
                title = { Text("Prevent clutter", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            items(PreventClutterDefaults.ITEMS, key = { it.id }) { item ->
                val checked = item.id in state.settings.checkedClutterIds
                CleanCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { onToggleItem(item.id) })
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.title, style = MaterialTheme.typography.titleSmall)
                            Text(item.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = { onOpenSettingsTarget(item.targetAction) }) {
                                Text("Open settings")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: CleanSpaceUiState,
    onBack: () -> Unit,
    onSetSensitivity: (Sensitivity) -> Unit,
    onSetHiddenFolders: (Boolean) -> Unit,
    onSetCrossFolderDuplicates: (Boolean) -> Unit,
    onSetMonthlyReminder: (Boolean) -> Unit,
    onExportDecisions: () -> Unit,
    onImportDecisions: () -> Unit,
    onOpenCrashLog: () -> Unit,
    onOpenSetup: () -> Unit
) {
    val ext = CleanSpaceTheme.extended
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = calmTopAppBarColors(),
                title = { Text("Settings", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CleanCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Detection sensitivity", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Broad finds more candidates (recommended); Strict only flags high-confidence items.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Sensitivity.entries.forEach { s ->
                            FilterChip(
                                selected = state.settings.sensitivity == s,
                                onClick = { onSetSensitivity(s) },
                                label = { Text(s.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }
                }
            }

            CleanCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Include hidden (.nomedia) folders", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Known messenger folders are already included in full flavor.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.settings.includeHiddenFolders,
                            onCheckedChange = onSetHiddenFolders
                        )
                    }

                    HorizontalDivider(color = ext.cardBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Duplicates across different folders", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Off by default so identical photos kept in separate folders are never suggested for deletion.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.settings.includeCrossFolderDuplicates,
                            onCheckedChange = onSetCrossFolderDuplicates
                        )
                    }

                    HorizontalDivider(color = ext.cardBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Monthly cleanup reminder", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Optional notification once a month. Off by default.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.settings.monthlyReminderEnabled,
                            onCheckedChange = onSetMonthlyReminder
                        )
                    }
                }
            }

            CleanCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Decisions backup", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onExportDecisions,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Export JSON")
                        }
                        OutlinedButton(
                            onClick = onImportDecisions,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Import JSON")
                        }
                    }
                }
            }

            CleanCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Permissions & diagnostics", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(
                        onClick = onOpenSetup,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Permissions & Cloud Sync Setup")
                    }
                    OutlinedButton(
                        onClick = onOpenCrashLog,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("View Last Crash Log")
                    }
                }
            }

            Text(
                "CleanSpace ${BuildConfig.VERSION_NAME} (${if (BuildConfig.IS_FULL_FLAVOR) "full" else "play"} flavor) · Strictly offline",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrashLogScreen(
    crashLog: String?,
    onBack: () -> Unit,
    onClear: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = calmTopAppBarColors(),
                title = { Text("Last Crash Log", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (!crashLog.isNullOrBlank()) {
                        IconButton(onClick = { clipboard.setText(AnnotatedString(crashLog)) }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy")
                        }
                        TextButton(onClick = onClear) { Text("Clear") }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text(
                text = crashLog ?: "No crash recorded.",
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
