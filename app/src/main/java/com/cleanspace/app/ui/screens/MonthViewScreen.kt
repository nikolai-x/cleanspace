package com.cleanspace.app.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleanspace.app.ui.CleanSpaceUiState
import com.cleanspace.app.ui.Formatters
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.GroupKind
import com.cleanspace.core.model.GroupMember
import com.cleanspace.core.model.ItemGroup
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.safety.SafetyEngine

private data class MonthSuggestion(
    val item: MediaItem,
    val chips: List<String>
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MonthViewScreen(
    monthKey: String,
    state: CleanSpaceUiState,
    onBack: () -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAll: (Collection<String>) -> Unit,
    onKeepAllMoment: (List<String>) -> Unit,
    onOpenMomentAsSet: (ItemGroup) -> Unit,
    onMarkMonthDone: (String) -> Unit
) {
    val snap = state.snapshot
    val month = snap?.monthSummaries?.firstOrNull { it.key == monthKey }
    var showAll by remember { mutableStateOf(false) }
    var showSuggestedList by remember { mutableStateOf(true) }
    var showAllSuggested by remember { mutableStateOf(false) }

    // Collect ALL suggested items in this month across EVERY category:
    // duplicates, large videos, WhatsApp/Telegram/Downloads, screenshots, bursts, blurry/dark/empty/short
    val monthItemIds = remember(month) {
        month?.moments?.flatMap { it.itemIds }?.toSet().orEmpty()
    }
    val suggestedById = remember(snap, monthItemIds) {
        val chipMap = LinkedHashMap<String, MutableSet<String>>()
        fun add(id: String, chips: Collection<String>) {
            if (id in monthItemIds) {
                chipMap.getOrPut(id) { LinkedHashSet() }.addAll(chips)
            }
        }
        snap?.exactDuplicateGroups?.forEach { g ->
            g.members.filter { !it.suggestedKeep }.forEach { add(it.itemId, it.chips.ifEmpty { listOf("Exact copy") }) }
        }
        snap?.largeVideos?.forEach { add(it.item.id, it.chips) }
        snap?.notFromCameraItems?.forEach { add(it.item.id, it.chips) }
        snap?.screenshotItems?.forEach { add(it.item.id, it.chips) }
        snap?.probablyNotKeeperItems?.forEach { add(it.item.id, it.chips) }
        snap?.similarSetGroups?.forEach { g ->
            g.members.filter { !it.suggestedKeep }.forEach { add(it.itemId, it.chips.ifEmpty { listOf("Similar shot") }) }
        }
        chipMap
    }

    val monthSuggestions = remember(suggestedById, state.allItemsById) {
        suggestedById.mapNotNull { (id, chips) ->
            val item = state.allItemsById[id] ?: return@mapNotNull null
            MonthSuggestion(item = item, chips = chips.toList())
        }.sortedByDescending { it.item.sizeBytes }
    }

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
            // Top "Suggested to review in this month" section (all categories, largest first)
            if (monthSuggestions.isNotEmpty()) {
                val totalSuggestedBytes = monthSuggestions.sumOf { it.item.sizeBytes }
                item(key = "suggested_header") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Suggested in ${month.label}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "${monthSuggestions.size} items · ${Formatters.formatBytes(totalSuggestedBytes)} (duplicates, large videos, WhatsApp, screenshots, bursts, blurry) — largest first",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { showSuggestedList = !showSuggestedList }) {
                                    Text(if (showSuggestedList) "Hide list" else "Show list")
                                }
                                Button(onClick = { onSelectAll(monthSuggestions.map { it.item.id }) }) {
                                    Text("Select all suggested")
                                }
                            }
                        }
                    }
                }

                if (showSuggestedList) {
                    val displayedSuggestions = if (showAllSuggested) monthSuggestions else monthSuggestions.take(25)
                    items(displayedSuggestions, key = { "sug_${it.item.id}" }) { sug ->
                        val isSelected = sug.item.id in state.selectedForRemoval
                        Card(
                            colors = if (isSelected) {
                                CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f))
                            } else CardDefaults.cardColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleSelect(sug.item.id) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (sug.item.type == MediaType.VIDEO) {
                                    Box(
                                        modifier = Modifier
                                            .size(60.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.Videocam,
                                            contentDescription = "Video",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                } else {
                                    AsyncImage(
                                        model = Uri.parse(sug.item.uri),
                                        contentDescription = sug.item.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(60.dp).clip(RoundedCornerShape(8.dp))
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(sug.item.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                    Text(
                                        buildString {
                                            append(Formatters.formatBytes(sug.item.sizeBytes))
                                            if (sug.item.durationMillis > 0L) append(" · ${Formatters.formatDuration(sug.item.durationMillis)}")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        sug.chips.take(3).forEach { chip ->
                                            AssistChip(onClick = {}, label = { Text(chip, style = MaterialTheme.typography.labelSmall) })
                                        }
                                    }
                                }
                                Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect(sug.item.id) })
                            }
                        }
                    }
                    if (!showAllSuggested && monthSuggestions.size > 25) {
                        item(key = "show_more_sug") {
                            TextButton(
                                onClick = { showAllSuggested = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Show all ${monthSuggestions.size} suggested items")
                            }
                        }
                    }
                }
            }

            item(key = "moments_hdr") {
                Text("Moments in ${month.label} (biggest first)", style = MaterialTheme.typography.titleMedium)
            }

            items(visibleMoments, key = { it.id }) { moment ->
                val isBigMoment = moment.itemIds.size >= 6
                val suggestedInMoment = moment.itemIds.count { it in suggestedById }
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
                            Column(modifier = Modifier.weight(1f)) {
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
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (suggestedInMoment > 0) {
                                    AssistChip(onClick = {}, label = { Text("$suggestedInMoment suggested") })
                                }
                                if (moment.hasLargeVideo) {
                                    AssistChip(onClick = {}, label = { Text("Large video") })
                                }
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
                                            preSelectedRemove = false,
                                            chips = suggestedById[id]?.toList().orEmpty()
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
