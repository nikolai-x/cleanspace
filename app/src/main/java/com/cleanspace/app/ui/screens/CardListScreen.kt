package com.cleanspace.app.ui.screens

import com.cleanspace.core.rules.sortMedia
import com.cleanspace.core.rules.MediaSources
import com.cleanspace.core.rules.MediaSort
import com.cleanspace.app.ui.components.rememberInBackground
import com.cleanspace.app.ui.components.SortChip
import com.cleanspace.app.ui.components.ChoiceChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.LazyListState
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleanspace.app.BuildConfig
import com.cleanspace.app.ui.CleanSpaceUiState
import com.cleanspace.app.ui.CompressionJob
import com.cleanspace.app.ui.CompressionJobStatus
import com.cleanspace.app.ui.Formatters
import com.cleanspace.app.ui.components.CompressVideoButton
import com.cleanspace.app.ui.components.CleanCard
import com.cleanspace.app.ui.components.CompactTag
import com.cleanspace.app.ui.components.CompressionQueueBanner
import com.cleanspace.app.ui.components.CompressionSavingsBanner
import com.cleanspace.app.ui.components.EmptyStateView
import com.cleanspace.app.ui.components.FileTypeIconTile
import com.cleanspace.app.ui.components.GuidedStepBanner
import com.cleanspace.app.ui.components.LiveAnalysisBanner
import com.cleanspace.app.ui.components.MediaPreviewDialog
import com.cleanspace.app.ui.components.ShrinkVideoDialog
import com.cleanspace.app.ui.components.TrimVideoDialog
import com.cleanspace.app.ui.components.calmTopAppBarColors
import com.cleanspace.app.ui.components.cardDependsOnDeepAnalysis
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.DecisionState
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.model.SuggestedItem
import com.cleanspace.core.ports.ShrinkTarget
import com.cleanspace.core.rules.DateAndSourceRules
import com.cleanspace.core.rules.VideoCompressionEstimator
import com.cleanspace.platform.analyzer.AndroidAnalyzer
import kotlin.math.abs

private class CardListResult(
    val items: List<SuggestedItem>,
    val sources: List<Pair<String, Long>>,
    val sort: MediaSort,
    val viewKey: String
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun CardListScreen(
    card: CleanupCard,
    showSkippedOnly: Boolean,
    state: CleanSpaceUiState,
    analyzer: AndroidAnalyzer,
    onBack: () -> Unit,
    onNextGuidedStep: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAll: (Collection<String>) -> Unit,
    onDeselectAll: (Collection<String>) -> Unit,
    onSetDecision: (MediaItem, DecisionState) -> Unit,
    onClearDecision: (String) -> Unit,
    onShrinkVideo: (MediaItem, ShrinkTarget) -> Unit,
    onMoveToTrash: (MediaItem) -> Unit,
    onTrimVideo: (MediaItem, Long, Long, ShrinkTarget) -> Unit,
    onOpenCompressions: () -> Unit,
    onOpenSetGroup: (CleanupCard, String) -> Unit
) {
    val supportsPhotoGrid = card == CleanupCard.SCREENSHOTS ||
        card == CleanupCard.NOT_FROM_CAMERA ||
        card == CleanupCard.PROBABLY_NOT_KEEPERS
    var sortMode by rememberSaveable(card) { mutableStateOf(if (card == CleanupCard.SCREENSHOTS) MediaSort.OLDEST else MediaSort.LARGEST) }
    var sourceFilter by rememberSaveable(card) { mutableStateOf<String?>(null) }
    var mediaTypeFilter by remember(card) { mutableStateOf<MediaType?>(null) }
    var chipFilter by remember(card) { mutableStateOf<String?>(null) }
    var hideTinyItems by remember(card) { mutableStateOf(false) }
    var showSearch by remember(card) { mutableStateOf(false) }
    var searchQuery by remember(card) { mutableStateOf("") }
    var gridMode by remember { mutableStateOf(supportsPhotoGrid && !showSkippedOnly) }
    var swipeMode by remember { mutableStateOf(false) }
    var videoTab by remember(card) { mutableIntStateOf(0) } // Large Videos: 0=Biggest (flat, sorted), 1=Similar sets
    // Long-press starts selection mode: further taps on previews select instead of opening.
    var longPressSelecting by remember { mutableStateOf(false) }
    LaunchedEffect(state.selectedForRemoval.isEmpty()) {
        if (state.selectedForRemoval.isEmpty()) longPressSelecting = false
    }
    val selectByLongPress: (MediaItem) -> Unit = { pressed ->
        longPressSelecting = true
        if (pressed.id !in state.selectedForRemoval) onToggleSelect(pressed.id)
    }
    var fullScreenItem by remember { mutableStateOf<MediaItem?>(null) }
    var shrinkDialogItem by remember { mutableStateOf<MediaItem?>(null) }
    var trimDialogItem by remember { mutableStateOf<MediaItem?>(null) }

    val snap = state.snapshot
    val rawItems: List<SuggestedItem> = remember(snap, card, showSkippedOnly) {
        if (showSkippedOnly) {
            val skipped = snap?.skippedItemIds.orEmpty()
            skipped.mapNotNull { state.allItemsById[it] }.map {
                SuggestedItem(it, card, chips = listOf("Skipped"))
            }
        } else {
            when (card) {
                CleanupCard.LARGE_VIDEOS -> snap?.largeVideos.orEmpty()
                CleanupCard.NOT_FROM_CAMERA -> snap?.notFromCameraItems.orEmpty()
                CleanupCard.SCREENSHOTS -> snap?.screenshotItems.orEmpty()
                CleanupCard.PROBABLY_NOT_KEEPERS -> snap?.probablyNotKeeperItems.orEmpty()
                CleanupCard.FILES -> snap?.fileItems.orEmpty()
                else -> emptyList()
            }
        }
    }

    val videoCount = remember(rawItems) { rawItems.count { it.item.type == MediaType.VIDEO } }
    val photoCount = remember(rawItems) { rawItems.count { it.item.type == MediaType.PHOTO } }
    val showMediaTypeFilter = videoCount > 0 && photoCount > 0
    val hasTinyAndBigMix = remember(rawItems, card) {
        val mb = 1024L * 1024L
        if (card == CleanupCard.LARGE_VIDEOS) return@remember false
        rawItems.any { it.item.sizeBytes >= mb } && rawItems.any { it.item.sizeBytes < mb }
    }

    val quickChips: List<String> = remember(rawItems, card) {
        when (card) {
            CleanupCard.NOT_FROM_CAMERA -> emptyList() // the source menu covers these
            CleanupCard.LARGE_VIDEOS -> listOf("4K", "1080p", "> 100 MB", "> 250 MB")
            CleanupCard.PROBABLY_NOT_KEEPERS -> listOf("Blurry", "Dark", "Short video")
            CleanupCard.FILES -> listOf("PDF", "Docs", "APK", "Archive", "Audio", "> 50 MB")
            CleanupCard.SCREENSHOTS -> listOf("> 30 days", "> 6 months", "> 1 year")
            else -> emptyList()
        }
    }

    // Filtering and sorting a large library takes a while, so it runs in the background.
    val result by rememberInBackground(rawItems, mediaTypeFilter, chipFilter, hideTinyItems, searchQuery, card, sortMode, sourceFilter) {
        val q = searchQuery.trim().lowercase()
        val now = System.currentTimeMillis()
        val mb = 1024L * 1024L
        val dayMs = 86_400_000L
        val sourceOf = MediaSources.lookup()
        val beforeSource = rawItems.filter { s ->
            if (mediaTypeFilter != null && s.item.type != mediaTypeFilter) return@filter false
            if (hideTinyItems && s.item.sizeBytes < mb) return@filter false
            if (q.isNotEmpty() &&
                !s.item.displayName.lowercase().contains(q) &&
                !s.item.path.lowercase().contains(q)
            ) return@filter false
            val cf = chipFilter ?: return@filter true
            when (card) {
                CleanupCard.LARGE_VIDEOS -> when (cf) {
                    "4K" -> s.item.width >= 3840 || s.item.height >= 3840
                    "1080p" -> minOf(s.item.width, s.item.height) in 1080..2159
                    "> 100 MB" -> s.item.sizeBytes >= 100L * mb
                    "> 250 MB" -> s.item.sizeBytes >= 250L * mb
                    else -> true
                }
                CleanupCard.PROBABLY_NOT_KEEPERS -> when (cf) {
                    "Blurry" -> s.chips.any { it.contains("blurry", ignoreCase = true) }
                    "Dark" -> s.chips.any { it.contains("dark", ignoreCase = true) }
                    "Short video" -> s.item.type == MediaType.VIDEO
                    else -> true
                }
                CleanupCard.FILES -> {
                    val ext = s.item.displayName.substringAfterLast('.', "").lowercase()
                    when (cf) {
                        "PDF" -> ext == "pdf"
                        "Docs" -> ext in setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub")
                        "APK" -> ext == "apk"
                        "> 50 MB" -> s.item.sizeBytes >= 50L * mb
                        "Archive" -> ext in setOf("zip", "rar", "7z", "tar", "gz")
                        "Audio" -> ext in setOf("mp3", "m4a", "wav", "ogg", "flac", "aac")
                        else -> true
                    }
                }
                CleanupCard.SCREENSHOTS -> {
                    val age = now - DateAndSourceRules.effectiveDateMillis(s.item)
                    when (cf) {
                        "> 30 days" -> age >= 30L * dayMs
                        "> 6 months" -> age >= 180L * dayMs
                        "> 1 year" -> age >= 365L * dayMs
                        else -> true
                    }
                }
                else -> true
            }
        }
        val sources = beforeSource.groupBy { sourceOf(it.item) }
            .map { (name, items) -> name to items.sumOf { it.item.sizeBytes } }
            .sortedByDescending { it.second }
        val list = if (sourceFilter == null) beforeSource else beforeSource.filter { sourceOf(it.item) == sourceFilter }
        CardListResult(
            items = sortMedia(list, sortMode) { it.item },
            sources = sources,
            sort = sortMode,
            viewKey = listOf(card, sortMode, sourceFilter, chipFilter, mediaTypeFilter, hideTinyItems).joinToString("|")
        )
    }

    val sortedItems = result?.items.orEmpty()
    val shownSort = result?.sort ?: sortMode
    val appNames = remember(snap) { snap?.appUsageItems.orEmpty().associate { it.packageName to it.appName } }

    val totalBytes = remember(sortedItems) { sortedItems.sumOf { it.item.sizeBytes } }
    val summary = snap?.cardSummaries?.firstOrNull { it.card == card }
    val ext = CleanSpaceTheme.extended

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = calmTopAppBarColors(),
                title = {
                    Column {
                        Text(
                            if (showSkippedOnly) "Skipped items" else card.title,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (sortedItems.isNotEmpty()) {
                            Text(
                                "${sortedItems.size} items · ${Formatters.formatBytes(totalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    if ((card == CleanupCard.LARGE_VIDEOS && state.compressedHistory.isNotEmpty()) || state.isCompressingOrQueued) {
                        IconButton(onClick = onOpenCompressions) {
                            Icon(
                                Icons.Outlined.History,
                                contentDescription = "Compression queue & history",
                                tint = if (state.isCompressingOrQueued) ext.purple else MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                    if (rawItems.isNotEmpty()) {
                        IconButton(onClick = { showSearch = !showSearch; if (!showSearch) searchQuery = "" }) {
                            Icon(
                                if (showSearch) Icons.Default.Close else Icons.Outlined.Search,
                                contentDescription = "Search"
                            )
                        }
                        if (supportsPhotoGrid && !swipeMode) {
                            IconButton(onClick = { gridMode = !gridMode }) {
                                Icon(
                                    imageVector = if (gridMode) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
                                    contentDescription = if (gridMode) "List view" else "Grid view"
                                )
                            }
                        }
                        if (card != CleanupCard.LARGE_VIDEOS) {
                            IconButton(onClick = { swipeMode = !swipeMode }) {
                                Icon(
                                    Icons.Outlined.Swipe,
                                    contentDescription = "Swipe review",
                                    tint = if (swipeMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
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
        ) {
            val guided = state.guidedProgress?.takeIf { it.currentCard == card && !showSkippedOnly }
            if (guided != null) {
                GuidedStepBanner(
                    stepNumber = guided.stepIndex + 1,
                    totalSteps = guided.totalSteps,
                    nextLabel = guided.nextCard?.let { nc ->
                        if (guided.nextCardBytes > 0L) "${nc.title} (${Formatters.formatBytes(guided.nextCardBytes)})"
                        else nc.title
                    },
                    onNextStep = onNextGuidedStep,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            if (showSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search filename or folder…") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            if (rawItems.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SortChip(sortMode) { sortMode = it }
                    val sources = result?.sources.orEmpty()
                    if (sources.size > 1 || sourceFilter != null) {
                        ChoiceChip(
                            selected = sourceFilter,
                            options = listOf<String?>(null) + sources.map { it.first },
                            label = { name ->
                                val bytes = sources.firstOrNull { it.first == name }?.second
                                if (name == null) "From anywhere"
                                else sourceLabel(name, appNames) + (bytes?.let { " · ${Formatters.formatBytes(it)}" } ?: "")
                            },
                            chipLabel = sourceFilter?.let { "From ${sourceLabel(it, appNames)}" } ?: "From anywhere",
                            onSelect = { sourceFilter = it },
                            highlighted = sourceFilter != null
                        )
                    }
                    if (showMediaTypeFilter || hasTinyAndBigMix || quickChips.isNotEmpty()) FilterChip(
                        selected = mediaTypeFilter == null && chipFilter == null && !hideTinyItems,
                        onClick = {
                            mediaTypeFilter = null
                            chipFilter = null
                            hideTinyItems = false
                        },
                        label = { Text("All (${rawItems.size})") }
                    )
                    if (hasTinyAndBigMix) {
                        FilterChip(
                            selected = hideTinyItems,
                            onClick = { hideTinyItems = !hideTinyItems },
                            label = { Text("> 1 MB") }
                        )
                    }
                    if (showMediaTypeFilter) {
                        FilterChip(
                            selected = mediaTypeFilter == MediaType.VIDEO,
                            onClick = {
                                mediaTypeFilter = if (mediaTypeFilter == MediaType.VIDEO) null else MediaType.VIDEO
                            },
                            label = { Text("Videos ($videoCount)") }
                        )
                        FilterChip(
                            selected = mediaTypeFilter == MediaType.PHOTO,
                            onClick = {
                                mediaTypeFilter = if (mediaTypeFilter == MediaType.PHOTO) null else MediaType.PHOTO
                            },
                            label = { Text("Photos ($photoCount)") }
                        )
                    }
                    quickChips.forEach { label ->
                        FilterChip(
                            selected = chipFilter == label,
                            onClick = {
                                chipFilter = if (chipFilter == label) null else label
                            },
                            label = { Text(label) }
                        )
                    }
                }
            }

            // Live compression queue / history banner
            if (state.isCompressingOrQueued || (card == CleanupCard.LARGE_VIDEOS && state.compressedHistory.isNotEmpty())) {
                val activeJob = state.activeCompressionJob
                CompressionQueueBanner(
                    activeName = activeJob?.let { "${it.item.displayName} (${it.target.label})" },
                    activeProgress = activeJob?.progress ?: 0f,
                    queuedCount = state.queuedCompressionJobs.size,
                    completedCount = state.compressedHistory.size,
                    totalReductionText = Formatters.formatBytes(state.totalCompressionReductionBytes),
                    onOpenQueue = onOpenCompressions,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            // Batch queue button when multiple videos are selected on Large Videos
            val selectedVideos = remember(sortedItems, state.selectedForRemoval) {
                sortedItems
                    .map { it.item }
                    .filter { it.type == MediaType.VIDEO && it.id in state.selectedForRemoval }
            }

            if (card == CleanupCard.LARGE_VIDEOS && videoTab == 0 && sortedItems.isNotEmpty()) {
                val allVideoIds = sortedItems.filter { it.item.type == MediaType.VIDEO }.map { it.item.id }
                val allVideosSelected = allVideoIds.isNotEmpty() && allVideoIds.all { it in state.selectedForRemoval }
                val target = if (selectedVideos.isNotEmpty()) selectedVideos else sortedItems.map { it.item }
                val estSaved = remember(target) { VideoCompressionEstimator.estimateLibrarySavings(target).totalEstimatedSavedBytes }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { if (allVideosSelected) onDeselectAll(allVideoIds) else onSelectAll(allVideoIds) }) {
                        Text(if (allVideosSelected) "Clear selection" else "Select all ${allVideoIds.size}")
                    }
                    Spacer(Modifier.weight(1f))
                    if (estSaved > 0L) {
                        Text(
                            "Compressing could save ~${Formatters.formatBytes(estSaved)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.success
                        )
                    }
                }
            }

            // Warning banner (e.g. WhatsApp/Telegram)
            summary?.warningBanner?.let { warn ->
                CleanCard(
                    containerColor = ext.warningContainer.copy(alpha = 0.55f),
                    borderColor = ext.warning.copy(alpha = 0.35f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(
                        warn,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (state.isAnalyzing && cardDependsOnDeepAnalysis(card)) {
                LiveAnalysisBanner(
                    isScanning = false,
                    analyzedCount = state.analyzedMediaCount,
                    totalMediaCount = state.totalMediaCount,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            if (result == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else if (sortedItems.isEmpty()) {
                val needsAllFilesForFilesCard = card == CleanupCard.FILES &&
                    BuildConfig.IS_FULL_FLAVOR &&
                    !state.hasAllFilesPermission
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyStateView(
                        icon = Icons.Outlined.AutoAwesome,
                        title = when {
                            needsAllFilesForFilesCard -> "Allow All Files Access for PDFs & Files"
                            state.isAnalyzing && cardDependsOnDeepAnalysis(card) -> "Still analyzing your library"
                            else -> "Nothing to clean here"
                        },
                        subtitle = when {
                            needsAllFilesForFilesCard -> "CleanSpace needs All Files Access to scan PDFs, Documents, Downloads, APKs, and Archives on your phone."
                            state.isAnalyzing && cardDependsOnDeepAnalysis(card) -> "Suggestions will appear automatically as CleanSpace finishes checking your photos."
                            else -> "All items in this category have been reviewed or none were found."
                        },
                        action = if (needsAllFilesForFilesCard) {
                            {
                                Button(onClick = onRequestAllFilesAccess, shape = RoundedCornerShape(12.dp)) {
                                    Text("Allow All Files Access")
                                }
                            }
                        } else null
                    )
                }
            } else if (swipeMode) {
                SwipeReviewPane(
                    sessionKey = "${card.name}_${showSkippedOnly}_${sortMode}_${mediaTypeFilter}_${chipFilter}_${sourceFilter}_$searchQuery",
                    initialItems = sortedItems,
                    onRemove = { item -> onToggleSelect(item.id) },
                    onKeep = { item -> onSetDecision(item, DecisionState.KEEP) },
                    onSkip = { item -> onSetDecision(item, DecisionState.SKIPPED) },
                    onUndo = { item ->
                        onClearDecision(item.id)
                        if (item.id in state.selectedForRemoval) onToggleSelect(item.id)
                    },
                    onPlayVideo = { item -> fullScreenItem = item }
                )
            } else {
                val grouped = remember(sortedItems, shownSort) {
                    // By date means one timeline, not a separate one inside every group.
                    if (shownSort.isByDate) sortedItems.groupBy { monthLabel(it.item) }
                    else if (card == CleanupCard.LARGE_VIDEOS) mapOf("Biggest videos" to sortedItems)
                    else sortedItems.groupBy { it.subGroup.ifBlank { "All items" } }
                }
                val compSummary = remember(card, sortedItems) {
                    if (card == CleanupCard.LARGE_VIDEOS) {
                        VideoCompressionEstimator.estimateLibrarySavings(sortedItems.map { it.item })
                    } else null
                }

                // A new sorting or filter starts at the top of the list.
                val viewKey = result?.viewKey
                val listState = rememberSaveable(viewKey, saver = LazyListState.Saver) { LazyListState() }
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Similar videos & multiple takes section at top of Large Videos card
                    val takeGroups = snap?.videoTakeGroups.orEmpty()
                    if (card == CleanupCard.LARGE_VIDEOS && takeGroups.isNotEmpty()) {
                        item(key = "video_tabs") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = videoTab == 0, onClick = { videoTab = 0 }, label = { Text("Biggest") })
                                FilterChip(selected = videoTab == 1, onClick = { videoTab = 1 }, label = { Text("Similar sets (${takeGroups.size})") })
                            }
                        }
                    }
                    if (card == CleanupCard.LARGE_VIDEOS && takeGroups.isNotEmpty() && videoTab == 1) {
                        item(key = "takes_hdr") {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "Similar videos (${takeGroups.size} set${if (takeGroups.size == 1) "" else "s"})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Swipe through repeated clips, watch & keep the best take",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        items(takeGroups, key = { "take_${it.id}" }) { takeGroup ->
                            val previewUris = remember(takeGroup.id, state.allItemsById) {
                                takeGroup.members
                                    .mapNotNull { state.allItemsById[it.itemId]?.uri }
                                    .take(4)
                            }
                            CleanCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .combinedClickable(onClick = { onOpenSetGroup(CleanupCard.LARGE_VIDEOS, takeGroup.id) })
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(takeGroup.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(
                                                takeGroup.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                Formatters.formatBytes(takeGroup.totalReclaimableBytes),
                                                fontWeight = FontWeight.Bold,
                                                color = ext.success
                                            )
                                            Icon(
                                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (previewUris.isNotEmpty()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            previewUris.forEach { uri ->
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(54.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    AsyncImage(
                                                        model = Uri.parse(uri),
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                    Icon(
                                                        Icons.Default.PlayArrow,
                                                        contentDescription = null,
                                                        tint = Color.White.copy(alpha = 0.85f),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            repeat((4 - previewUris.size).coerceAtLeast(0)) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val showFlatList = !(card == CleanupCard.LARGE_VIDEOS && videoTab == 1 && takeGroups.isNotEmpty())
                    (if (showFlatList) grouped else emptyMap()).forEach { (groupName, groupItems) ->
                        val groupIds = groupItems.map { it.item.id }
                        val allSelected = groupIds.all { it in state.selectedForRemoval }
                        val groupBytes = groupItems.sumOf { it.item.sizeBytes }

                        item(key = "hdr_$groupName") {
                            Column(
                                modifier = Modifier.padding(top = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = groupName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${groupItems.size} items · ${Formatters.formatBytes(groupBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            if (allSelected) onDeselectAll(groupIds) else onSelectAll(groupIds)
                                        }
                                    ) {
                                        Text(if (allSelected) "Deselect" else "Select all")
                                    }
                                }

                                val waOriginals = groupItems.filter { "Original in Camera" in it.chips }
                                if (waOriginals.isNotEmpty()) {
                                    val bytes = waOriginals.sumOf { it.item.sizeBytes }
                                    OutlinedButton(
                                        onClick = { onSelectAll(waOriginals.map { it.item.id }) },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Select all with Original in Camera (${waOriginals.size} · ${Formatters.formatBytes(bytes)})")
                                    }
                                }
                            }
                        }

                        if (gridMode) {
                            val rows = groupItems.chunked(3)
                            items(rows, key = { row -> "grid_${groupName}_${row.first().item.id}" }) { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowItems.forEach { suggested ->
                                        val item = suggested.item
                                        val isSelected = item.id in state.selectedForRemoval
                                        PhotoGridTile(
                                            suggested = suggested,
                                            isSelected = isSelected,
                                            modifier = Modifier.weight(1f),
                                            onToggleSelect = { onToggleSelect(item.id) },
                                            onLongPress = { selectByLongPress(item) },
                                            onTapPreview = { if (longPressSelecting) onToggleSelect(item.id) else fullScreenItem = item }
                                        )
                                    }
                                    repeat((3 - rowItems.size).coerceAtLeast(0)) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        } else {
                            items(groupItems, key = { "item_${groupName}_${it.item.id}" }) { suggested ->
                                val item = suggested.item
                                val isSelected = item.id in state.selectedForRemoval
                                SuggestedItemCard(
                                    suggested = suggested,
                                    isSelected = isSelected,
                                    analyzer = analyzer,
                                    showShrinkAction = card == CleanupCard.LARGE_VIDEOS && item.type == MediaType.VIDEO,
                                    compressionJob = state.compressionJobForItem(item.id),
                                    onToggleSelect = { onToggleSelect(item.id) },
                                    onLongPress = { selectByLongPress(item) },
                                    onTapPreview = { if (longPressSelecting) onToggleSelect(item.id) else fullScreenItem = item },
                                    onShrink = {
                                        if (state.compressionJobForItem(item.id) != null) onOpenCompressions()
                                        else shrinkDialogItem = item
                                    },
                                    onTrim = {
                                        if (state.compressionJobForItem(item.id) != null) onOpenCompressions()
                                        else trimDialogItem = item
                                    }
                                )
                            }
                        }
                    }

                    item { Spacer(Modifier.height(92.dp)) }
                }
            }
        }
    }

    // Full-screen video player & zoomable photo preview modal
    fullScreenItem?.let { item ->
        MediaPreviewDialog(
            item = item,
            isSelected = item.id in state.selectedForRemoval,
            onDismiss = { fullScreenItem = null },
            onToggleSelect = { onToggleSelect(item.id) },
            onMoveToTrash = { onMoveToTrash(item) },
            onProtect = { onSetDecision(item, DecisionState.PROTECTED) },
            onShrinkVideo = if (item.type == MediaType.VIDEO) { { shrinkDialogItem = item } } else null,
            onTrimVideo = if (item.type == MediaType.VIDEO) { { trimDialogItem = item } } else null
        )
    }

    // Video Shrink quality picker dialog with live bitrate/size savings estimate
    shrinkDialogItem?.let { video ->
        ShrinkVideoDialog(
            video = video,
            isQueueBusy = state.isCompressingOrQueued,
            onDismiss = { shrinkDialogItem = null },
            onConfirmShrink = { chosen ->
                onShrinkVideo(video, chosen)
                shrinkDialogItem = null
            }
        )
    }

    // Interactive Video Trim dialog with filmstrip, live preview & smart dead-ends suggestion
    trimDialogItem?.let { video ->
        TrimVideoDialog(
            video = video,
            analyzer = analyzer,
            isQueueBusy = state.isCompressingOrQueued,
            onDismiss = { trimDialogItem = null },
            onConfirmTrim = { startMs, endMs, target ->
                onTrimVideo(video, startMs, endMs, target)
                trimDialogItem = null
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoGridTile(
    suggested: SuggestedItem,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onToggleSelect: () -> Unit,
    onLongPress: () -> Unit,
    onTapPreview: () -> Unit
) {
    val item = suggested.item
    val ext = CleanSpaceTheme.extended

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(
                if (isSelected) {
                    Modifier.border(2.5.dp, ext.danger, RoundedCornerShape(14.dp))
                } else {
                    Modifier.border(1.dp, ext.cardBorder, RoundedCornerShape(14.dp))
                }
            )
            .combinedClickable(
                onClick = onToggleSelect,
                onLongClick = onLongPress
            )
    ) {
        AsyncImage(
            model = Uri.parse(item.uri),
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (item.type == MediaType.VIDEO) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f))
                    .combinedClickable(onClick = onTapPreview, onLongClick = onLongPress),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = "Watch video",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Bottom readability scrim with size & first tag
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                    )
                )
                .padding(horizontal = 6.dp, vertical = 5.dp)
        ) {
            Column {
                Text(
                    text = Formatters.formatBytes(item.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                suggested.chips.firstOrNull()?.let { chip ->
                    Text(
                        text = chip,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Preview zoom button top-left
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f))
                .combinedClickable(onClick = onTapPreview, onLongClick = onLongPress),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Outlined.ZoomIn,
                contentDescription = "Preview",
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
        }

        // Selection circle top-right
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(if (isSelected) ext.danger else Color.Black.copy(alpha = 0.35f))
                .border(1.5.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun SuggestedItemCard(
    suggested: SuggestedItem,
    isSelected: Boolean,
    analyzer: AndroidAnalyzer,
    showShrinkAction: Boolean,
    compressionJob: CompressionJob?,
    onToggleSelect: () -> Unit,
    onLongPress: () -> Unit,
    onTapPreview: () -> Unit,
    onShrink: () -> Unit,
    onTrim: () -> Unit
) {
    val item = suggested.item
    val ext = CleanSpaceTheme.extended

    CleanCard(
        containerColor = if (isSelected) {
            ext.dangerContainer.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        borderColor = if (isSelected) ext.danger.copy(alpha = 0.6f) else ext.cardBorder,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(
                onClick = onToggleSelect,
                onLongClick = onLongPress
            )
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (item.type == MediaType.VIDEO) {
                VideoFilmstripPreview(item = item, analyzer = analyzer, onClick = onTapPreview)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (item.type) {
                    MediaType.PHOTO -> AsyncImage(
                        model = Uri.parse(item.uri),
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .combinedClickable(onClick = onTapPreview, onLongClick = onLongPress)
                    )
                    MediaType.FILE -> FileTypeIconTile(
                        fileName = item.displayName,
                        sizeDp = 50,
                        modifier = Modifier.combinedClickable(onClick = onTapPreview, onLongClick = onLongPress)
                    )
                    MediaType.VIDEO -> Unit
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        item.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        buildString {
                            append(Formatters.formatBytes(item.sizeBytes))
                            if (item.durationMillis > 0L) append(" · ${Formatters.formatDuration(item.durationMillis)}")
                            if (item.type == MediaType.FILE && item.folderPath.isNotBlank()) {
                                append(" · ${Formatters.friendlyLocation(item.folderPath).title}")
                            }
                            append(" · ${Formatters.formatShortDate(DateAndSourceRules.effectiveDateMillis(item))}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (suggested.chips.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            suggested.chips.forEach { chip ->
                                CompactTag(text = chip)
                            }
                        }
                    }
                }
                Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
            }
            if (showShrinkAction) {
                val quickEst = remember(item.id) {
                    VideoCompressionEstimator.estimate(item, VideoCompressionEstimator.recommendedTarget(item))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onTapPreview,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(0.9f)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Watch", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onTrim,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(0.85f)
                    ) {
                        Icon(Icons.Outlined.ContentCut, contentDescription = null, tint = ext.teal, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Trim", maxLines = 1)
                    }
                    CompressVideoButton(
                        item = item,
                        job = compressionJob,
                        onClick = onShrink,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(1.25f)
                    )
                }
            } else if (item.type == MediaType.VIDEO) {
                OutlinedButton(
                    onClick = onTapPreview,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Watch video")
                }
            } else if (item.type == MediaType.FILE) {
                val isPdf = item.displayName.lowercase().endsWith(".pdf") || item.mimeType == "application/pdf"
                OutlinedButton(
                    onClick = onTapPreview,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isPdf) "Preview PDF" else "Inspect / Open file")
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoFilmstripPreview(
    item: MediaItem,
    analyzer: AndroidAnalyzer,
    onClick: () -> Unit
) {
    var frames by remember(item.id) { mutableStateOf<List<Bitmap>>(emptyList()) }
    LaunchedEffect(item.id) {
        frames = analyzer.extractFilmstripFrames(item, count = 4)
    }
    if (frames.isNotEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(78.dp)
                .clip(RoundedCornerShape(12.dp))
                .combinedClickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                frames.forEach { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = "Watch video",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwipeReviewPane(
    sessionKey: String,
    initialItems: List<SuggestedItem>,
    onRemove: (MediaItem) -> Unit,
    onKeep: (MediaItem) -> Unit,
    onSkip: (MediaItem) -> Unit,
    onUndo: (MediaItem) -> Unit,
    onPlayVideo: (MediaItem) -> Unit
) {
    val ext = CleanSpaceTheme.extended
    // Freeze the queue for this swipe session so reactive DB updates (KEEP/SKIP) never skip the next photo
    val items = remember(sessionKey) { initialItems }
    var index by remember(sessionKey) { mutableIntStateOf(0) }
    val history = remember(sessionKey) { mutableStateListOf<MediaItem>() }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }

    val current = items.getOrNull(index)
    if (current == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyStateView(
                icon = Icons.Default.CheckCircle,
                title = "Swipe review complete",
                subtitle = "You reviewed all ${items.size} items in this category."
            )
        }
        return
    }

    val swipeStamp = when {
        dragX < -60f -> Triple("REMOVE", ext.danger, (abs(dragX) / 160f).coerceIn(0f, 1f))
        dragX > 60f -> Triple("KEEP", ext.success, (abs(dragX) / 160f).coerceIn(0f, 1f))
        dragY < -60f -> Triple("SKIP", ext.warning, (abs(dragY) / 160f).coerceIn(0f, 1f))
        else -> null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CompactTag(
                text = "${index + 1} of ${items.size}",
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
            TextButton(
                enabled = history.isNotEmpty(),
                onClick = {
                    val last = history.removeAt(history.lastIndex)
                    onUndo(last)
                    index = (index - 1).coerceAtLeast(0)
                }
            ) {
                Icon(Icons.Default.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Undo")
            }
        }

        CleanCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(vertical = 8.dp)
                .graphicsLayer {
                    translationX = dragX * 0.45f
                    translationY = dragY * 0.25f
                    rotationZ = (dragX / 35f).coerceIn(-10f, 10f)
                }
                .pointerInput(current.item.id) {
                    detectDragGestures(
                        onDragEnd = {
                            when {
                                dragX < -120f -> {
                                    history.add(current.item)
                                    onRemove(current.item)
                                    index++
                                }
                                dragX > 120f -> {
                                    history.add(current.item)
                                    onKeep(current.item)
                                    index++
                                }
                                dragY < -120f -> {
                                    history.add(current.item)
                                    onSkip(current.item)
                                    index++
                                }
                            }
                            dragX = 0f
                            dragY = 0f
                        },
                        onDragCancel = {
                            dragX = 0f
                            dragY = 0f
                        },
                        onDrag = { _, dragAmount ->
                            dragX += dragAmount.x
                            dragY += dragAmount.y
                        }
                    )
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0E1412)),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = Uri.parse(current.item.uri),
                        contentDescription = current.item.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (current.item.type == MediaType.VIDEO) {
                        Surface(
                            onClick = { onPlayVideo(current.item) },
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Black.copy(alpha = 0.72f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Watch", tint = Color.White)
                                Text("Watch video", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    if (swipeStamp != null) {
                        val (label, color, alpha) = swipeStamp
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = color.copy(alpha = 0.2f * alpha),
                            border = BorderStroke(2.dp, color.copy(alpha = alpha)),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = color.copy(alpha = alpha),
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
                Text(
                    "${current.item.displayName} · ${Formatters.formatBytes(current.item.sizeBytes)}",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    current.chips.forEach { chip -> CompactTag(text = chip) }
                }
            }
        }

        // Tactile circular action controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledTonalIconButton(
                    onClick = {
                        history.add(current.item)
                        onRemove(current.item)
                        index++
                    },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = ext.dangerContainer,
                        contentColor = ext.danger
                    ),
                    modifier = Modifier.size(60.dp)
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove", modifier = Modifier.size(26.dp))
                }
                Text("Remove", style = MaterialTheme.typography.labelSmall, color = ext.danger)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledTonalIconButton(
                    onClick = {
                        history.add(current.item)
                        onSkip(current.item)
                        index++
                    },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Skip", modifier = Modifier.size(22.dp))
                }
                Text("Skip", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledTonalIconButton(
                    onClick = {
                        history.add(current.item)
                        onKeep(current.item)
                        index++
                    },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = ext.successContainer,
                        contentColor = ext.success
                    ),
                    modifier = Modifier.size(60.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = "Keep", modifier = Modifier.size(26.dp))
                }
                Text("Keep", style = MaterialTheme.typography.labelSmall, color = ext.success)
            }
        }
    }
}
