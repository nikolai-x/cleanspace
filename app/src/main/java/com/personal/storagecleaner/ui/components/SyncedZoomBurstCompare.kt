package com.personal.storagecleaner.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.personal.storagecleaner.domain.phase3.BurstGroup
import com.personal.storagecleaner.ui.Formatters
import java.io.File

/**
 * High-Speed Decision UI: Synced Zoom Compare (Bursts).
 * Pinching to zoom or panning on one photo keeps the EXACT same scale and offset
 * as you tap across the bottom filmstrip—so you can inspect faces/sharpness in 1-2 seconds.
 */
@Composable
fun SyncedZoomBurstCompareDialog(
    burst: BurstGroup,
    stagedKeys: Set<String>,
    onToggleStage: (String) -> Unit,
    onStageAllRejects: () -> Unit,
    onProtectForever: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val photos = burst.allPhotos
    var selectedIndex by remember { mutableIntStateOf(0) }
    var syncedScale by remember { mutableFloatStateOf(1f) }
    var syncedOffset by remember { mutableStateOf(Offset.Zero) }

    val active = photos[selectedIndex.coerceIn(photos.indices)]
    val isActiveStaged = active.file.fileKey in stagedKeys

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Burst Compare (${selectedIndex + 1}/${photos.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Synced Zoom: ${String.format("%.1fx", syncedScale)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = {
                            syncedScale = 1f
                            syncedOffset = Offset.Zero
                        }
                    ) {
                        Icon(Icons.Default.ZoomOutMap, contentDescription = "Reset Zoom")
                    }
                }

                // Large Synced-Zoom Preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(Color.Black)
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (syncedScale * zoom).coerceIn(1f, 6f)
                                syncedScale = nextScale
                                syncedOffset = if (nextScale > 1f) {
                                    syncedOffset + pan
                                } else {
                                    Offset.Zero
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = File(active.file.absolutePath),
                        contentDescription = active.file.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = syncedScale,
                                scaleY = syncedScale,
                                translationX = syncedOffset.x,
                                translationY = syncedOffset.y
                            )
                    )

                    // Plain-English Reason Chip overlay
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AssistChip(
                            onClick = {},
                            leadingIcon = if (active.isBestShot) {
                                { Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            label = { Text(active.reasonLabel) }
                        )
                    }
                }

                // Active photo controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = isActiveStaged,
                            onCheckedChange = { onToggleStage(active.file.fileKey) }
                        )
                        Column {
                            Text(
                                text = if (isActiveStaged) "Staged for Trash" else "Keep",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = Formatters.formatBytes(active.file.sizeBytes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(onClick = { onProtectForever(active.file.fileKey) }) {
                            Icon(Icons.Default.Lock, contentDescription = "Protect Forever")
                        }
                        Button(onClick = onStageAllRejects) {
                            Text("Stage ${burst.rejects.size} Rejects")
                        }
                    }
                }

                // Bottom Filmstrip (tapping keeps syncedScale + syncedOffset!)
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(photos, key = { _, item -> item.file.fileKey }) { index, photo ->
                        val isSelected = index == selectedIndex
                        val isStaged = photo.file.fileKey in stagedKeys
                        val borderColor = when {
                            isSelected -> MaterialTheme.colorScheme.primary
                            photo.isBestShot -> Color(0xFF2E7D32)
                            isStaged -> MaterialTheme.colorScheme.error
                            else -> Color.Transparent
                        }
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(3.dp, borderColor, RoundedCornerShape(8.dp))
                                .clickable { selectedIndex = index }
                        ) {
                            AsyncImage(
                                model = File(photo.file.absolutePath),
                                contentDescription = photo.file.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (photo.isBestShot) {
                                Surface(
                                    color = Color(0xCC2E7D32),
                                    modifier = Modifier.align(Alignment.TopStart)
                                ) {
                                    Text(
                                        text = "BEST",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            } else if (isStaged) {
                                Surface(
                                    color = Color(0xCCBA1A1A),
                                    modifier = Modifier.align(Alignment.BottomEnd)
                                ) {
                                    Text(
                                        text = "TRASH",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}
