package com.cleanspace.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cleanspace.app.ui.Formatters
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.ports.ShrinkTarget
import com.cleanspace.core.rules.VideoCompressionEstimator

private data class ResolutionGroup(val label: String, val rank: Int, val items: List<MediaItem>)

private fun resolutionGroupOf(item: MediaItem): Pair<String, Int> {
    val shortSide = minOf(item.width, item.height)
    return when {
        shortSide <= 0 -> "Unknown resolution" to 0
        shortSide >= 2000 -> "4K" to 5
        shortSide >= 1300 -> "1440p" to 4
        shortSide >= 1000 -> "1080p" to 3
        shortSide >= 700 -> "720p" to 2
        else -> "480p or lower" to 1
    }
}

/**
 * Lets the user choose how to compress a multi-video selection. Videos are grouped by resolution
 * so each group can get its own target (e.g. 4K -> 1080p, 1080p -> 720p).
 * [onConfirm] receives one (videos, target) pair per group; a null target means "best for each video".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchCompressDialog(
    videos: List<MediaItem>,
    onConfirm: (List<Pair<List<MediaItem>, ShrinkTarget?>>) -> Unit,
    onDismiss: () -> Unit
) {
    val groups = remember(videos) {
        videos.groupBy { resolutionGroupOf(it) }
            .map { (key, items) -> ResolutionGroup(key.first, key.second, items) }
            .sortedByDescending { it.rank }
    }
    // null value = recommended per video
    val choices = remember(groups) { mutableStateMapOf<String, ShrinkTarget?>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Compress ${videos.size} video${if (videos.size == 1) "" else "s"}") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (groups.size > 1) {
                    Text(
                        "Your selection has different resolutions. Choose how to compress each group.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                groups.forEach { group ->
                    val selected = choices[group.label]
                    val totalBytes = group.items.sumOf { it.sizeBytes }
                    val saved = group.items.sumOf { item ->
                        VideoCompressionEstimator.estimate(item, selected ?: VideoCompressionEstimator.recommendedTarget(item))
                            .estimatedSavedBytes.coerceAtLeast(0L)
                    }
                    val maxShort = group.items.maxOf { minOf(it.width, it.height) }
                    val options = ShrinkTarget.entries.filter {
                        it != ShrinkTarget.ORIGINAL && (maxShort <= 0 || it.heightPx <= maxShort || it == ShrinkTarget.P480)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "${group.label} · ${group.items.size} video${if (group.items.size == 1) "" else "s"} · ${Formatters.formatBytes(totalBytes)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = selected == null,
                                onClick = { choices[group.label] = null },
                                label = { Text("Best") }
                            )
                            options.forEach { target ->
                                FilterChip(
                                    selected = selected == target,
                                    onClick = { choices[group.label] = target },
                                    label = { Text(target.label.removeSuffix(" HEVC")) }
                                )
                            }
                        }
                        Text(
                            "Saves about ${Formatters.formatBytes(saved)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    "Originals are kept until you compare and choose which to keep.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onConfirm(groups.map { it.items to choices[it.label] })
            }) { Text("Compress") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
