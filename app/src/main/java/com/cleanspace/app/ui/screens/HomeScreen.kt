package com.cleanspace.app.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cleanspace.app.ui.AppScreen
import com.cleanspace.app.ui.CleanSpaceUiState
import com.cleanspace.app.ui.Formatters
import com.cleanspace.core.model.CardSummary
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.MonthSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: CleanSpaceUiState,
    onSelectTab: (Int) -> Unit,
    onQuickScan: () -> Unit,
    onContinueGuided: () -> Unit,
    onOpenCard: (CleanupCard) -> Unit,
    onOpenMonth: (String) -> Unit,
    onToggleMonthSort: () -> Unit,
    onToggleNewOnly: (Boolean) -> Unit,
    onNavigate: (AppScreen) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("CleanSpace") },
                actions = {
                    IconButton(onClick = onQuickScan) {
                        Icon(Icons.Default.Refresh, contentDescription = "Rescan")
                    }
                    IconButton(onClick = { onNavigate(AppScreen.Trash) }) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Trash")
                    }
                    IconButton(onClick = { onNavigate(AppScreen.History) }) {
                        Icon(Icons.Default.History, contentDescription = "History")
                    }
                    IconButton(onClick = { onNavigate(AppScreen.Settings) }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (state.isScanning) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            TabRow(selectedTabIndex = state.homeTab) {
                Tab(
                    selected = state.homeTab == 0,
                    onClick = { onSelectTab(0) },
                    text = { Text("By type") }
                )
                Tab(
                    selected = state.homeTab == 1,
                    onClick = { onSelectTab(1) },
                    text = { Text("By month") }
                )
            }

            if (state.homeTab == 0) {
                ByTypeTab(
                    state = state,
                    onContinueGuided = onContinueGuided,
                    onOpenCard = onOpenCard,
                    onToggleNewOnly = onToggleNewOnly,
                    onNavigate = onNavigate
                )
            } else {
                ByMonthTab(
                    state = state,
                    onOpenMonth = onOpenMonth,
                    onToggleSort = onToggleMonthSort
                )
            }
        }
    }
}

@Composable
private fun ByTypeTab(
    state: CleanSpaceUiState,
    onContinueGuided: () -> Unit,
    onOpenCard: (CleanupCard) -> Unit,
    onToggleNewOnly: (Boolean) -> Unit,
    onNavigate: (AppScreen) -> Unit
) {
    val cards = state.snapshot?.cardSummaries.orEmpty()
    val skippedCount = state.snapshot?.skippedItemIds?.size ?: 0

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Honest Progress & Continue card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "${state.overallProgressPercent}% · Freed ${Formatters.formatBytes(state.permanentlyFreedBytes)} · ${Formatters.formatBytes(state.inTrashBytes)} in trash",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    LinearProgressIndicator(
                        progress = { state.overallProgressPercent / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (state.allStepsDone && !state.newSinceLastCleanupOnly) {
                        Button(
                            onClick = { onToggleNewOnly(true) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("New since last cleanup")
                        }
                    } else {
                        Button(
                            onClick = onContinueGuided,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Continue (about 5 min)")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = { onNavigate(AppScreen.Trash) }) {
                            Text("Trash (${state.activeTrash.size})")
                        }
                        if (skippedCount > 0) {
                            TextButton(onClick = {
                                onNavigate(AppScreen.CardList(CleanupCard.PROBABLY_NOT_KEEPERS, showSkippedOnly = true))
                            }) {
                                Text("Skipped ($skippedCount)")
                            }
                        }
                        TextButton(onClick = { onNavigate(AppScreen.PreventClutter) }) {
                            Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Prevent clutter")
                        }
                    }
                }
            }
        }

        // Cleanup cards in guided-path order
        items(cards, key = { it.card.name }) { summary ->
            CleanupCardRow(summary = summary, onClick = { onOpenCard(summary.card) })
        }

        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun CleanupCardRow(summary: CardSummary, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (summary.isDone) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = "Done",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(summary.card.title, style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    summary.card.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val statusText = when {
                    summary.card.isReadOnly -> "${summary.totalItems} apps"
                    summary.isDone -> "All reviewed"
                    summary.preSelectedCount > 0 ->
                        "${summary.unreviewedItems} left · ${summary.preSelectedCount} pre-selected (${Formatters.formatBytes(summary.preSelectedBytes)})"
                    else -> "${summary.unreviewedItems} left to review"
                }
                Text(statusText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(12.dp))
            Text(
                Formatters.formatBytes(summary.reclaimableBytes),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ByMonthTab(
    state: CleanSpaceUiState,
    onOpenMonth: (String) -> Unit,
    onToggleSort: () -> Unit
) {
    val months = state.snapshot?.monthSummaries.orEmpty()
    val sortedMonths = if (state.monthSortNewestFirst) {
        months.sortedWith(compareByDescending<MonthSummary> { it.year }.thenByDescending { it.monthStart })
    } else {
        months.sortedByDescending { it.unreviewedBytes }
    }

    val byYear = months.groupBy { it.year }.toSortedMap(compareByDescending { it })

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Coverage map (years x 12 months)
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Coverage map", style = MaterialTheme.typography.titleMedium)
                        FilterChip(
                            selected = state.monthSortNewestFirst,
                            onClick = onToggleSort,
                            label = { Text(if (state.monthSortNewestFirst) "Newest first" else "Biggest first") }
                        )
                    }
                    if (byYear.isEmpty()) {
                        Text("No media scanned yet.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        byYear.forEach { (year, yearSummaries) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(year.toString(), style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(38.dp))
                                for (m in 1..12) {
                                    val matching = yearSummaries.firstOrNull { m in it.monthStart..it.monthEnd }
                                    val bg = when {
                                        matching == null -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                        matching.isDone -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.secondaryContainer
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(18.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(bg)
                                            .clickable(enabled = matching != null) {
                                                matching?.let { onOpenMonth(it.key) }
                                            }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        items(sortedMonths, key = { it.key }) { month ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenMonth(month.key) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (month.isDone) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = "Done",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(month.label, style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            "${month.unreviewedItems} left of ${month.totalItems} · ${month.moments.size} moments",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        Formatters.formatBytes(month.unreviewedBytes),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }
}
