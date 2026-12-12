package com.cleanspace.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cleanspace.app.BuildConfig
import com.cleanspace.app.ui.CleanSpaceUiState
import com.cleanspace.app.ui.Formatters
import com.cleanspace.app.ui.components.CleanCard
import com.cleanspace.app.ui.components.CompactTag
import com.cleanspace.app.ui.components.EmptyStateView
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.BatchStatus
import com.cleanspace.core.model.CloudTestOutcome
import com.cleanspace.core.model.Sensitivity
import com.cleanspace.core.rules.PreventClutterDefaults

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApplyConfirmationSheet(
    state: CleanSpaceUiState,
    onDismiss: () -> Unit,
    onConfirmMoveToTrash: () -> Unit
) {
    val selectedItems = state.selectedForRemoval.mapNotNull { state.allItemsById[it] }
    val totalBytes = selectedItems.sumOf { it.sizeBytes }
    val ext = CleanSpaceTheme.extended

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Move to 30-day trash?", style = MaterialTheme.typography.headlineSmall)
            Text(
                "${selectedItems.size} items · ${Formatters.formatBytes(totalBytes)}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Items go to trash first so you can restore anything within 30 days. Nothing is permanently deleted until you empty the trash.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!state.settings.cloudTestWarningShown && state.settings.cloudTestOutcome != CloudTestOutcome.NOT_TESTED) {
                val msg = when (state.settings.cloudTestOutcome) {
                    CloudTestOutcome.DELETES_CLOUD_TOO ->
                        "Cloud reminder: your setup test showed deleting on this phone also removes cloud copies."
                    CloudTestOutcome.PHONE_ONLY ->
                        "Cloud reminder: your setup test showed deleting on this phone keeps cloud copies."
                    else -> null
                }
                if (msg != null) {
                    CleanCard(
                        containerColor = ext.warningContainer.copy(alpha = 0.55f),
                        borderColor = ext.warning.copy(alpha = 0.35f)
                    ) {
                        Text(msg, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = onConfirmMoveToTrash,
                    enabled = selectedItems.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Move to trash")
                }
            }
            Spacer(Modifier.height(16.dp))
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
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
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
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BiggestAppsScreen(
    state: CleanSpaceUiState,
    onBack: () -> Unit,
    onRequestUsageAccess: () -> Unit,
    onOpenAppStorage: (String) -> Unit
) {
    val apps = state.snapshot?.appUsageItems.orEmpty()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Biggest apps", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (!state.hasUsagePermission) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyStateView(
                    icon = Icons.Outlined.Apps,
                    title = "Usage Access needed",
                    subtitle = "Android requires Usage Access to read app sizes and last-opened dates. CleanSpace is read-only here and opens each app's storage screen.",
                    action = {
                        Button(onClick = onRequestUsageAccess, shape = RoundedCornerShape(12.dp)) {
                            Text("Grant Usage Access")
                        }
                    }
                )
            }
        } else if (apps.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyStateView(
                    icon = Icons.Outlined.Apps,
                    title = "Loading app storage…",
                    subtitle = "Reading installed app sizes from Android."
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize().padding(padding)
            ) {
                items(apps, key = { it.packageName }) { app ->
                    CleanCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(app.appName, style = MaterialTheme.typography.titleSmall)
                                    val lastUsed = app.lastOpenedMillis?.let { "Last opened ${Formatters.formatShortDate(it)}" }
                                        ?: "Last opened unknown"
                                    Text(lastUsed, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(Formatters.formatBytes(app.totalBytes), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            if (app.chips.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    app.chips.forEach { chip -> CompactTag(text = chip) }
                                }
                            }
                            app.storageHint?.let { hint ->
                                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                            OutlinedButton(
                                onClick = { onOpenAppStorage(app.packageName) },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Open storage settings")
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
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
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
    onSetMonthlyReminder: (Boolean) -> Unit,
    onExportDecisions: () -> Unit,
    onImportDecisions: () -> Unit,
    onOpenCrashLog: () -> Unit,
    onOpenSetup: () -> Unit
) {
    val ext = CleanSpaceTheme.extended
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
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
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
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
