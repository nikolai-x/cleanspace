package com.cleanspace.app.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cleanspace.app.ui.CleanSpaceUiState
import com.cleanspace.app.ui.Formatters
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.GroupKind
import com.cleanspace.core.model.GroupMember
import com.cleanspace.core.model.ItemGroup
import com.cleanspace.core.safety.SafetyEngine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthViewScreen(
    monthKey: String,
    state: CleanSpaceUiState,
    onBack: () -> Unit,
    onKeepAllMoment: (List<String>) -> Unit,
    onOpenMomentAsSet: (ItemGroup) -> Unit,
    onMarkMonthDone: (String) -> Unit
) {
    val month = state.snapshot?.monthSummaries?.firstOrNull { it.key == monthKey }
    var showAll by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(month?.label ?: monthKey)
                        if (month != null) {
                            Text(
                                "${month.unreviewedItems} left · ${Formatters.formatBytes(month.unreviewedBytes)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    FilterChip(
                        selected = showAll,
                        onClick = { showAll = !showAll },
                        label = { Text(if (showAll) "All" else "Unreviewed") }
                    )
                }
            )
        }
    ) { padding ->
        if (month == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Month not found.")
            }
            return@Scaffold
        }

        val visibleMoments = month.moments.filter { moment ->
            if (showAll) true
            else moment.itemIds.any { id ->
                val item = state.allItemsById[id] ?: return@any false
                SafetyEngine.isEligibleForSuggestion(item, state.decisions[id])
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            items(visibleMoments, key = { it.id }) { moment ->
                val isBigMoment = moment.itemIds.size >= 6
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    Formatters.formatShortDate(moment.startMillis),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    "${moment.itemIds.size} items · ${Formatters.formatBytes(moment.totalBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (moment.hasLargeVideo) {
                                AssistChip(onClick = {}, label = { Text("Large video") })
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { onKeepAllMoment(moment.itemIds) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Keep all")
                            }
                            Button(
                                onClick = {
                                    val members = moment.itemIds.mapIndexed { idx, id ->
                                        GroupMember(
                                            groupId = moment.id,
                                            itemId = id,
                                            rank = idx,
                                            suggestedKeep = idx == 0,
                                            preSelectedRemove = false
                                        )
                                    }
                                    onOpenMomentAsSet(
                                        ItemGroup(
                                            id = moment.id,
                                            kind = GroupKind.MOMENT,
                                            card = CleanupCard.SIMILAR_SETS,
                                            title = "Moment · ${Formatters.formatShortDate(moment.startMillis)}",
                                            members = members,
                                            totalReclaimableBytes = moment.totalBytes
                                        )
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (isBigMoment) "Review set" else "Inspect")
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onMarkMonthDone(month.key) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Mark month as done", fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(72.dp))
            }
        }
    }
}
