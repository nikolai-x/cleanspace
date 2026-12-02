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
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.personal.storagecleaner.data.db.TrashedHoldingEntity
import com.personal.storagecleaner.data.trash.MediaStoreTrashedItem
import com.personal.storagecleaner.ui.CleanerUiState
import com.personal.storagecleaner.ui.Formatters

private sealed interface PermanentEraseTarget {
    data class Holding(val items: List<TrashedHoldingEntity>) : PermanentEraseTarget
    data class MediaStore(val items: List<MediaStoreTrashedItem>) : PermanentEraseTarget
}

/**
 * Dedicated Built-In Trash & Restore Screen.
 * Surfaces BOTH Layer 1 (MediaStore 30-day Trash) and Layer 2 (/.CleanerTrash/)
 * with exact pending GB/MB, 1-tap restore, and permanent erasure gated behind
 * a second explicit warning dialog.
 */
@Composable
fun TrashRestoreScreen(
    state: CleanerUiState,
    onRefreshTrash: () -> Unit,
    onRestoreHoldingItems: (List<TrashedHoldingEntity>) -> Unit,
    onRestoreMediaStoreUris: (List<Uri>) -> Unit,
    onPermanentlyEraseHoldingItems: (List<TrashedHoldingEntity>) -> Unit,
    onPermanentlyEraseMediaStoreUris: (List<Uri>) -> Unit
) {
    var pendingErase by remember { mutableStateOf<PermanentEraseTarget?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Pending GB Summary Card across both layers
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pending in Trash: ${Formatters.formatBytes(state.totalTrashBytes)}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onRefreshTrash) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Trash")
                    }
                }
                Text(
                    text = "Layer 1 • Gallery MediaStore Trash: ${state.mediaStoreTrash.size} item(s) • ${Formatters.formatBytes(state.mediaStoreTrashBytes)}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Layer 2 • /.CleanerTrash/ Holding: ${state.holdingTrash.size} item(s) • ${Formatters.formatBytes(state.holdingTrashBytes)}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // --- Layer 1: Gallery MediaStore Trash ---
            item(key = "hdr_layer1") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Gallery Media Trash (${state.mediaStoreTrash.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "MediaStore 30-day auto-expiry (surfaced directly here even if Samsung Gallery hides it)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (state.mediaStoreTrash.isNotEmpty()) {
                item(key = "actions_layer1") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onRestoreMediaStoreUris(state.mediaStoreTrash.map { it.uri })
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Restore All")
                        }
                        OutlinedButton(
                            onClick = {
                                pendingErase = PermanentEraseTarget.MediaStore(state.mediaStoreTrash)
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("Empty Media Trash")
                        }
                    }
                }
                items(state.mediaStoreTrash, key = { "ms_${it.uri}" }) { item ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${Formatters.formatBytes(item.sizeBytes)} • MediaStore Trash",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onRestoreMediaStoreUris(listOf(item.uri)) }) {
                                Icon(
                                    imageVector = Icons.Default.RestoreFromTrash,
                                    contentDescription = "Restore"
                                )
                            }
                            IconButton(onClick = {
                                pendingErase = PermanentEraseTarget.MediaStore(listOf(item))
                            }) {
                                Icon(
                                    imageVector = Icons.Default.DeleteForever,
                                    contentDescription = "Permanently Erase",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            } else {
                item(key = "empty_layer1") {
                    Text(
                        text = "No Gallery items in MediaStore Trash.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item(key = "spacer_layers") { Spacer(modifier = Modifier.height(8.dp)) }

            // --- Layer 2: /.CleanerTrash/ Holding Folder ---
            item(key = "hdr_layer2") {
                Column {
                    Text(
                        text = "Non-Indexed Holding Trash (${state.holdingTrash.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Stored in /.CleanerTrash/ with original path metadata for 1-tap restore",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (state.holdingTrash.isNotEmpty()) {
                item(key = "actions_layer2") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onRestoreHoldingItems(state.holdingTrash) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Restore All")
                        }
                        OutlinedButton(
                            onClick = {
                                pendingErase = PermanentEraseTarget.Holding(state.holdingTrash)
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("Empty Holding Trash")
                        }
                    }
                }
                items(state.holdingTrash, key = { "hold_${it.trashId}" }) { item ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${Formatters.formatBytes(item.sizeBytes)} • From ${Formatters.shortFolderPath(item.originalPath)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onRestoreHoldingItems(listOf(item)) }) {
                                Icon(
                                    imageVector = Icons.Default.RestoreFromTrash,
                                    contentDescription = "Restore"
                                )
                            }
                            IconButton(onClick = {
                                pendingErase = PermanentEraseTarget.Holding(listOf(item))
                            }) {
                                Icon(
                                    imageVector = Icons.Default.DeleteForever,
                                    contentDescription = "Permanently Erase",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            } else {
                item(key = "empty_layer2") {
                    Text(
                        text = "No files in /.CleanerTrash/.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // Second Explicit Warning Dialog — Permanent Erasure ONLY exists here
    pendingErase?.let { target ->
        val (count, totalBytes) = when (target) {
            is PermanentEraseTarget.Holding -> target.items.size to target.items.sumOf { it.sizeBytes }
            is PermanentEraseTarget.MediaStore -> target.items.size to target.items.sumOf { it.sizeBytes }
        }
        AlertDialog(
            onDismissRequest = { pendingErase = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.DeleteForever,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Permanently erase $count item${if (count == 1) "" else "s"}?") },
            text = {
                Text(
                    text = "Permanently erase $count item${if (count == 1) "" else "s"} " +
                        "(${Formatters.formatBytes(totalBytes)})? This cannot be undone."
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingErase = null }) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when (target) {
                            is PermanentEraseTarget.Holding ->
                                onPermanentlyEraseHoldingItems(target.items)
                            is PermanentEraseTarget.MediaStore ->
                                onPermanentlyEraseMediaStoreUris(target.items.map { it.uri })
                        }
                        pendingErase = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Permanently Erase")
                }
            }
        )
    }
}
