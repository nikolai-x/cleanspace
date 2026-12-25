package com.cleanspace.app.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleanspace.app.ui.CleanSpaceUiState
import com.cleanspace.app.ui.CompressedVideoRecord
import com.cleanspace.app.ui.CompressionJob
import com.cleanspace.app.ui.Formatters
import com.cleanspace.app.ui.components.BeforeAfterVideoDialog
import com.cleanspace.app.ui.components.CleanCard
import com.cleanspace.app.ui.components.CompactTag
import com.cleanspace.app.ui.components.ComparisonAction
import com.cleanspace.app.ui.components.EmptyStateView
import com.cleanspace.app.ui.components.GradientActionButton
import com.cleanspace.app.ui.components.LuminousPanel
import com.cleanspace.app.ui.components.calmTopAppBarColors
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.DecisionState
import com.cleanspace.core.model.TrashEntry
import com.cleanspace.platform.compressor.OriginalState
import com.cleanspace.platform.compressor.SmallerCopyAction
import com.cleanspace.platform.compressor.daysLeft
import com.cleanspace.platform.compressor.smallerCopyAction
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompressionsScreen(
    state: CleanSpaceUiState,
    requestedReviewId: String?,
    onReviewOpened: () -> Unit,
    onDiscardCompressedCopy: (String) -> Unit,
    onBack: () -> Unit,
    onCancelJob: (String) -> Unit,
    onCancelAllQueued: () -> Unit,
    onDismissFailed: (String) -> Unit,
    onClearHistory: () -> Unit,
    onKeepCompressedCopy: (String) -> Unit,
    onKeepAllCompressedCopies: (List<String>) -> Unit,
    onSaveCompressedCopy: (String) -> Unit,
    onUndoKeep: (String) -> Unit,
    onRestoreTrashEntry: (String) -> Unit,
    onOpenLargeVideos: () -> Unit
) {
    val ext = CleanSpaceTheme.extended
    val active = state.activeCompressionJob
    val queued = state.queuedCompressionJobs
    val failed = state.failedCompressionJobs
    val history = state.compressedHistory
    // Copies whose original is still there and may be replaced: the same rule as the single "Keep" button.
    val keepableIds = history.filter { actionFor(state, it) == SmallerCopyAction.KEEP }.map { it.id }

    var compareRecord by remember { mutableStateOf<CompressedVideoRecord?>(null) }
    var confirmKeepAll by remember { mutableStateOf(false) }
    LaunchedEffect(requestedReviewId, history) {
        val record = history.firstOrNull { it.id == requestedReviewId } ?: return@LaunchedEffect
        compareRecord = record
        onReviewOpened()
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = calmTopAppBarColors(),
                title = {
                    Column {
                        Text("Video compressions", style = MaterialTheme.typography.titleLarge)
                        val subtitle = when {
                            active != null && queued.isNotEmpty() -> "1 compressing · ${queued.size} waiting"
                            active != null -> "1 video compressing now"
                            history.isNotEmpty() -> "${history.size} compressed · ${Formatters.formatBytes(state.totalCompressionReductionBytes)} smaller"
                            else -> "Shrink large videos without deleting memories"
                        }
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (history.isNotEmpty()) {
                        IconButton(onClick = onClearHistory) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = "Clear history")
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (active == null && queued.isEmpty() && failed.isEmpty() && history.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .navigationBarsPadding(),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateView(
                    icon = Icons.Default.Compress,
                    title = "No compressions yet",
                    subtitle = "Open Large Videos or Browse Videos and tap Shrink on any video — you can queue multiple videos at once and watch progress here.",
                    action = {
                        GradientActionButton(
                            text = "Browse large videos",
                            leadingIcon = Icons.Outlined.Movie,
                            onClick = onOpenLargeVideos,
                            modifier = Modifier.fillMaxWidth(0.85f)
                        )
                    }
                )
            }
            return@Scaffold
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        ) {
            // Summary panel
            item(key = "compression_summary") {
                LuminousPanel(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "Smaller by",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.success,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            Formatters.formatBytes(state.totalCompressionReductionBytes),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (active != null || queued.isNotEmpty()) Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SummaryPill(
                                label = "In progress",
                                value = "${(if (active != null) 1 else 0) + queued.size}",
                                accent = ext.blue,
                                modifier = Modifier.weight(1f)
                            )
                            SummaryPill(
                                label = "Done",
                                value = "${history.size}",
                                accent = ext.success,
                                modifier = Modifier.weight(1f)
                            )
                            val estQueuedBytes = (listOfNotNull(active) + queued).sumOf { it.estimatedSavedBytes }
                            SummaryPill(
                                label = "Will save about",
                                value = Formatters.formatBytes(estQueuedBytes),
                                accent = ext.purple,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Active job
            if (active != null) {
                item(key = "sec_active") {
                    Text(
                        "Compressing now",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                item(key = "job_active_${active.id}") {
                    ActiveCompressionCard(
                        job = active,
                        onCancel = { onCancelJob(active.id) }
                    )
                }
            }

            // Waiting queue
            if (queued.isNotEmpty()) {
                item(key = "sec_queued") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Up next (${queued.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(onClick = onCancelAllQueued) {
                            Text("Clear queue", color = ext.danger)
                        }
                    }
                }
                itemsIndexed(queued, key = { _, j -> "q_${j.id}" }) { index, job ->
                    QueuedCompressionCard(
                        position = index + 1,
                        job = job,
                        onRemove = { onCancelJob(job.id) }
                    )
                }
            }

            // Failed / skipped
            if (failed.isNotEmpty()) {
                item(key = "sec_failed") {
                    Text(
                        "Skipped or failed (${failed.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(failed, key = { "f_${it.id}" }) { job ->
                    FailedCompressionCard(
                        job = job,
                        onDismiss = { onDismissFailed(job.id) }
                    )
                }
            }

            // Persisted completed compressed videos
            if (history.isNotEmpty()) {
                item(key = "sec_completed") {
                    Text(
                        "Compressed videos (${history.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (keepableIds.size >= 2) {
                    item(key = "keep_all") {
                        Button(
                            onClick = { confirmKeepAll = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("Keep all ${keepableIds.size} smaller copies")
                        }
                    }
                }
                items(history, key = { "h_${it.id}" }) { record ->
                    CompressedHistoryCard(
                        record = record,
                        status = statusFor(state, record),
                        onPlay = { compareRecord = record }
                    )
                }
            }
        }
    }

    if (confirmKeepAll) {
        AlertDialog(
            onDismissRequest = { confirmKeepAll = false },
            title = { Text("Keep ${keepableIds.size} smaller copies?") },
            text = {
                Text(
                    "Each smaller copy takes its original's place in the gallery, and the originals move to the " +
                        "30-day trash, so you can undo this. Favorites and protected videos are left out. Android may ask you to confirm."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmKeepAll = false
                    onKeepAllCompressedCopies(keepableIds)
                }) { Text("Keep all") }
            },
            dismissButton = { TextButton(onClick = { confirmKeepAll = false }) { Text("Cancel") } }
        )
    }

    compareRecord?.let { record ->
        val outputTrash = outputTrashEntry(state, record)
        val afterUri = if (outputTrash != null) "" else record.outputUri.ifBlank {
            if (record.outputPath.isNotBlank()) Uri.fromFile(File(record.outputPath)).toString() else ""
        }
        val trashEntry = state.activeTrash.firstOrNull(record::isOriginalIn)
        val beforeUri: String? = when {
            trashEntry?.holdingPath?.let { File(it).exists() } == true -> "file://${trashEntry.holdingPath}"
            trashEntry != null && trashEntry.uri.isNotBlank() -> trashEntry.uri
            // That entry now holds the smaller copy, so there is no "before" left to show.
            record.replacedInPlace -> null
            record.originalUri.isNotBlank() -> record.originalUri
            record.originalPath.isNotBlank() && File(record.originalPath).exists() -> "file://${record.originalPath}"
            else -> state.allItemsById[record.originalItemId]?.uri
        }

        val action = actionFor(state, record)
        val canDiscardOutput = record.originalItem != null && outputTrash == null && afterUri.isNotBlank() &&
            originalState(state, record) == OriginalState.AVAILABLE
        val mainAction = when (action) {
            SmallerCopyAction.KEEP -> ComparisonAction(
                label = "Keep smaller copy",
                onClick = { onKeepCompressedCopy(record.id) },
                confirmTitle = "Keep the smaller copy?",
                confirmText = "The original is backed up to the 30-day trash first. Then the smaller video takes its exact place in the gallery. You can undo this until the trash is emptied.",
                confirmLabel = "Keep"
            )
            SmallerCopyAction.UNDO_KEEP -> ComparisonAction(
                label = "Undo: restore original",
                onClick = { onUndoKeep(record.id) },
                confirmTitle = "Restore the original?",
                confirmText = "The original returns to its place in the gallery. " +
                    if (record.replacedInPlace) "The smaller copy stays in CleanSpace until you decide again."
                    else "Once that is verified, the smaller copy goes to the 30-day trash.",
                confirmLabel = "Restore"
            )
            SmallerCopyAction.SAVE_TO_GALLERY -> ComparisonAction("Save to gallery", { onSaveCompressedCopy(record.id) })
            SmallerCopyAction.RESTORE_COPY -> outputTrash?.let {
                ComparisonAction("Restore smaller copy", { onRestoreTrashEntry(it.id) })
            }
            SmallerCopyAction.RESTORE_ORIGINAL -> trashEntry?.let {
                ComparisonAction("Restore original", { onRestoreTrashEntry(it.id) })
            }
            SmallerCopyAction.NONE -> null
        }
        val note = when {
            action == SmallerCopyAction.UNDO_KEEP && trashEntry != null ->
                "Undo is possible for ${daysText(trashEntry.expiresAtMillis)}. Until then, the original still takes up " +
                    "${Formatters.formatBytes(record.originalBytes)}."
            outputTrash == null && record.isPrivateCopy -> "This copy is only in CleanSpace. Your gallery does not show it yet."
            else -> null
        }

        BeforeAfterVideoDialog(
            displayName = record.displayName,
            targetLabel = record.targetLabel,
            originalBytes = record.originalBytes,
            shrunkBytes = record.shrunkBytes,
            savedBytes = record.savedBytes,
            afterUri = afterUri,
            beforeUri = beforeUri,
            isHdrToneMapped = record.isHdrToneMapped,
            note = note,
            mainAction = mainAction,
            onDiscardOutput = if (canDiscardOutput) { { onDiscardCompressedCopy(record.id) } } else null,
            onDismiss = { compareRecord = null }
        )
    }
}

@Composable
private fun SummaryPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0D1B20).copy(alpha = 0.68f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ActiveCompressionCard(
    job: CompressionJob,
    onCancel: () -> Unit
) {
    val ext = CleanSpaceTheme.extended
    val pct = (job.progress * 100f).toInt().coerceIn(0, 100)

    CleanCard(
        containerColor = ext.panelTop.copy(alpha = 0.92f),
        borderColor = ext.success.copy(alpha = 0.50f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = Uri.parse(job.item.uri),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Compress,
                            contentDescription = null,
                            tint = ext.success,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        job.item.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${Formatters.formatBytes(job.originalBytes)} → ${job.target.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (job.estimatedSavedBytes > 0L) {
                        Text(
                            "Est. savings ~${Formatters.formatBytes(job.estimatedSavedBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.success,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                CompactTag(
                    text = "$pct%",
                    containerColor = ext.successContainer,
                    contentColor = ext.success
                )
            }

            LinearProgressIndicator(
                progress = { job.progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = ext.success,
                trackColor = Color(0xFF213C37),
                strokeCap = StrokeCap.Round
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Original stays safe until verification succeeds",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 34.dp)
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelMedium, color = ext.danger)
                }
            }
        }
    }
}

@Composable
private fun QueuedCompressionCard(
    position: Int,
    job: CompressionJob,
    onRemove: () -> Unit
) {
    val ext = CleanSpaceTheme.extended
    CleanCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = Uri.parse(job.item.uri),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompactTag(
                        text = "#$position",
                        containerColor = ext.blueContainer,
                        contentColor = ext.blue
                    )
                    Text(
                        job.item.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Outlined.HourglassTop,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        "${Formatters.formatBytes(job.originalBytes)} → ${job.target.label}" +
                            if (job.estimatedSavedBytes > 0L) " · save ~${Formatters.formatBytes(job.estimatedSavedBytes)}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Remove from queue",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun FailedCompressionCard(
    job: CompressionJob,
    onDismiss: () -> Unit
) {
    val ext = CleanSpaceTheme.extended
    CleanCard(
        containerColor = ext.warningContainer.copy(alpha = 0.65f),
        borderColor = ext.warning.copy(alpha = 0.40f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = ext.warning)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    job.item.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    job.errorMessage ?: "Could not compress; original kept.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Dismiss")
            }
        }
    }
}

@Composable
private fun CompressedHistoryCard(
    record: CompressedVideoRecord,
    status: String?,
    onPlay: () -> Unit
) {
    val ext = CleanSpaceTheme.extended
    val pctSaved = if (record.originalBytes > 0L) {
        ((record.savedBytes * 100L) / record.originalBytes).toInt().coerceIn(0, 99)
    } else 0
    val thumbUri = record.outputUri.ifBlank {
        if (record.outputPath.isNotBlank()) "file://${record.outputPath}" else ""
    }

    CleanCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onPlay)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                if (thumbUri.isNotBlank()) {
                    AsyncImage(
                        model = Uri.parse(thumbUri),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.58f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = "Play compressed video",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = ext.success,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        record.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    "${Formatters.formatBytes(record.originalBytes)} → ${Formatters.formatBytes(record.shrunkBytes)} · ${Formatters.formatDayMonth(record.completedAtMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CompactTag(
                        text = "$pctSaved% smaller",
                        containerColor = ext.successContainer,
                        contentColor = ext.success
                    )
                    CompactTag(
                        text = status ?: "Before / After",
                        containerColor = ext.purpleContainer,
                        contentColor = ext.purple
                    )
                }
            }
        }
    }
}

private fun outputTrashEntry(state: CleanSpaceUiState, record: CompressedVideoRecord): TrashEntry? =
    state.activeTrash.firstOrNull {
        it.itemId == record.outputItem?.id || (record.outputUri.isNotBlank() && it.uri == record.outputUri)
    }

private fun originalState(state: CleanSpaceUiState, record: CompressedVideoRecord): OriginalState {
    val original = state.allItemsById[record.originalItemId]
    return when {
        state.activeTrash.any(record::isOriginalIn) -> OriginalState.IN_TRASH
        // Before the list has loaded, a missing original means nothing.
        state.allItemsById.isEmpty() || record.originalItem == null -> OriginalState.UNKNOWN
        // A different size means that entry already holds a smaller copy, this one or another.
        original == null || original.isTrashed || original.sizeBytes != record.originalBytes -> OriginalState.MISSING
        else -> OriginalState.AVAILABLE
    }
}

private fun actionFor(state: CleanSpaceUiState, record: CompressedVideoRecord): SmallerCopyAction = smallerCopyAction(
    hasCopy = record.outputUri.isNotBlank() || record.outputPath.isNotBlank(),
    copyInTrash = outputTrashEntry(state, record) != null,
    copyIsPrivate = record.isPrivateCopy,
    original = originalState(state, record),
    originalKeptOnPurpose = state.allItemsById[record.originalItemId]?.isFavorite == true ||
        state.decisions[record.originalItemId]?.state == DecisionState.PROTECTED
)

/** What the list says about a copy that still needs a decision or can still be undone. */
private fun statusFor(state: CleanSpaceUiState, record: CompressedVideoRecord): String? {
    if (outputTrashEntry(state, record) != null) return "In trash"
    if (record.isPrivateCopy) return "Not in gallery yet"
    val original = state.activeTrash.firstOrNull(record::isOriginalIn) ?: return null
    return "Undo: ${daysText(original.expiresAtMillis)}"
}

private fun daysText(expiresAtMillis: Long): String {
    val days = daysLeft(expiresAtMillis, System.currentTimeMillis())
    return if (days == 1) "1 day" else "$days days"
}
