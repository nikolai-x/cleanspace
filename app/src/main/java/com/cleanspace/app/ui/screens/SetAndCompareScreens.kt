package com.cleanspace.app.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleanspace.app.ui.CleanSpaceUiState
import com.cleanspace.app.ui.Formatters
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.ItemGroup
import com.cleanspace.core.safety.SafetyEngine

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SetReviewScreen(
    card: CleanupCard,
    group: ItemGroup?,
    state: CleanSpaceUiState,
    onBack: () -> Unit,
    onOpenCompare: (CleanupCard, String) -> Unit,
    onConfirmSet: (ItemGroup, Set<String>) -> Unit
) {
    if (group == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(card.title) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { p ->
            Box(Modifier.fillMaxSize().padding(p), contentAlignment = Alignment.Center) {
                Text("All sets reviewed!")
            }
        }
        return
    }

    // Track local Remove set for this group, initialized from preSelectedRemove / current selection
    var removedIds by remember(group.id) {
        mutableStateOf(
            group.members
                .filter { it.preSelectedRemove || it.itemId in state.selectedForRemoval }
                .map { it.itemId }
                .toSet()
        )
    }
    var focusedIndex by remember(group.id) { mutableIntStateOf(0) }

    val focusedMember = group.members.getOrNull(focusedIndex) ?: group.members.first()
    val focusedItem = state.allItemsById[focusedMember.itemId]
    val keptCount = group.members.size - removedIds.size
    val removeBytes = removedIds.sumOf { state.allItemsById[it]?.sizeBytes ?: 0L }
    val canConfirm = SafetyEngine.canConfirmSet(group, removedIds)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Which do you want to keep?", style = MaterialTheme.typography.titleMedium)
                        Text(group.title, style = MaterialTheme.typography.bodySmall)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = {
                        val bestId = group.members.firstOrNull { it.suggestedKeep }?.itemId
                            ?: group.members.first().itemId
                        removedIds = group.members.map { it.itemId }.filter { it != bestId }.toSet()
                    }) {
                        Text("Keep only ★")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Large preview of focused item
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                if (focusedItem != null) {
                    AsyncImage(
                        model = Uri.parse(focusedItem.uri),
                        contentDescription = focusedItem.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Focused item metadata & folder path
            if (focusedItem != null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "${focusedItem.displayName} · ${Formatters.formatBytes(focusedItem.sizeBytes)}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        focusedItem.folderPath,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        focusedMember.chips.forEach { chip ->
                            AssistChip(onClick = {}, label = { Text(chip) })
                        }
                    }
                }
            }

            // Whole set strip below (tap to focus or flip Keep/Remove)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                itemsIndexed(group.members, key = { _, m -> m.itemId }) { idx, member ->
                    val item = state.allItemsById[member.itemId]
                    val isRemoved = member.itemId in removedIds
                    val isFocused = idx == focusedIndex
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(84.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(
                                width = if (isFocused) 2.dp else 1.dp,
                                color = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable {
                                if (focusedIndex == idx) {
                                    removedIds = if (isRemoved) removedIds - member.itemId else removedIds + member.itemId
                                } else {
                                    focusedIndex = idx
                                }
                            }
                            .padding(4.dp)
                    ) {
                        Box(modifier = Modifier.size(72.dp).clip(RoundedCornerShape(6.dp))) {
                            if (item != null) {
                                AsyncImage(
                                    model = Uri.parse(item.uri),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            if (member.suggestedKeep) {
                                Text(
                                    "★",
                                    color = Color(0xFFFFD54F),
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 4.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (isRemoved) "✗ Remove" else "✓ Keep",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isRemoved) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable {
                                removedIds = if (isRemoved) removedIds - member.itemId else removedIds + member.itemId
                            }
                        )
                    }
                }
            }

            // Footer: Keep N · Remove M (size) + Compare + Confirm (disabled if all Remove)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Keep $keptCount · Remove ${removedIds.size} (${Formatters.formatBytes(removeBytes)})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (!canConfirm) {
                    Text(
                        "Safety rule: keep at least one item in this set.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { onOpenCompare(card, group.id) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Compare, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Compare")
                    }
                    Button(
                        onClick = { onConfirmSet(group, removedIds) },
                        enabled = canConfirm,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Confirm")
                    }
                }
            }
        }
    }
}

/**
 * Bracket Compare Screen:
 * Two items side by side with synced pinch-zoom & pan.
 * Tap the weaker one to mark it Remove and bring in the next item from the set.
 * A set of 8 takes 7 taps. "Keep both" keeps the pair and moves on.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompareScreen(
    group: ItemGroup?,
    state: CleanSpaceUiState,
    onBack: () -> Unit,
    onFinishCompare: (ItemGroup, Set<String>) -> Unit
) {
    if (group == null || group.members.size < 2) {
        onBack()
        return
    }

    val allIds = remember(group.id) { group.members.map { it.itemId } }
    var leftIdx by remember(group.id) { mutableIntStateOf(0) }
    var rightIdx by remember(group.id) { mutableIntStateOf(1) }
    var nextQueueIdx by remember(group.id) { mutableIntStateOf(2) }
    var removedIds by remember(group.id) { mutableStateOf(emptySet<String>()) }

    // Synced zoom & pan state shared by both panes
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    val leftItem = state.allItemsById[allIds[leftIdx]]
    val rightItem = state.allItemsById[allIds[rightIdx]]

    fun eliminate(loserIsLeft: Boolean) {
        val loserId = if (loserIsLeft) allIds[leftIdx] else allIds[rightIdx]
        val updatedRemoved = removedIds + loserId
        removedIds = updatedRemoved
        if (nextQueueIdx < allIds.size) {
            if (loserIsLeft) leftIdx = nextQueueIdx else rightIdx = nextQueueIdx
            nextQueueIdx++
        } else {
            onFinishCompare(group, updatedRemoved)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Tap the weaker one (${(allIds.size - nextQueueIdx + 1).coerceAtLeast(1)} left)") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (scale > 1.05f) {
                        TextButton(onClick = { scale = 1f; offset = Offset.Zero }) {
                            Text("Reset zoom")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 5f)
                            scale = newScale
                            offset = if (newScale > 1f) offset + pan else Offset.Zero
                        }
                    },
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ComparePane(
                    uri = leftItem?.uri,
                    label = leftItem?.let { Formatters.formatBytes(it.sizeBytes) } ?: "",
                    scale = scale,
                    offset = offset,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onTapWeaker = { eliminate(loserIsLeft = true) }
                )
                ComparePane(
                    uri = rightItem?.uri,
                    label = rightItem?.let { Formatters.formatBytes(it.sizeBytes) } ?: "",
                    scale = scale,
                    offset = offset,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onTapWeaker = { eliminate(loserIsLeft = false) }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { eliminate(loserIsLeft = true) },
                    modifier = Modifier.weight(1f)
                ) { Text("Remove Left") }

                Button(
                    onClick = {
                        if (nextQueueIdx < allIds.size) {
                            rightIdx = nextQueueIdx
                            nextQueueIdx++
                        } else {
                            onFinishCompare(group, removedIds)
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Keep both") }

                OutlinedButton(
                    onClick = { eliminate(loserIsLeft = false) },
                    modifier = Modifier.weight(1f)
                ) { Text("Remove Right") }
            }
        }
    }
}

@Composable
private fun ComparePane(
    uri: String?,
    label: String,
    scale: Float,
    offset: Offset,
    modifier: Modifier = Modifier,
    onTapWeaker: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.1f))
            .clickable(onClick = onTapWeaker)
    ) {
        if (uri != null) {
            AsyncImage(
                model = Uri.parse(uri),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(6.dp)
                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
