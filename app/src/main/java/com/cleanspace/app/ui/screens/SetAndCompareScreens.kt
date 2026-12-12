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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import com.cleanspace.app.ui.components.CompactTag
import com.cleanspace.app.ui.components.EmptyStateView
import com.cleanspace.app.ui.components.MediaPreviewDialog
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.ItemGroup
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.safety.SafetyEngine

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SetReviewScreen(
    card: CleanupCard,
    group: ItemGroup?,
    groupIndex: Int,
    totalGroups: Int,
    state: CleanSpaceUiState,
    onBack: () -> Unit,
    onSkipSet: () -> Unit,
    onOpenCompare: (CleanupCard, String) -> Unit,
    onConfirmSet: (ItemGroup, Set<String>) -> Unit
) {
    val ext = CleanSpaceTheme.extended

    if (group == null) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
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
                EmptyStateView(
                    icon = Icons.Default.CheckCircle,
                    title = "All sets reviewed",
                    subtitle = "No remaining sets in ${card.title}."
                )
            }
        }
        return
    }

    var removedIds by remember(group.id) {
        mutableStateOf(
            group.members
                .filter { it.preSelectedRemove || it.itemId in state.selectedForRemoval }
                .map { it.itemId }
                .toSet()
        )
    }
    var focusedIndex by remember(group.id) { mutableIntStateOf(0) }
    var playingVideoItem by remember(group.id) { mutableStateOf<MediaItem?>(null) }

    val focusedMember = group.members.getOrNull(focusedIndex) ?: group.members.first()
    val focusedItem = state.allItemsById[focusedMember.itemId]
    val keptCount = group.members.size - removedIds.size
    val removeBytes = removedIds.sumOf { state.allItemsById[it]?.sizeBytes ?: 0L }
    val canConfirm = SafetyEngine.canConfirmSet(group, removedIds)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Column {
                        Text(
                            if (totalGroups > 1 && groupIndex >= 0) "Set ${groupIndex + 1} of $totalGroups" else "Pick what to keep",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            group.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (totalGroups > 1 && groupIndex in 0 until totalGroups - 1) {
                        TextButton(onClick = onSkipSet) {
                            Text("Skip")
                        }
                    }
                    TextButton(onClick = {
                        val bestId = group.members.firstOrNull { it.suggestedKeep }?.itemId
                            ?: group.members.first().itemId
                        removedIds = group.members.map { it.itemId }.filter { it != bestId }.toSet()
                    }) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = ext.warning, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Best")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Large dark-stage preview of focused item
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF0E1412)),
                contentAlignment = Alignment.Center
            ) {
                if (focusedItem != null) {
                    AsyncImage(
                        model = Uri.parse(focusedItem.uri),
                        contentDescription = focusedItem.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (focusedItem.type == MediaType.VIDEO) {
                        Surface(
                            onClick = { playingVideoItem = focusedItem },
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Black.copy(alpha = 0.72f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Watch video", tint = Color.White)
                                Text("Watch video", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // Current item status pill top-right
                val isFocusedRemoved = focusedMember.itemId in removedIds
                Surface(
                    onClick = {
                        removedIds = if (isFocusedRemoved) removedIds - focusedMember.itemId else removedIds + focusedMember.itemId
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = if (isFocusedRemoved) ext.danger else ext.success,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            if (isFocusedRemoved) Icons.Default.Close else Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            if (isFocusedRemoved) "Remove" else "Keep",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                if (focusedMember.suggestedKeep) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(14.dp))
                            Text("Recommended", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                    }
                }
            }

            // Focused item metadata
            if (focusedItem != null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "${focusedItem.displayName} · ${Formatters.formatBytes(focusedItem.sizeBytes)}",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        focusedItem.folderPath,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (focusedMember.chips.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            focusedMember.chips.forEach { chip -> CompactTag(text = chip) }
                        }
                    }
                }
            }

            // Filmstrip of all members in set
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                itemsIndexed(group.members, key = { _, m -> m.itemId }) { idx, member ->
                    val item = state.allItemsById[member.itemId]
                    val isRemoved = member.itemId in removedIds
                    val isFocused = idx == focusedIndex
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(84.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .border(
                                width = if (isFocused) 2.dp else 1.dp,
                                color = when {
                                    isFocused -> MaterialTheme.colorScheme.primary
                                    isRemoved -> ext.danger.copy(alpha = 0.5f)
                                    else -> ext.cardBorder
                                },
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                if (focusedIndex == idx) {
                                    removedIds = if (isRemoved) removedIds - member.itemId else removedIds + member.itemId
                                } else {
                                    focusedIndex = idx
                                }
                            }
                            .padding(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            if (item != null) {
                                AsyncImage(
                                    model = Uri.parse(item.uri),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            if (member.suggestedKeep) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(4.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.Black.copy(alpha = 0.65f))
                                        .padding(2.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Star,
                                        contentDescription = "Best",
                                        tint = Color(0xFFFBBF24),
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(5.dp))
                        Surface(
                            onClick = {
                                removedIds = if (isRemoved) removedIds - member.itemId else removedIds + member.itemId
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = if (isRemoved) ext.dangerContainer else ext.successContainer
                        ) {
                            Text(
                                text = if (isRemoved) "Remove" else "Keep",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isRemoved) ext.danger else ext.success,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            // Footer summary + Compare + Confirm
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Keep $keptCount · Remove ${removedIds.size}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (removeBytes > 0L) {
                        CompactTag(
                            text = "Save ${Formatters.formatBytes(removeBytes)}",
                            containerColor = ext.successContainer,
                            contentColor = ext.success
                        )
                    }
                }
                if (!canConfirm) {
                    Text(
                        "Safety rule: keep at least one item in this set.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.danger
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { onOpenCompare(card, group.id) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Default.Compare, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Compare")
                    }
                    Button(
                        onClick = { onConfirmSet(group, removedIds) },
                        enabled = canConfirm,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Confirm")
                    }
                }
            }
        }
    }

    playingVideoItem?.let { video ->
        val isRem = video.id in removedIds
        MediaPreviewDialog(
            item = video,
            isSelected = isRem,
            onDismiss = { playingVideoItem = null },
            onToggleSelect = {
                removedIds = if (isRem) removedIds - video.id else removedIds + video.id
            }
        )
    }
}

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
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Column {
                        Text("Tap the weaker photo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "${(allIds.size - nextQueueIdx + 1).coerceAtLeast(1)} comparisons left · pinch to synced-zoom",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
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
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Drop Left") }

                Button(
                    onClick = {
                        if (nextQueueIdx < allIds.size) {
                            rightIdx = nextQueueIdx
                            nextQueueIdx++
                        } else {
                            onFinishCompare(group, removedIds)
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Keep both") }

                OutlinedButton(
                    onClick = { eliminate(loserIsLeft = false) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Drop Right") }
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
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0E1412))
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
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color.Black.copy(alpha = 0.65f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(8.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}
