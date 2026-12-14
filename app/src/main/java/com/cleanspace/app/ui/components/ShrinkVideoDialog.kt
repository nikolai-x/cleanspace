package com.cleanspace.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cleanspace.app.ui.Formatters
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.ports.ShrinkTarget
import com.cleanspace.core.rules.VideoCompressionEstimate
import com.cleanspace.core.rules.VideoCompressionEstimator
import com.cleanspace.platform.compressor.AndroidCompressor
import java.util.Locale

@Composable
fun ShrinkVideoDialog(
    video: MediaItem,
    isQueueBusy: Boolean = false,
    onDismiss: () -> Unit,
    onConfirmShrink: (ShrinkTarget) -> Unit
) {
    val ext = CleanSpaceTheme.extended
    val appContext = LocalContext.current.applicationContext
    val compressor = remember(appContext) { AndroidCompressor(appContext) }
    var inspected by remember(video) { mutableStateOf<Pair<MediaItem, Double?>?>(null) }
    LaunchedEffect(video, compressor) {
        inspected = compressor.readEstimateInput(video)
    }
    val source = inspected?.first ?: video
    val measuredFps = inspected?.second
    val checkingMetadata = inspected == null
    val recommended = remember(source) { VideoCompressionEstimator.recommendedTarget(source) }
    val estimates = remember(source, measuredFps) {
        VideoCompressionEstimator.estimateAllTargets(source, measuredFps ?: 30.0)
    }
    var selectedTarget by remember(video.id) { mutableStateOf<ShrinkTarget?>(null) }
    val selectedEstimate = estimates.firstOrNull { it.target == selectedTarget } ?: estimates.first { it.target == recommended }
    val chosen = selectedEstimate.target

    val resolutionTag = remember(source) {
        val shortSide = minOf(source.width, source.height)
        when {
            shortSide >= 2160 -> "4K"
            shortSide >= 1440 -> "1440p"
            shortSide >= 1080 -> "1080p"
            shortSide >= 720 -> "720p"
            shortSide > 0 -> "${shortSide}p"
            else -> null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.panelMid,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Compress, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Shrink video", style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = video.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("Original: ${Formatters.formatBytes(video.sizeBytes)}")
                            resolutionTag?.let { append(" · $it") }
                            if (source.durationMillis > 0L) append(" · ${Formatters.formatDuration(source.durationMillis)}")
                            measuredFps?.let { fps -> append(" / ${String.format(Locale.US, "%.0f", fps)} fps") }
                            selectedEstimate.originalBitrateMbps?.let {
                                append(" · ${String.format(Locale.US, "%.1f", it)} Mbps")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                estimates.forEach { est ->
                    ShrinkOptionCard(
                        estimate = est,
                        isSelected = est.target == chosen,
                        isRecommended = est.target == recommended,
                        onClick = { selectedTarget = est.target }
                    )
                }

                Text(
                    if (checkingMetadata) {
                        "Checking the video's frame rate..."
                    } else if (selectedEstimate.likelyWorthwhile) {
                        "Estimated size ${Formatters.formatBytes(selectedEstimate.minOutputBytes)} to ${Formatters.formatBytes(selectedEstimate.maxOutputBytes)}."
                    } else {
                        "This setting may save very little. CleanSpace saves a copy only when it is at least 15% smaller."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Compare both versions in Compressions before deciding whether to trash the original.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmShrink(chosen) },
                enabled = !checkingMetadata,
                shape = RoundedCornerShape(12.dp)
            ) {
                val verb = if (isQueueBusy) "Add to queue" else "Shrink"
                Text(
                    if (selectedEstimate.likelyWorthwhile) {
                        "$verb · Save ~${Formatters.formatBytes(selectedEstimate.estimatedSavedBytes)}"
                    } else {
                        if (isQueueBusy) "Queue ${chosen.label}" else "Try ${chosen.label}"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ShrinkOptionCard(
    estimate: VideoCompressionEstimate,
    isSelected: Boolean,
    isRecommended: Boolean,
    onClick: () -> Unit
) {
    val ext = CleanSpaceTheme.extended
    val keepFraction = if (estimate.originalBytes > 0L) {
        (estimate.estimatedOutputBytes.toFloat() / estimate.originalBytes.toFloat()).coerceIn(0.05f, 1f)
    } else 1f

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else ext.cardBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isSelected) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val label = if (estimate.target == ShrinkTarget.ORIGINAL) estimate.target.label else "Up to ${estimate.target.label}"
                        Text(label, style = MaterialTheme.typography.titleSmall)
                        if (isRecommended) {
                            CompactTag(
                                text = "Default",
                                containerColor = ext.successContainer,
                                contentColor = ext.success
                            )
                        }
                    }
                    Text(
                        estimate.target.note,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "~${Formatters.formatBytes(estimate.estimatedOutputBytes)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (estimate.likelyWorthwhile) {
                            "Save ~${estimate.estimatedSavedPercent}%"
                        } else {
                            "Minimal"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (estimate.likelyWorthwhile) ext.success else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Mini visual before/after size bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(keepFraction)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (estimate.likelyWorthwhile) ext.success else MaterialTheme.colorScheme.outline)
                    )
                }
                Text(
                    text = if (estimate.likelyWorthwhile) {
                        "-${Formatters.formatBytes(estimate.estimatedSavedBytes)}"
                    } else {
                        "< 15% saved"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (estimate.likelyWorthwhile) ext.success else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun CompressionSavingsBanner(
    shrinkableCount: Int,
    estimatedSavedBytes: Long,
    modifier: Modifier = Modifier
) {
    if (shrinkableCount <= 0 || estimatedSavedBytes <= 0L) return
    val ext = CleanSpaceTheme.extended

    CleanCard(
        containerColor = ext.successContainer.copy(alpha = 0.55f),
        borderColor = ext.success.copy(alpha = 0.35f),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ext.success.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Compress,
                    contentDescription = null,
                    tint = ext.success,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Compress without deleting",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Shrinking $shrinkableCount ${if (shrinkableCount == 1) "video" else "videos"} can save roughly ${Formatters.formatBytes(estimatedSavedBytes)} while keeping every clip.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            CompactTag(
                text = "~${Formatters.formatBytes(estimatedSavedBytes)}",
                containerColor = ext.successContainer,
                contentColor = ext.success
            )
        }
    }
}
