package com.personal.storagecleaner.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VideoSettings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.personal.storagecleaner.ui.Formatters
import com.personal.storagecleaner.video.VideoShrinkCandidate
import com.personal.storagecleaner.video.VideoShrinkJobState
import java.io.File

/**
 * Phase 2: Foreground Video Shrinker Screen.
 * - Prominent Google Photos cloud storage warning (Pre-Flight Check #3)
 * - S23 HDR10+ OpenGL tone-mapping toggle (Pre-Flight Check #2)
 * - Projected savings list (e.g., "420 MB 4K -> ~96 MB 1080p HEVC")
 * - Live Foreground Service progress card
 * - 5-second side-by-side quality preview before staging original for Trash
 */
@Composable
fun VideoShrinkScreen(
    candidates: List<VideoShrinkCandidate>,
    jobState: VideoShrinkJobState,
    stagedKeys: Set<String>,
    onStartShrink: (fileKey: String, toneMapHdrToSdr: Boolean) -> Unit,
    onCancelShrink: () -> Unit,
    onStageOriginalForTrash: (fileKey: String) -> Unit,
    onDismissCompleted: () -> Unit
) {
    var toneMapHdrToSdr by remember { mutableStateOf(true) }
    var previewPair by remember { mutableStateOf<Pair<String, String>?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Pre-Flight Check #3: Mandatory Google Photos Cloud Storage Warning
        item(key = "cloud_warning") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudQueue,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Cloud Storage Notice (Google Photos)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = "Google Photos treats the shrunk HEVC file as a NEW item, so cloud storage will increase unless you also remove the original from cloud backup.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        // Pre-Flight Check #2: Galaxy S23 HDR10+ Handling Toggle
        item(key = "hdr_toggle") {
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "S23 HDR10+ Safe Tone-Mapping",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "If an S23 HDR10+ clip is detected, OpenGL tone-maps it to SDR so colors never wash out. Turn off to keep raw HDR metadata.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = toneMapHdrToSdr,
                        onCheckedChange = { toneMapHdrToSdr = it }
                    )
                }
            }
        }

        // Active / Completed / Failed Foreground Service Status Card
        when (jobState) {
            is VideoShrinkJobState.Idle -> Unit
            is VideoShrinkJobState.Running -> {
                item(key = "job_running") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Shrinking: ${jobState.displayName} (${jobState.progressPercent}%)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Foreground Service active • ${jobState.hdrStrategyLabel}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            LinearProgressIndicator(
                                progress = { jobState.progressPercent / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                            TextButton(onClick = onCancelShrink) {
                                Text("Cancel Encode")
                            }
                        }
                    }
                }
            }

            is VideoShrinkJobState.Completed -> {
                item(key = "job_completed") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Shrink Complete — Preview Before Trashing Original",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${Formatters.formatBytes(jobState.originalBytes)} → ${Formatters.formatBytes(jobState.shrunkBytes)} " +
                                    "(Saved ${Formatters.formatBytes(jobState.actualSavingsBytes)})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Capture date preserved: ${if (jobState.metadataPreserved) "Yes" else "Check Gallery"} • ${jobState.hdrStrategyLabel}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        previewPair = jobState.originalFile.absolutePath to jobState.shrunkFilePath
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                    Text("5s Preview")
                                }
                                Button(
                                    onClick = { onStageOriginalForTrash(jobState.originalFile.fileKey) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        if (jobState.originalFile.fileKey in stagedKeys) "Original Staged"
                                        else "Stage Original"
                                    )
                                }
                            }
                            TextButton(onClick = onDismissCompleted) {
                                Text("Dismiss")
                            }
                        }
                    }
                }
            }

            is VideoShrinkJobState.Failed -> {
                item(key = "job_failed") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Shrink failed: ${jobState.displayName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(jobState.message, style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = onDismissCompleted) { Text("Dismiss") }
                        }
                    }
                }
            }
        }

        // Projected Savings List
        item(key = "hdr_candidates") {
            val totalProjectedSavings = candidates.sumOf { it.projectedSavingsBytes }
            Text(
                text = "Large Videos (${candidates.size}) • Est. Savings ${Formatters.formatBytes(totalProjectedSavings)}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (candidates.isEmpty()) {
            item(key = "no_videos") {
                Text(
                    text = "No videos above your large-video threshold. Adjust the threshold in Settings to see smaller clips.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(candidates, key = { it.file.fileKey }) { candidate ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = candidate.file.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${Formatters.formatBytes(candidate.file.sizeBytes)} ${candidate.resolutionLabel} → " +
                                "~${Formatters.formatBytes(candidate.projectedShrunkBytes)} 1080p HEVC",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "${Formatters.shortFolderPath(candidate.file.parentFolderPath)} • ${Formatters.formatAge(candidate.file.dateTakenMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { onStartShrink(candidate.file.fileKey, toneMapHdrToSdr) },
                            enabled = jobState !is VideoShrinkJobState.Running,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.VideoSettings, contentDescription = null)
                            Text("  Shrink to 1080p HEVC (Keep Original)")
                        }
                    }
                }
            }
        }
    }

    // 5-Second Quality Preview Dialog (Original vs Shrunk toggle)
    previewPair?.let { (originalPath, shrunkPath) ->
        FiveSecondQualityPreviewDialog(
            originalPath = originalPath,
            shrunkPath = shrunkPath,
            onDismiss = { previewPair = null }
        )
    }
}

@Composable
private fun FiveSecondQualityPreviewDialog(
    originalPath: String,
    shrunkPath: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var showShrunk by remember { mutableStateOf(true) }
    val activePath = if (showShrunk) shrunkPath else originalPath

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = ExoPlayer.REPEAT_MODE_ONE
            playWhenReady = true
        }
    }

    DisposableEffect(activePath) {
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.fromFile(File(activePath)))
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(0L)
                    .setEndPositionMs(5_000L)
                    .build()
            )
            .build()
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        onDispose { }
    }

    DisposableEffect(Unit) {
        onDispose { exoPlayer.release() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (showShrunk) "5s Preview: Shrunk 1080p HEVC" else "5s Preview: Original Video")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showShrunk = false },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Original")
                    }
                    Button(
                        onClick = { showShrunk = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Shrunk HEVC")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close Preview")
            }
        }
    )
}
