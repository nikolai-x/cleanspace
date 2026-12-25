package com.cleanspace.app.ui.screens

import android.graphics.Color as AndroidColor
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn as AndroidOptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.cleanspace.app.ui.CleanSpaceUiState
import com.cleanspace.app.ui.Formatters
import com.cleanspace.app.ui.LocationCategory
import com.cleanspace.app.ui.MediaMetadataReader
import com.cleanspace.app.ui.components.AlwaysVisibleMetadataStrip
import com.cleanspace.app.ui.components.CleanCard
import com.cleanspace.app.ui.components.CompactTag
import com.cleanspace.app.ui.components.EmptyStateView
import com.cleanspace.app.ui.components.GuidedStepBanner
import com.cleanspace.app.ui.components.MediaPreviewDialog
import com.cleanspace.app.ui.components.ShrinkVideoDialog
import com.cleanspace.app.ui.components.TrimVideoDialog
import com.cleanspace.app.ui.components.calmTopAppBarColors
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.GroupKind
import com.cleanspace.core.model.ItemGroup
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.rules.DateAndSourceRules
import com.cleanspace.core.rules.VideoCompressionEstimator
import com.cleanspace.core.ports.ShrinkTarget
import com.cleanspace.core.safety.SafetyEngine
import com.cleanspace.platform.analyzer.AndroidAnalyzer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetReviewScreen(
    card: CleanupCard,
    initialGroupId: String,
    liveGroups: List<ItemGroup>,
    adHocGroup: ItemGroup?,
    lastComparedGroupId: String?,
    onConsumedComparedGroup: () -> Unit,
    state: CleanSpaceUiState,
    analyzer: AndroidAnalyzer,
    onBack: () -> Unit,
    onNextGuidedStep: () -> Unit,
    onJumpToCard: (CleanupCard) -> Unit,
    onOpenVideoSets: (() -> Unit)? = null,
    onOpenCompare: (CleanupCard, ItemGroup) -> Unit,
    onShrinkVideo: (MediaItem, ShrinkTarget) -> Unit,
    onTrimVideo: (MediaItem, Long, Long, ShrinkTarget) -> Unit,
    onOpenCompressions: () -> Unit,
    onConfirmSet: (ItemGroup, Set<String>) -> Unit
) {
    val ext = CleanSpaceTheme.extended
    val scope = rememberCoroutineScope()

    // Freeze the set list for this review session so confirming a set or background analysis
    // updates NEVER shift indices, shrink the list under the user, or make the counter jump.
    var sessionGroups by remember(card, initialGroupId, adHocGroup?.id) {
        mutableStateOf(
            when {
                adHocGroup != null -> listOf(adHocGroup)
                liveGroups.isNotEmpty() -> liveGroups
                else -> emptyList()
            }
        )
    }
    LaunchedEffect(liveGroups, adHocGroup) {
        if (adHocGroup != null) {
            if (sessionGroups.firstOrNull()?.id != adHocGroup.id) {
                sessionGroups = listOf(adHocGroup)
            }
        } else if (sessionGroups.isEmpty() && liveGroups.isNotEmpty()) {
            sessionGroups = liveGroups
        }
    }

    if (sessionGroups.isEmpty()) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            topBar = {
                TopAppBar(
                    colors = calmTopAppBarColors(),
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

    val initialPage = remember(sessionGroups, initialGroupId) {
        sessionGroups.indexOfFirst { it.id == initialGroupId }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { sessionGroups.size }
    )

    val removedIdsByGroup = remember(card, initialGroupId, adHocGroup?.id) {
        mutableStateMapOf<String, Set<String>>()
    }
    val focusedIndexByGroup = remember(card, initialGroupId, adHocGroup?.id) {
        mutableStateMapOf<String, Int>()
    }
    var reviewedGroupIds by remember(card, initialGroupId, adHocGroup?.id) {
        mutableStateOf(emptySet<String>())
    }
    var previewModalGroupAndItem by remember(card, initialGroupId, adHocGroup?.id) {
        mutableStateOf<Pair<String, MediaItem>?>(null)
    }
    var shrinkDialogGroupAndItem by remember(card, initialGroupId, adHocGroup?.id) {
        mutableStateOf<Pair<String, MediaItem>?>(null)
    }
    var trimDialogGroupAndItem by remember(card, initialGroupId, adHocGroup?.id) {
        mutableStateOf<Pair<String, MediaItem>?>(null)
    }

    fun isCrossFolderDuplicate(group: ItemGroup): Boolean {
        if (group.kind != GroupKind.DUPLICATE) return false
        val folders = group.members
            .mapNotNull { state.allItemsById[it.itemId]?.folderPath }
            .map { it.replace('\\', '/').trimEnd('/').lowercase() }
            .filter { it.isNotBlank() }
            .toSet()
        return folders.size > 1
    }

    fun removedIdsFor(group: ItemGroup): Set<String> =
        removedIdsByGroup[group.id] ?: if (isCrossFolderDuplicate(group)) {
            // Never pre-select copies in different folders for removal — user must opt in explicitly
            group.members
                .filter { it.itemId in state.selectedForRemoval }
                .map { it.itemId }
                .toSet()
        } else {
            group.members
                .filter { it.preSelectedRemove || it.itemId in state.selectedForRemoval }
                .map { it.itemId }
                .toSet()
        }

    fun setRemovedIdsFor(group: ItemGroup, updated: Set<String>) {
        removedIdsByGroup[group.id] = updated
    }

    fun openShrinkOptions(groupId: String, item: MediaItem) {
        if (state.compressionJobForItem(item.id) != null ||
            state.compressedHistory.any { it.originalItemId == item.id }
        ) {
            onOpenCompressions()
        } else {
            shrinkDialogGroupAndItem = groupId to item
        }
    }

    fun openTrimOptions(groupId: String, item: MediaItem) {
        if (state.compressionJobForItem(item.id) != null) {
            onOpenCompressions()
        } else {
            trimDialogGroupAndItem = groupId to item
        }
    }

    fun advanceAfterConfirm(confirmedGroupId: String) {
        val nextReviewed = reviewedGroupIds + confirmedGroupId
        reviewedGroupIds = nextReviewed
        if (sessionGroups.size <= 1) {
            onBack()
            return
        }
        val cur = pagerState.currentPage
        val nextAfter = ((cur + 1) until sessionGroups.size).firstOrNull { sessionGroups[it].id !in nextReviewed }
        val nextBefore = (0 until cur).firstOrNull { sessionGroups[it].id !in nextReviewed }
        val target = nextAfter ?: nextBefore
        if (target != null) {
            scope.launch { pagerState.animateScrollToPage(target) }
        } else {
            onBack()
        }
    }

    LaunchedEffect(lastComparedGroupId) {
        val doneId = lastComparedGroupId ?: return@LaunchedEffect
        onConsumedComparedGroup()
        if (sessionGroups.any { it.id == doneId }) {
            advanceAfterConfirm(doneId)
        }
    }

    val currentPage = pagerState.currentPage.coerceIn(0, sessionGroups.lastIndex)
    val currentGroup = sessionGroups[currentPage]
    val isCurrentExactDuplicate = currentGroup.kind == GroupKind.DUPLICATE
    val isCurrentReviewed = currentGroup.id in reviewedGroupIds
    val currentFocusedIdx = (focusedIndexByGroup[currentGroup.id] ?: 0).coerceIn(0, (currentGroup.members.size - 1).coerceAtLeast(0))
    val currentFocusedMember = currentGroup.members.getOrNull(currentFocusedIdx) ?: currentGroup.members.first()
    val currentFocusedItem = state.allItemsById[currentFocusedMember.itemId]

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = calmTopAppBarColors(),
                title = {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                if (sessionGroups.size > 1) {
                                    if (isCurrentExactDuplicate) "Duplicate ${currentPage + 1} of ${sessionGroups.size}"
                                    else "Set ${currentPage + 1} of ${sessionGroups.size}"
                                } else {
                                    if (isCurrentExactDuplicate) "Exact duplicate" else "Pick what to keep"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (isCurrentReviewed) {
                                CompactTag(
                                    text = "Reviewed",
                                    containerColor = ext.successContainer,
                                    contentColor = ext.success
                                )
                            }
                        }
                        Text(
                            buildString {
                                if (isCurrentExactDuplicate) {
                                    append("${currentGroup.members.size} identical copies")
                                    currentFocusedItem?.let { append(" · ${Formatters.formatBytes(it.sizeBytes)}") }
                                } else {
                                    append(currentGroup.title)
                                }
                                if (sessionGroups.size > 1) append(" · Swipe ↔")
                            },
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
                    if (sessionGroups.size > 1) {
                        IconButton(
                            onClick = {
                                if (currentPage > 0) {
                                    scope.launch { pagerState.animateScrollToPage(currentPage - 1) }
                                }
                            },
                            enabled = currentPage > 0
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Previous set"
                            )
                        }
                        IconButton(
                            onClick = {
                                if (currentPage < sessionGroups.lastIndex) {
                                    scope.launch { pagerState.animateScrollToPage(currentPage + 1) }
                                }
                            },
                            enabled = currentPage < sessionGroups.lastIndex
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Next set"
                            )
                        }
                    }
                    TextButton(onClick = {
                        val bestId = currentGroup.members.firstOrNull { it.suggestedKeep }?.itemId
                            ?: currentGroup.members.first().itemId
                        setRemovedIdsFor(
                            currentGroup,
                            currentGroup.members.map { it.itemId }.filter { it != bestId }.toSet()
                        )
                    }) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = ext.warning, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Best")
                    }
                }
            )
        }
    ) { padding ->
        HorizontalPager(
            state = pagerState,
            key = { sessionGroups[it].id },
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) { pageIdx ->
            val group = sessionGroups[pageIdx]
            val removedIds = removedIdsFor(group)
            val focusedIndex = (focusedIndexByGroup[group.id] ?: 0).coerceIn(0, (group.members.size - 1).coerceAtLeast(0))
            val isExactDuplicate = group.kind == GroupKind.DUPLICATE
            val focusedMember = group.members.getOrNull(focusedIndex) ?: group.members.first()
            val focusedItem = state.allItemsById[focusedMember.itemId]
            val keptCount = group.members.size - removedIds.size
            val removeBytes = removedIds.sumOf { state.allItemsById[it]?.sizeBytes ?: 0L }
            val canConfirm = SafetyEngine.canConfirmSet(group, removedIds)
            val nextBiggerCard = remember(state.snapshot, card, group.totalReclaimableBytes) {
                if (group.totalReclaimableBytes < 1024L * 1024L) state.nextBiggestOtherCard(card) else null
            }

            if (isExactDuplicate) {
                // Dedicated Exact Duplicates view: 1 shared preview + clear list of ALL copy locations at once
                val context = LocalContext.current
                val sampleItem = focusedItem ?: group.members.firstNotNullOfOrNull { state.allItemsById[it.itemId] }
                val crossFolder = isCrossFolderDuplicate(group)
                var sampleMeta by remember(sampleItem?.id) {
                    mutableStateOf(sampleItem?.let { MediaMetadataReader.initialFor(it) })
                }
                LaunchedEffect(sampleItem?.id) {
                    sampleMeta = sampleItem?.let { MediaMetadataReader.read(context, it) }
                }
                val keptVideoForShrink = remember(group.members, removedIds, state.allItemsById, sampleItem) {
                    val keptVideo = group.members
                        .filter { it.itemId !in removedIds }
                        .mapNotNull { state.allItemsById[it.itemId] }
                        .firstOrNull { it.type == MediaType.VIDEO }
                    keptVideo ?: sampleItem?.takeIf { it.type == MediaType.VIDEO }
                }
                val guided = state.guidedProgress?.takeIf { it.currentCard == card }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (guided != null) {
                        GuidedStepBanner(
                            stepNumber = guided.stepIndex + 1,
                            totalSteps = guided.totalSteps,
                            nextLabel = guided.nextCard?.let { nc ->
                                if (guided.nextCardBytes > 0L) "${nc.title} (${Formatters.formatBytes(guided.nextCardBytes)})"
                                else nc.title
                            },
                            onNextStep = onNextGuidedStep
                        )
                    }
                    // Single crisp preview (since every copy is byte-identical)
                    if (sampleItem != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFF0E1412))
                                .clickable { previewModalGroupAndItem = group.id to sampleItem },
                            contentAlignment = Alignment.Center
                        ) {
                            if (sampleItem.type == MediaType.FILE) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.InsertDriveFile,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.8f),
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Text(
                                        sampleItem.displayName,
                                        color = Color.White,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                }
                            } else {
                                AsyncImage(
                                    model = Uri.parse(sampleItem.uri),
                                    contentDescription = sampleItem.displayName,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (sampleItem.type == MediaType.VIDEO) {
                                    val shrinkTargetItem = keptVideoForShrink ?: sampleItem
                                    SetVideoShrinkPill(
                                        item = shrinkTargetItem,
                                        state = state,
                                        onClick = { openShrinkOptions(group.id, shrinkTargetItem) },
                                        modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
                                    )
                                    Surface(
                                        onClick = { previewModalGroupAndItem = group.id to sampleItem },
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.Black.copy(alpha = 0.72f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = "Watch", tint = Color.White)
                                            Text("Watch video", color = Color.White, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.Black.copy(alpha = 0.58f),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Outlined.ZoomIn, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                            Text("Tap to zoom", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                        }
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.Black.copy(alpha = 0.68f),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = buildString {
                                        val dateMs = sampleMeta?.dateMillis ?: DateAndSourceRules.effectiveDateMillis(sampleItem)
                                        if (dateMs > 0L) append(Formatters.formatDateTime(dateMs))
                                        sampleMeta?.gpsLabel?.let { append(" · $it") }
                                        append(" · ${Formatters.formatBytes(sampleItem.sizeBytes)}")
                                        if (sampleItem.width > 0 && sampleItem.height > 0) append(" · ${sampleItem.width}×${sampleItem.height}")
                                        if (sampleItem.durationMillis > 0L) append(" · ${Formatters.formatDuration(sampleItem.durationMillis)}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (crossFolder) {
                        CleanCard(
                            containerColor = ext.warningContainer.copy(alpha = 0.52f),
                            borderColor = ext.warning.copy(alpha = 0.45f)
                        ) {
                            Text(
                                text = "Copies live in different folders — all start as Keep so nothing is deleted unless you choose it.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    Text(
                        text = "Where these copies are saved (tap to toggle Keep / Remove)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // All copy locations listed clearly at once
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(group.members, key = { idx, m -> "dup_${group.id}_${idx}_${m.itemId}" }) { _, member ->
                            val item = state.allItemsById[member.itemId] ?: return@itemsIndexed
                            val isRemoved = member.itemId in removedIds
                            val loc = remember(item.folderPath) { Formatters.friendlyLocation(item.folderPath) }
                            val (locIcon, locAccent, locContainer) = locationVisualFor(loc.category)

                            CleanCard(
                                containerColor = if (isRemoved) {
                                    ext.dangerContainer.copy(alpha = 0.36f)
                                } else {
                                    ext.successContainer.copy(alpha = 0.32f)
                                },
                                borderColor = if (isRemoved) ext.danger.copy(alpha = 0.55f) else ext.success.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        setRemovedIdsFor(
                                            group,
                                            if (isRemoved) removedIds - member.itemId else removedIds + member.itemId
                                        )
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(locContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = locIcon,
                                            contentDescription = null,
                                            tint = locAccent,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = loc.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (member.suggestedKeep) {
                                                CompactTag(
                                                    text = "★ Best copy",
                                                    containerColor = ext.warningContainer,
                                                    contentColor = ext.warning
                                                )
                                            }
                                        }
                                        Text(
                                            text = loc.breadcrumb,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${item.displayName} · ${Formatters.formatShortDate(DateAndSourceRules.effectiveDateMillis(item))}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (isRemoved) ext.danger else ext.success
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isRemoved) Icons.Default.Close else Icons.Default.Check,
                                                contentDescription = null,
                                                tint = Color(0xFF14242A),
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (isRemoved) "Remove" else "Keep",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF14242A)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Footer: Keep / Delete stays primary; Shrink video is a clean secondary option
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (nextBiggerCard != null) {
                            CleanCard(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Only tiny savings (< 1 MB) left here",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "${nextBiggerCard.card.title} can save ${Formatters.formatBytes(nextBiggerCard.reclaimableBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(onClick = { onJumpToCard(nextBiggerCard.card) }) {
                                        Text("Jump →")
                                    }
                                }
                            }
                        }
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
                                "Safety rule: keep at least one copy.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.danger
                            )
                        }
                        Button(
                            onClick = {
                                onConfirmSet(group, removedIds)
                                advanceAfterConfirm(group.id)
                            },
                            enabled = canConfirm,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(
                                if (removedIds.isNotEmpty()) {
                                    "Keep $keptCount & mark ${removedIds.size} for trash"
                                } else {
                                    "Keep all copies"
                                }
                            )
                        }
                        if (keptVideoForShrink != null) {
                            SecondarySetVideoShrinkStrip(
                                video = keptVideoForShrink,
                                state = state,
                                labelPrefix = "Or shrink kept video",
                                onShrink = { openShrinkOptions(group.id, keptVideoForShrink) },
                                onTrim = { openTrimOptions(group.id, keptVideoForShrink) }
                            )
                        }
                    }
                }
            } else {
                // Similar sets / Video takes / Moments view
                val guided = state.guidedProgress?.takeIf { it.currentCard == card }
                val shrinkCandidateVideo = remember(focusedItem, group.members, removedIds, state.allItemsById) {
                    focusedItem?.takeIf { it.type == MediaType.VIDEO }
                        ?: group.members
                            .filter { it.itemId !in removedIds }
                            .mapNotNull { state.allItemsById[it.itemId] }
                            .firstOrNull { it.type == MediaType.VIDEO }
                }
                val videoSetCount = state.snapshot?.videoTakeGroups?.size ?: 0
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (card == CleanupCard.SIMILAR_SETS && videoSetCount > 0 && onOpenVideoSets != null) {
                        Surface(
                            onClick = onOpenVideoSets,
                            shape = RoundedCornerShape(12.dp),
                            color = ext.purpleContainer.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, ext.purple.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Also found $videoSetCount similar video set${if (videoSetCount == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "Review videos →",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ext.purple,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    if (guided != null) {
                        GuidedStepBanner(
                            stepNumber = guided.stepIndex + 1,
                            totalSteps = guided.totalSteps,
                            nextLabel = guided.nextCard?.let { nc ->
                                if (guided.nextCardBytes > 0L) "${nc.title} (${Formatters.formatBytes(guided.nextCardBytes)})"
                                else nc.title
                            },
                            onNextStep = onNextGuidedStep
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF0E1412))
                            .clickable(enabled = focusedItem != null) {
                                focusedItem?.let { previewModalGroupAndItem = group.id to it }
                            },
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
                                    onClick = { previewModalGroupAndItem = group.id to focusedItem },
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

                        val isFocusedRemoved = focusedMember.itemId in removedIds
                        Row(
                            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (focusedItem?.type == MediaType.VIDEO) {
                                SetVideoShrinkPill(
                                    item = focusedItem,
                                    state = state,
                                    onClick = { openShrinkOptions(group.id, focusedItem) }
                                )
                            }
                            Surface(
                                onClick = {
                                    setRemovedIdsFor(
                                        group,
                                        if (isFocusedRemoved) removedIds - focusedMember.itemId else removedIds + focusedMember.itemId
                                    )
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = if (isFocusedRemoved) ext.danger else ext.success
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        if (isFocusedRemoved) Icons.Default.Close else Icons.Default.Check,
                                        contentDescription = null,
                                        tint = Color(0xFF14242A),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        if (isFocusedRemoved) "Remove" else "Keep",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF14242A)
                                    )
                                }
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

                    if (focusedItem != null) {
                        val context = LocalContext.current
                        var focusedMeta by remember(focusedItem.id) {
                            mutableStateOf(MediaMetadataReader.initialFor(focusedItem))
                        }
                        LaunchedEffect(focusedItem.id) {
                            focusedMeta = MediaMetadataReader.read(context, focusedItem)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                focusedItem.displayName,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                buildString {
                                    append(Formatters.formatBytes(focusedItem.sizeBytes))
                                    if (focusedItem.width > 0 && focusedItem.height > 0) append(" · ${focusedItem.width}×${focusedItem.height}")
                                    if (focusedItem.durationMillis > 0L) append(" · ${Formatters.formatDuration(focusedItem.durationMillis)}")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AlwaysVisibleMetadataStrip(
                            metadata = focusedMeta,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp)
                        )
                        if (focusedMember.chips.isNotEmpty()) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(focusedMember.chips) { chip -> CompactTag(text = chip) }
                            }
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        itemsIndexed(group.members, key = { idx, member -> "set_${group.id}_${idx}_${member.itemId}" }) { idx, member ->
                            val item = state.allItemsById[member.itemId]
                            val isRemoved = member.itemId in removedIds
                            val isFocused = idx == focusedIndex
                            val shape = RoundedCornerShape(10.dp)
                            Box(
                                modifier = Modifier
                                    .size(width = 72.dp, height = 56.dp)
                                    .clip(shape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .border(
                                        width = if (isFocused) 2.dp else 1.dp,
                                        color = when {
                                            isFocused -> MaterialTheme.colorScheme.primary
                                            isRemoved -> ext.danger
                                            else -> ext.cardBorder
                                        },
                                        shape = shape
                                    )
                                    .clickable(
                                        onClickLabel = if (!isFocused) "Preview item"
                                            else if (isRemoved) "Keep item" else "Mark item to remove"
                                    ) {
                                        if (isFocused) {
                                            setRemovedIdsFor(
                                                group,
                                                if (isRemoved) removedIds - member.itemId else removedIds + member.itemId
                                            )
                                        } else {
                                            focusedIndexByGroup[group.id] = idx
                                        }
                                    }
                                    .padding(3.dp)
                            ) {
                                if (item != null) {
                                    AsyncImage(
                                        model = Uri.parse(item.uri),
                                        contentDescription = item.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(7.dp))
                                    )
                                }
                                if (member.suggestedKeep) {
                                    Icon(
                                        Icons.Default.Star,
                                        contentDescription = "Recommended",
                                        tint = Color(0xFFFBBF24),
                                        modifier = Modifier.align(Alignment.TopStart).padding(3.dp).size(12.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isRemoved) ext.dangerContainer else ext.successContainer,
                                    modifier = Modifier.align(Alignment.BottomCenter).padding(2.dp)
                                ) {
                                    Text(
                                        text = if (isRemoved) "Remove" else "Keep",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isRemoved) ext.danger else ext.success,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (nextBiggerCard != null) {
                            CleanCard(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Only tiny savings (< 1 MB) left here",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "${nextBiggerCard.card.title} can save ${Formatters.formatBytes(nextBiggerCard.reclaimableBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(onClick = { onJumpToCard(nextBiggerCard.card) }) {
                                        Text("Jump →")
                                    }
                                }
                            }
                        }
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
                                onClick = { onOpenCompare(card, group) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Compare, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Compare")
                            }
                            Button(
                                onClick = {
                                    onConfirmSet(group, removedIds)
                                    advanceAfterConfirm(group.id)
                                },
                                enabled = canConfirm,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text("Confirm")
                            }
                        }
                        if (shrinkCandidateVideo != null) {
                            SecondarySetVideoShrinkStrip(
                                video = shrinkCandidateVideo,
                                state = state,
                                labelPrefix = if (shrinkCandidateVideo.id == focusedItem?.id) "Shrink" else "Shrink kept",
                                onShrink = { openShrinkOptions(group.id, shrinkCandidateVideo) },
                                onTrim = { openTrimOptions(group.id, shrinkCandidateVideo) }
                            )
                        }
                    }
                }
            }
        }
    }

    previewModalGroupAndItem?.let { (gid, item) ->
        val group = sessionGroups.firstOrNull { it.id == gid }
        val currentRemoved = group?.let { removedIdsFor(it) } ?: emptySet()
        val isRem = item.id in currentRemoved
        MediaPreviewDialog(
            item = item,
            isSelected = isRem,
            onDismiss = { previewModalGroupAndItem = null },
            onToggleSelect = {
                if (group != null) {
                    setRemovedIdsFor(group, if (isRem) currentRemoved - item.id else currentRemoved + item.id)
                }
            },
            onShrinkVideo = if (item.type == MediaType.VIDEO) { { openShrinkOptions(gid, item) } } else null,
            onTrimVideo = if (item.type == MediaType.VIDEO) { { openTrimOptions(gid, item) } } else null,
            isSetReview = true
        )
    }

    shrinkDialogGroupAndItem?.let { (gid, video) ->
        val group = sessionGroups.firstOrNull { it.id == gid }
        ShrinkVideoDialog(
            video = video,
            isQueueBusy = state.isCompressingOrQueued,
            onDismiss = { shrinkDialogGroupAndItem = null },
            onConfirmShrink = { target ->
                if (group != null) {
                    setRemovedIdsFor(group, removedIdsFor(group) - video.id)
                }
                onShrinkVideo(video, target)
                shrinkDialogGroupAndItem = null
            }
        )
    }

    trimDialogGroupAndItem?.let { (gid, video) ->
        val group = sessionGroups.firstOrNull { it.id == gid }
        TrimVideoDialog(
            video = video,
            analyzer = analyzer,
            isQueueBusy = state.isCompressingOrQueued,
            onDismiss = { trimDialogGroupAndItem = null },
            onConfirmTrim = { startMs, endMs, target ->
                if (group != null) {
                    setRemovedIdsFor(group, removedIdsFor(group) - video.id)
                }
                onTrimVideo(video, startMs, endMs, target)
                trimDialogGroupAndItem = null
            }
        )
    }
}

@Composable
private fun SetVideoShrinkPill(
    item: MediaItem,
    state: CleanSpaceUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = CleanSpaceTheme.extended
    val activeJob = state.compressionJobForItem(item.id)
    val hasCompressedCopy = state.compressedHistory.any { it.originalItemId == item.id }
    val label = when {
        activeJob != null -> if (activeJob.progress > 0f) "Shrinking ${(activeJob.progress * 100).toInt()}%" else "Queued"
        hasCompressedCopy -> "Before / After"
        else -> "Shrink"
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = Color.Black.copy(alpha = 0.68f),
        border = BorderStroke(1.dp, ext.glassBorderBright),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (hasCompressedCopy && activeJob == null) Icons.Default.Compare else Icons.Default.Compress,
                contentDescription = label,
                tint = ext.teal,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun SecondarySetVideoShrinkStrip(
    video: MediaItem,
    state: CleanSpaceUiState,
    labelPrefix: String,
    onShrink: () -> Unit,
    onTrim: () -> Unit
) {
    val ext = CleanSpaceTheme.extended
    val activeJob = state.compressionJobForItem(video.id)
    val hasCompressedCopy = state.compressedHistory.any { it.originalItemId == video.id }
    val estimate = remember(video) {
        val target = VideoCompressionEstimator.recommendedTarget(video)
        VideoCompressionEstimator.estimate(video, target)
    }
    val text = when {
        activeJob != null -> "Queued · View progress"
        hasCompressedCopy -> "Before / After"
        estimate.likelyWorthwhile -> "$labelPrefix (~save ${Formatters.formatBytes(estimate.estimatedSavedBytes)})"
        else -> "$labelPrefix…"
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            onClick = onShrink,
            shape = RoundedCornerShape(12.dp),
            color = ext.glassSurface.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, ext.glassBorder),
            modifier = Modifier.weight(1.3f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (hasCompressedCopy && activeJob == null) Icons.Default.Compare else Icons.Default.Compress,
                    contentDescription = null,
                    tint = ext.teal,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Surface(
            onClick = onTrim,
            shape = RoundedCornerShape(12.dp),
            color = ext.glassSurface.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, ext.glassBorder),
            modifier = Modifier.weight(0.7f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCut,
                    contentDescription = null,
                    tint = ext.teal,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "Trim",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun locationVisualFor(category: LocationCategory): Triple<ImageVector, Color, Color> {
    val ext = CleanSpaceTheme.extended
    return when (category) {
        LocationCategory.CAMERA -> Triple(Icons.Outlined.CameraAlt, ext.success, ext.successContainer)
        LocationCategory.WHATSAPP -> Triple(Icons.Outlined.Forum, ext.teal, ext.tealContainer)
        LocationCategory.TELEGRAM -> Triple(Icons.AutoMirrored.Outlined.Send, ext.blue, ext.blueContainer)
        LocationCategory.DOWNLOADS -> Triple(Icons.Outlined.Download, ext.purple, ext.purpleContainer)
        LocationCategory.SCREENSHOTS -> Triple(Icons.Outlined.Screenshot, ext.cyan, ext.cyanContainer)
        LocationCategory.SOCIAL -> Triple(Icons.Outlined.PhotoLibrary, ext.warning, ext.warningContainer)
        LocationCategory.FOLDER -> Triple(Icons.Outlined.Folder, ext.slate, ext.slateContainer)
    }
}

private data class CompareStep(
    val leftIdx: Int,
    val rightIdx: Int,
    val nextQueueIdx: Int,
    val removedIds: Set<String>
)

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

    val ext = CleanSpaceTheme.extended
    val allIds = remember(group.id) { group.members.map { it.itemId } }
    val memberById = remember(group.id) { group.members.associateBy { it.itemId } }
    var leftIdx by remember(group.id) { mutableIntStateOf(0) }
    var rightIdx by remember(group.id) { mutableIntStateOf(1) }
    var nextQueueIdx by remember(group.id) { mutableIntStateOf(2) }
    var removedIds by remember(group.id) { mutableStateOf(emptySet<String>()) }
    var history by remember(group.id) { mutableStateOf<List<CompareStep>>(emptyList()) }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    // Video playback coordination: -1 = none, 0 = A playing, 1 = B playing, 2 = both synced (muted)
    var activePlayingSlot by remember(group.id) { mutableIntStateOf(-1) }
    var syncRestartSignal by remember(group.id) { mutableIntStateOf(0) }

    val leftItem = state.allItemsById[allIds[leftIdx]]
    val rightItem = state.allItemsById[allIds[rightIdx]]
    val hasVideos = leftItem?.type == MediaType.VIDEO || rightItem?.type == MediaType.VIDEO
    val bothVideos = leftItem?.type == MediaType.VIDEO && rightItem?.type == MediaType.VIDEO
    val totalRounds = (allIds.size - 1).coerceAtLeast(1)
    val currentRound = (nextQueueIdx - 1).coerceIn(1, totalRounds)

    fun recordStep() {
        history = history + CompareStep(leftIdx, rightIdx, nextQueueIdx, removedIds)
    }

    fun keepWinner(keepA: Boolean) {
        activePlayingSlot = -1
        recordStep()
        val loserId = if (keepA) allIds[rightIdx] else allIds[leftIdx]
        val updatedRemoved = removedIds + loserId
        removedIds = updatedRemoved
        if (nextQueueIdx < allIds.size) {
            if (keepA) rightIdx = nextQueueIdx else leftIdx = nextQueueIdx
            nextQueueIdx++
            scale = 1f
            offset = Offset.Zero
        } else {
            onFinishCompare(group, updatedRemoved)
        }
    }

    fun keepBoth() {
        activePlayingSlot = -1
        recordStep()
        if (nextQueueIdx < allIds.size) {
            rightIdx = nextQueueIdx
            nextQueueIdx++
            scale = 1f
            offset = Offset.Zero
        } else {
            onFinishCompare(group, removedIds)
        }
    }

    fun undoLast() {
        val prev = history.lastOrNull() ?: return
        activePlayingSlot = -1
        history = history.dropLast(1)
        leftIdx = prev.leftIdx
        rightIdx = prev.rightIdx
        nextQueueIdx = prev.nextQueueIdx
        removedIds = prev.removedIds
        scale = 1f
        offset = Offset.Zero
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = calmTopAppBarColors(),
                title = {
                    Column {
                        Text(
                            text = buildString {
                                append("Compare $currentRound of $totalRounds")
                                if (removedIds.isNotEmpty()) append(" · ${removedIds.size} marked to remove")
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (hasVideos) {
                                "Play A or B to compare · Choose which to keep"
                            } else {
                                "Pinch or double-tap to synced-zoom · Choose which to keep"
                            },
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
                    if (history.isNotEmpty()) {
                        IconButton(onClick = ::undoLast) {
                            Icon(Icons.Default.Undo, contentDescription = "Undo last choice")
                        }
                    }
                    if (bothVideos) {
                        TextButton(onClick = {
                            if (activePlayingSlot == 2) {
                                activePlayingSlot = -1
                            } else {
                                syncRestartSignal++
                                activePlayingSlot = 2
                            }
                        }) {
                            Icon(
                                if (activePlayingSlot == 2) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = ext.teal,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(if (activePlayingSlot == 2) "Pause" else "Sync")
                        }
                    } else if (scale > 1.05f) {
                        TextButton(onClick = { scale = 1f; offset = Offset.Zero }) {
                            Text("Reset zoom")
                        }
                    }
                }
            )
        }
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            val stacked = maxHeight > maxWidth

            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val photoZoomModifier = if (!hasVideos) {
                    Modifier
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 5f)
                                scale = newScale
                                offset = if (newScale > 1f) offset + pan else Offset.Zero
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.1f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.5f
                                    }
                                }
                            )
                        }
                } else Modifier

                val previewContainerModifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .then(photoZoomModifier)

                val panes: @Composable (Modifier) -> Unit = { paneModifier ->
                    ComparePane(
                        slotLetter = "A",
                        itemPositionLabel = "#${leftIdx + 1} of ${allIds.size}",
                        isRecommended = memberById[allIds[leftIdx]]?.suggestedKeep == true,
                        item = leftItem,
                        scale = scale,
                        offset = offset,
                        isPlayingRequested = activePlayingSlot == 0 || activePlayingSlot == 2,
                        forceMuted = activePlayingSlot == 2,
                        syncRestartSignal = syncRestartSignal,
                        onTogglePlay = {
                            activePlayingSlot = if (activePlayingSlot == 0 || activePlayingSlot == 2) -1 else 0
                        },
                        onPickKeepThis = { keepWinner(keepA = true) },
                        modifier = paneModifier
                    )
                    ComparePane(
                        slotLetter = "B",
                        itemPositionLabel = "#${rightIdx + 1} of ${allIds.size}",
                        isRecommended = memberById[allIds[rightIdx]]?.suggestedKeep == true,
                        item = rightItem,
                        scale = scale,
                        offset = offset,
                        isPlayingRequested = activePlayingSlot == 1 || activePlayingSlot == 2,
                        forceMuted = activePlayingSlot == 2,
                        syncRestartSignal = syncRestartSignal,
                        onTogglePlay = {
                            activePlayingSlot = if (activePlayingSlot == 1 || activePlayingSlot == 2) -1 else 1
                        },
                        onPickKeepThis = { keepWinner(keepA = false) },
                        modifier = paneModifier
                    )
                }

                if (stacked) {
                    Column(previewContainerModifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        panes(Modifier.weight(1f).fillMaxWidth())
                    }
                } else {
                    Row(previewContainerModifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        panes(Modifier.weight(1f).fillMaxHeight())
                    }
                }

                // Clear, positive bottom action row: choose what to KEEP (never backwards "Drop left/right")
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { keepWinner(keepA = true) },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = ext.success, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Keep A", maxLines = 1)
                    }

                    Button(
                        onClick = ::keepBoth,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(1.05f).heightIn(min = 48.dp)
                    ) {
                        Text("Keep both", maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = { keepWinner(keepA = false) },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = ext.success, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Keep B", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparePane(
    slotLetter: String,
    itemPositionLabel: String,
    isRecommended: Boolean,
    item: MediaItem?,
    scale: Float,
    offset: Offset,
    isPlayingRequested: Boolean,
    forceMuted: Boolean,
    syncRestartSignal: Int,
    onTogglePlay: () -> Unit,
    onPickKeepThis: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = CleanSpaceTheme.extended
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0E1412))
            .border(1.dp, ext.glassBorder, RoundedCornerShape(16.dp))
    ) {
        AnimatedContent(
            targetState = item,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "compare_slot_$slotLetter",
            modifier = Modifier.fillMaxSize()
        ) { targetItem ->
            if (targetItem == null) {
                Box(Modifier.fillMaxSize())
            } else if (targetItem.type == MediaType.VIDEO) {
                CompareInlineVideoStage(
                    item = targetItem,
                    isPlayingRequested = isPlayingRequested,
                    forceMuted = forceMuted,
                    syncRestartSignal = syncRestartSignal,
                    onTogglePlay = onTogglePlay,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                AsyncImage(
                    model = Uri.parse(targetItem.uri),
                    contentDescription = targetItem.displayName,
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
        }

        // Top-left slot identity badge (A / B + recommended star)
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color.Black.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "$slotLetter · $itemPositionLabel",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                if (isRecommended) {
                    Icon(
                        Icons.Default.Star,
                        contentDescription = "Recommended",
                        tint = Color(0xFFFBBF24),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }

        // Top-right direct "Keep A / Keep B" pill right on the pane
        Surface(
            onClick = onPickKeepThis,
            shape = RoundedCornerShape(999.dp),
            color = ext.success.copy(alpha = 0.92f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Keep $slotLetter",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        // Bottom always-visible metadata pill (Date & time, folder location, size)
        if (item != null) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 8.dp, vertical = if (item.type == MediaType.VIDEO) 34.dp else 8.dp)
            ) {
                Text(
                    text = buildString {
                        append(Formatters.formatDateTime(DateAndSourceRules.effectiveDateMillis(item)))
                        append(" · ${Formatters.friendlyLocation(item.folderPath).title}")
                        append(" · ${Formatters.formatBytes(item.sizeBytes)}")
                        if (item.durationMillis > 0L) append(" · ${Formatters.formatDuration(item.durationMillis)}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@AndroidOptIn(UnstableApi::class)
@Composable
private fun CompareInlineVideoStage(
    item: MediaItem,
    isPlayingRequested: Boolean,
    forceMuted: Boolean,
    syncRestartSignal: Int,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = CleanSpaceTheme.extended
    var userMuted by remember(item.id) { mutableStateOf(false) }
    var isActuallyPlaying by remember(item.id) { mutableStateOf(false) }
    var positionMs by remember(item.id) { mutableLongStateOf(0L) }
    var durationMs by remember(item.id) { mutableLongStateOf(item.durationMillis.coerceAtLeast(1L)) }

    val exoPlayer = remember(item.uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoMediaItem.fromUri(Uri.parse(item.uri)))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            playWhenReady = false
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && exoPlayer.duration > 0L) {
                    durationMs = exoPlayer.duration
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isActuallyPlaying = playing
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            runCatching { exoPlayer.release() }
        }
    }

    LaunchedEffect(exoPlayer, syncRestartSignal) {
        if (syncRestartSignal > 0 && isPlayingRequested) {
            exoPlayer.seekTo(0L)
        }
    }

    LaunchedEffect(exoPlayer, isPlayingRequested) {
        if (isPlayingRequested) exoPlayer.play() else exoPlayer.pause()
    }

    LaunchedEffect(exoPlayer, userMuted, forceMuted) {
        exoPlayer.volume = if (userMuted || forceMuted) 0f else 1f
    }

    LaunchedEffect(exoPlayer, isActuallyPlaying) {
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
            delay(if (isActuallyPlaying) 150L else 500L)
        }
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .clickable(onClick = onTogglePlay),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(AndroidColor.BLACK)
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { it.player = exoPlayer },
            modifier = Modifier.fillMaxSize()
        )

        if (!isActuallyPlaying) {
            Surface(
                onClick = onTogglePlay,
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.68f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Play video", tint = Color.White, modifier = Modifier.size(20.dp))
                    Text("Play", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Compact bottom video transport strip (play/pause + progress bar + mute)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(onClick = onTogglePlay, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = if (isActuallyPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isActuallyPlaying) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
            LinearProgressIndicator(
                progress = { progress },
                color = ext.teal,
                trackColor = Color.White.copy(alpha = 0.25f),
                modifier = Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(999.dp))
            )
            IconButton(
                onClick = { userMuted = !userMuted },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = if (userMuted || forceMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (userMuted || forceMuted) "Unmute" else "Mute",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
