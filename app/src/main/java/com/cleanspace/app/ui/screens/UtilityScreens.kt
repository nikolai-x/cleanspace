package com.cleanspace.app.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import com.cleanspace.app.ui.components.PillChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import com.cleanspace.app.ui.components.SoftButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.model.Sensitivity
import com.cleanspace.core.rules.PreventClutterDefaults

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApplyConfirmationSheet(
    state: CleanSpaceUiState,
    onDismiss: () -> Unit,
    onDeselectItems: (Collection<String>) -> Unit,
    onClearAll: () -> Unit,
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ext.panel,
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
                    Text("Selected files", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "${Formatters.itemCount(selectedItems.size)} · ${Formatters.formatBytes(totalBytes)}",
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
                        .heightIn(max = 420.dp)
                ) {
                        items(selectedItems, key = { "rev_${it.id}" }) { item ->
                            CleanCard(
                                containerColor = Color(0xFF22305C).copy(alpha = 0.9f),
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

            state.cloudTrashNotice?.let { notice ->
                CleanCard(
                    containerColor = ext.warningContainer.copy(alpha = 0.55f),
                ) {
                    Text(notice, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall)
                }
            }

            Text(
                "You can restore files from the trash for 30 days.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SoftButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    modifier = Modifier.weight(0.85f).heightIn(min = 48.dp)
                ) {
                    Text("Back")
                }
                Button(
                    onClick = onConfirmMoveToTrash,
                    enabled = selectedItems.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = Color.White
                    ),
                    shape = CircleShape,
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
                            Text("Still taking up space", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                Formatters.formatBytes(state.inTrashBytes),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (earliestExpiry != null) {
                                Text(
                                    "Deleted for good from ${Formatters.formatDayMonth(earliestExpiry)}",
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
                            SoftButton(
                                onClick = { onRestoreEntries(active.map { it.id }) },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Restore all")
                            }
                            Button(
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = Color.White),
                                shape = CircleShape,
                                onClick = { confirmEmptyIds = active.map { it.id } },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Empty trash")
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
                                    "${Formatters.itemCount(entries.size)} · ${Formatters.formatBytes(entries.sumOf { it.sizeBytes })}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                // A single file already has the same two actions on its own row.
                                if (entries.size > 1) {
                                    TextButton(onClick = { onRestoreEntries(entries.map { it.id }) }) {
                                        Text("Restore these")
                                    }
                                    TextButton(onClick = { confirmEmptyIds = entries.map { it.id } }) {
                                        Text("Delete these", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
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
                                        Text(
                                            entry.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${Formatters.formatBytes(entry.sizeBytes)} · until ${Formatters.formatShortDate(entry.expiresAtMillis)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(onClick = { onRestoreEntries(listOf(entry.id)) }) {
                                        Text("Restore")
                                    }
                                    IconButton(onClick = { confirmEmptyIds = listOf(entry.id) }) {
                                        Icon(
                                            Icons.Default.DeleteForever,
                                            contentDescription = "Delete ${entry.displayName} permanently",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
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
        val chosen = active.filter { it.id in ids }
        val bytes = chosen.sumOf { it.sizeBytes }
        val what = chosen.singleOrNull()?.displayName ?: Formatters.itemCount(ids.size)
        AlertDialog(
            onDismissRequest = { confirmEmptyIds = null },
            title = { Text("Permanently delete $what?") },
            text = {
                Text("This permanently frees ${Formatters.formatBytes(bytes)} and cannot be undone.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = Color.White),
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
                                    "${Formatters.formatShortDate(batch.createdAtMillis)} · ${Formatters.itemCount(batch.itemCount)} · ${Formatters.formatBytes(batch.totalBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                CompactTag(
                                    text = when (batch.status) {
                                        BatchStatus.ACTIVE -> "In trash"
                                        BatchStatus.PARTIALLY_RESTORED -> "Partly restored"
                                        BatchStatus.RESTORED -> "Restored"
                                        BatchStatus.EMPTIED -> "Deleted for good"
                                        BatchStatus.EXPIRED -> "Deleted after 30 days"
                                    }
                                )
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
                    Text("How much to suggest", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Broad suggests more to look through (recommended). Strict only suggests clear cases.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Sensitivity.entries.forEach { s ->
                            PillChip(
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
                            Text("Look in hidden folders", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (BuildConfig.IS_FULL_FLAVOR) "WhatsApp and Telegram are always included." else "Folders that apps hide from your gallery.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.settings.includeHiddenFolders,
                            onCheckedChange = onSetHiddenFolders
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Find copies in different folders", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "When off, the same photo saved in two folders is not suggested.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.settings.includeCrossFolderDuplicates,
                            onCheckedChange = onSetCrossFolderDuplicates
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Monthly cleanup reminder", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "One notification a month.",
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
                    Text("Your keep and skip choices", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SoftButton(
                            onClick = onExportDecisions,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Save to file")
                        }
                        SoftButton(
                            onClick = onImportDecisions,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Load from file")
                        }
                    }
                }
            }

            CleanCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Help", style = MaterialTheme.typography.titleMedium)
                    SoftButton(
                        onClick = onOpenSetup,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Permissions and cloud backup")
                    }
                    SoftButton(
                        onClick = onOpenCrashLog,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Problem log")
                    }
                }
            }

            Text(
                "CleanSpace ${BuildConfig.VERSION_NAME} · Works offline",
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
                title = { Text("Problem log", style = MaterialTheme.typography.titleLarge) },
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
                text = crashLog ?: "No problems recorded.",
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
