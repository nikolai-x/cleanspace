package com.personal.storagecleaner.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ShoppingCartCheckout
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.personal.storagecleaner.data.db.FileCategory
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.data.db.TrashLayer
import com.personal.storagecleaner.ui.Formatters

/**
 * GATE 1 — Persistent Bottom Staging Cart.
 * Zero files change while browsing; items only collect here until Review & Apply.
 */
@Composable
fun StagingCartBar(
    stagedCount: Int,
    stagedTotalBytes: Long,
    onReviewAndApply: () -> Unit,
    onClearCart: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (stagedCount <= 0) return

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$stagedCount item${if (stagedCount == 1) "" else "s"} • ${Formatters.formatBytes(stagedTotalBytes)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "Staged only • No files modified yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
            TextButton(onClick = onClearCart) {
                Text("Clear")
            }
            Spacer(modifier = Modifier.width(4.dp))
            Button(onClick = onReviewAndApply) {
                Icon(
                    imageVector = Icons.Default.ShoppingCartCheckout,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Review & Apply")
            }
        }
    }
}

/**
 * GATE 2 — The Final Manifest.
 * Categorized breakdown where every group expands so individual files can be unchecked.
 */
@Composable
fun FinalManifestDialog(
    stagedFiles: List<FileRecordEntity>,
    onUnstageFile: (String) -> Unit,
    onDismiss: () -> Unit,
    onProceedToGate3: () -> Unit
) {
    val grouped = remember(stagedFiles) {
        stagedFiles.groupBy { it.category }.entries
            .sortedByDescending { entry -> entry.value.sumOf { it.sizeBytes } }
    }
    val expandedMap = remember { mutableStateMapOf<FileCategory, Boolean>() }
    val totalBytes = stagedFiles.sumOf { it.sizeBytes }
    val mediaCount = stagedFiles.count { it.trashLayer == TrashLayer.MEDIA_STORE }
    val holdingCount = stagedFiles.count { it.trashLayer == TrashLayer.HOLDING_FOLDER }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Final Manifest (Gate 2)")
                Text(
                    text = "${stagedFiles.size} items • ${Formatters.formatBytes(totalBytes)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Gallery Media → MediaStore Trash ($mediaCount) • Non-Indexed → /.CleanerTrash/ ($holdingCount)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider()
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                ) {
                    grouped.forEach { (category, files) ->
                        val isExpanded = expandedMap[category] ?: true
                        val groupBytes = files.sumOf { it.sizeBytes }
                        item(key = "header_${category.name}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { expandedMap[category] = !isExpanded }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${category.name.replace('_', ' ')} (${files.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = Formatters.formatBytes(groupBytes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = if (isExpanded) "Collapse" else "Expand"
                                )
                            }
                        }
                        if (isExpanded) {
                            items(files, key = { it.fileKey }) { file ->
                                AnimatedVisibility(visible = true) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = true,
                                            onCheckedChange = { checked ->
                                                if (!checked) onUnstageFile(file.fileKey)
                                            }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = file.displayName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val layerLabel = if (file.trashLayer == TrashLayer.MEDIA_STORE) {
                                                "MediaStore Trash"
                                            } else {
                                                "/.CleanerTrash/"
                                            }
                                            Text(
                                                text = "${Formatters.formatBytes(file.sizeBytes)} • ${Formatters.shortFolderPath(file.parentFolderPath)} • $layerLabel",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "div_${category.name}") { HorizontalDivider() }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Back")
            }
        },
        confirmButton = {
            Button(
                onClick = onProceedToGate3,
                enabled = stagedFiles.isNotEmpty()
            ) {
                Text("Apply (${stagedFiles.size})")
            }
        }
    )
}

/**
 * GATE 3 — Explicit "Are You Sure?" Confirmation Prompt.
 * Uses explicit verbs ("Move to Trash" / "Cancel") and states exact count & size.
 */
@Composable
fun ExplicitConfirmTrashDialog(
    stagedFiles: List<FileRecordEntity>,
    onCancel: () -> Unit,
    onConfirmMoveToTrash: () -> Unit
) {
    val totalBytes = stagedFiles.sumOf { it.sizeBytes }
    val mediaStoreCount = stagedFiles.count { it.trashLayer == TrashLayer.MEDIA_STORE }
    val holdingCount = stagedFiles.count { it.trashLayer == TrashLayer.HOLDING_FOLDER }

    AlertDialog(
        onDismissRequest = onCancel,
        icon = {
            Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Are you sure?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Move ${stagedFiles.size} item${if (stagedFiles.size == 1) "" else "s"} " +
                        "(${Formatters.formatBytes(totalBytes)}) to reversible Trash?",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Nothing is permanently deleted here. You can restore any item from the Trash & Restore tab.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (mediaStoreCount > 0) {
                    Text(
                        text = "• $mediaStoreCount Gallery item(s) will trigger Android's native system confirmation popup (extra OS lock).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (holdingCount > 0) {
                    Text(
                        text = "• $holdingCount non-indexed file(s) will move to /.CleanerTrash/ with original paths preserved.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text("Cancel")
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmMoveToTrash,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Text("Move to Trash")
            }
        }
    )
}
