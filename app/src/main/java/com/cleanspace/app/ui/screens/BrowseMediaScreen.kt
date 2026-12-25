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
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleanspace.app.ui.CleanSpaceUiState
import com.cleanspace.app.ui.CompressionJobStatus
import com.cleanspace.app.ui.Formatters
import com.cleanspace.app.ui.components.CompressVideoButton
import com.cleanspace.app.ui.components.CleanCard
import com.cleanspace.app.ui.components.CompactTag
import com.cleanspace.app.ui.components.CompressionQueueBanner
import com.cleanspace.app.ui.components.CompressionSavingsBanner
import com.cleanspace.app.ui.components.EmptyStateView
import com.cleanspace.app.ui.components.FileTypeIconTile
import com.cleanspace.app.ui.components.MediaPreviewDialog
import com.cleanspace.app.ui.components.ShrinkVideoDialog
import com.cleanspace.app.ui.components.calmTopAppBarColors
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.DecisionState
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.ports.ShrinkTarget
import com.cleanspace.core.rules.DateAndSourceRules
import com.cleanspace.core.rules.VideoCompressionEstimator

private enum class BrowseSubFilter(val label: String) {
    ALL("All"),
    OVER_100MB("> 100 MB"),
    LARGE_10_100MB("10–100 MB"),
    MEDIUM_1_10MB("1–10 MB"),
    SMALL_UNDER_1MB("< 1 MB"),
    OVER_50MB("> 50 MB"),
    FOUR_K("4K"),
    SHORT_VIDEO("Short <15s"),
    OVER_5MB("> 5 MB"),
    APKS("APKs"),
    PDFS("PDFs"),
    DOCS("Docs"),
    ARCHIVES("Archives"),
    AUDIO("Audio")
}

private class SourceChoice(val name: String, val count: Int, val bytes: Long)

private class BrowseResult(
    val items: List<MediaItem>,
    val sources: List<SourceChoice>,
    val sort: MediaSort,
    val viewKey: String
)

/** Other apps' folders carry the package name; show the app's own name when it is installed. */
internal fun sourceLabel(source: String, appNames: Map<String, String>): String {
    if (!source.startsWith(MediaSources.APP_PREFIX)) return source
    val pkg = source.removePrefix(MediaSources.APP_PREFIX)
    return appNames[pkg] ?: pkg
}

internal fun monthLabel(item: MediaItem): String =
    DateAndSourceRules.epochMillisToYearMonth(DateAndSourceRules.effectiveDateMillis(item)).label

@Composable
internal fun MonthHeader(label: String) {
    Text(
        label,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 6.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BrowseMediaScreen(
    initialType: MediaType?,
    initialSizeTier: String? = null,
    initialFolderPath: String? = null,
    initialSource: String? = null,
    state: CleanSpaceUiState,
    onBack: () -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAll: (Collection<String>) -> Unit,
    onDeselectAll: (Collection<String>) -> Unit,
    onSetDecision: (MediaItem, DecisionState) -> Unit,
    onShrinkVideo: (MediaItem, ShrinkTarget) -> Unit,
    onMoveToTrash: (MediaItem) -> Unit,
    onOpenCompressions: () -> Unit
) {
    val startSubFilter = remember(initialSizeTier) {
        when (initialSizeTier) {
            "HUGE" -> BrowseSubFilter.OVER_100MB
            "LARGE" -> BrowseSubFilter.LARGE_10_100MB
            "MEDIUM" -> BrowseSubFilter.MEDIUM_1_10MB
            "SMALL" -> BrowseSubFilter.SMALL_UNDER_1MB
            else -> BrowseSubFilter.ALL
        }
    }
    var selectedType by rememberSaveable(initialType) { mutableStateOf(initialType) }
    var subFilter by rememberSaveable(initialType, initialSizeTier) { mutableStateOf(startSubFilter) }
    var activeFolderFilter by rememberSaveable(initialFolderPath) { mutableStateOf(initialFolderPath) }
    var sourceFilter by rememberSaveable(initialSource) { mutableStateOf(initialSource) }
    var sortMode by rememberSaveable { mutableStateOf(MediaSort.LARGEST) }
    var gridMode by remember(initialType) { mutableStateOf(initialType != MediaType.FILE) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var visibleLimit by remember { mutableIntStateOf(150) }

    var previewItem by remember { mutableStateOf<MediaItem?>(null) }
    // Long-press starts selection mode: further taps on previews select instead of opening.
    var longPressSelecting by remember { mutableStateOf(false) }
    LaunchedEffect(state.selectedForRemoval.isEmpty()) {
        if (state.selectedForRemoval.isEmpty()) longPressSelecting = false
    }
    val selectByLongPress: (MediaItem) -> Unit = { pressed ->
        longPressSelecting = true
        if (pressed.id !in state.selectedForRemoval) onToggleSelect(pressed.id)
    }
    var shrinkDialogItem by remember { mutableStateOf<MediaItem?>(null) }

    val ext = CleanSpaceTheme.extended

    val allVisible = remember(state.allItemsById) {
        state.allItemsById.values.filter { !it.isTrashed }
    }

    val countsByType = remember(allVisible) {
        mapOf(
            null to allVisible.size,
            MediaType.VIDEO to allVisible.count { it.type == MediaType.VIDEO },
            MediaType.PHOTO to allVisible.count { it.type == MediaType.PHOTO },
            MediaType.FILE to allVisible.count { it.type == MediaType.FILE }
        )
    }

    val availableSubFilters = remember(selectedType) {
        when (selectedType) {
            MediaType.VIDEO -> listOf(
                BrowseSubFilter.ALL,
                BrowseSubFilter.OVER_50MB,
                BrowseSubFilter.OVER_100MB,
                BrowseSubFilter.FOUR_K,
                BrowseSubFilter.SHORT_VIDEO
            )
            MediaType.PHOTO -> listOf(
                BrowseSubFilter.ALL,
                BrowseSubFilter.OVER_5MB
            )
            MediaType.FILE -> listOf(
                BrowseSubFilter.ALL,
                BrowseSubFilter.PDFS,
                BrowseSubFilter.DOCS,
                BrowseSubFilter.APKS,
                BrowseSubFilter.ARCHIVES,
                BrowseSubFilter.AUDIO,
                BrowseSubFilter.OVER_50MB
            )
            null -> listOf(
                BrowseSubFilter.ALL,
                BrowseSubFilter.OVER_100MB,
                BrowseSubFilter.LARGE_10_100MB,
                BrowseSubFilter.MEDIUM_1_10MB,
                BrowseSubFilter.SMALL_UNDER_1MB
            )
        }
    }

    // Filtering and sorting a large library takes a while, so it runs in the background.
    val result by rememberInBackground(allVisible, selectedType, subFilter, sortMode, searchQuery, activeFolderFilter, sourceFilter) {
        val q = searchQuery.trim().lowercase()
        val folderNorm = activeFolderFilter?.replace('\\', '/')?.trimEnd('/')?.lowercase()
        val mb = 1024L * 1024L
        val sourceOf = MediaSources.lookup()
        val beforeSource = allVisible.filter { item ->
            if (selectedType != null && item.type != selectedType) return@filter false
            if (folderNorm != null) {
                val itemFolder = item.folderPath.replace('\\', '/').trimEnd('/').lowercase()
                if (itemFolder != folderNorm && !itemFolder.startsWith("$folderNorm/")) return@filter false
            }
            if (q.isNotEmpty() && !item.displayName.lowercase().contains(q) && !item.path.lowercase().contains(q)) {
                return@filter false
            }
            val lowerName = item.displayName.lowercase()
            when (subFilter) {
                BrowseSubFilter.ALL -> true
                BrowseSubFilter.OVER_50MB -> item.sizeBytes >= 50L * mb
                BrowseSubFilter.OVER_100MB -> item.sizeBytes >= 100L * mb
                BrowseSubFilter.LARGE_10_100MB -> item.sizeBytes in (10L * mb) until (100L * mb)
                BrowseSubFilter.MEDIUM_1_10MB -> item.sizeBytes in mb until (10L * mb)
                BrowseSubFilter.SMALL_UNDER_1MB -> item.sizeBytes < mb
                BrowseSubFilter.OVER_5MB -> item.sizeBytes >= 5L * mb
                BrowseSubFilter.FOUR_K -> item.width >= 3840 || item.height >= 3840
                BrowseSubFilter.SHORT_VIDEO -> item.type == MediaType.VIDEO && item.durationMillis in 1L..15_000L
                BrowseSubFilter.APKS -> lowerName.endsWith(".apk")
                BrowseSubFilter.PDFS -> lowerName.endsWith(".pdf")
                BrowseSubFilter.DOCS -> lowerName.substringAfterLast('.', "") in setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub")
                BrowseSubFilter.ARCHIVES -> lowerName.substringAfterLast('.', "") in setOf("zip", "rar", "7z", "tar", "gz")
                BrowseSubFilter.AUDIO -> lowerName.substringAfterLast('.', "") in setOf("mp3", "m4a", "wav", "ogg", "flac", "aac")
            }
        }
        val sources = beforeSource.groupBy(sourceOf)
            .map { (name, items) -> SourceChoice(name, items.size, items.sumOf { it.sizeBytes }) }
            .sortedByDescending { it.bytes }
        val list = if (sourceFilter == null) beforeSource else beforeSource.filter { sourceOf(it) == sourceFilter }
        BrowseResult(
            items = sortMedia(list, sortMode) { it },
            sources = sources,
            sort = sortMode,
            viewKey = listOf(selectedType, subFilter, sortMode, activeFolderFilter, sourceFilter).joinToString("|")
        )
    }
    val filteredItems = result?.items.orEmpty()
    val appNames = remember(state.snapshot) { state.snapshot?.appUsageItems.orEmpty().associate { it.packageName to it.appName } }

    val totalFilteredBytes = remember(filteredItems) { filteredItems.sumOf { it.sizeBytes } }
    val displayed = remember(filteredItems, visibleLimit) { filteredItems.take(visibleLimit) }

    val titleText = when (selectedType) {
        MediaType.VIDEO -> "All videos"
        MediaType.PHOTO -> "All photos"
        MediaType.FILE -> "All files"
        null -> "All media & files"
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = calmTopAppBarColors(),
                title = {
                    Column {
                        Text(titleText, style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${filteredItems.size} items · ${Formatters.formatBytes(totalFilteredBytes)}",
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
                    IconButton(onClick = { showSearch = !showSearch; if (!showSearch) searchQuery = "" }) {
                        Icon(
                            if (showSearch) Icons.Default.Close else Icons.Outlined.Search,
                            contentDescription = "Search"
                        )
                    }
                    if (selectedType != MediaType.FILE) {
                        IconButton(onClick = { gridMode = !gridMode }) {
                            Icon(
                                if (gridMode) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
                                contentDescription = if (gridMode) "List view" else "Grid view"
                            )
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
            if (showSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search filename or folder (e.g. WhatsApp, DCIM)…") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            // Primary media type filter bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    null to "All",
                    MediaType.VIDEO to "Videos",
                    MediaType.PHOTO to "Photos",
                    MediaType.FILE to "Files"
                ).forEach { (type, label) ->
                    val count = countsByType[type] ?: 0
                    if (type == null || count > 0) {
                        FilterChip(
                            selected = selectedType == type,
                            onClick = {
                                selectedType = type
                                subFilter = BrowseSubFilter.ALL
                                visibleLimit = 150
                                if (type == MediaType.FILE) gridMode = false
                            },
                            label = { Text("$label ($count)") }
                        )
                    }
                }
            }

            // Active folder filter pill (when opened from Biggest Apps granular folder breakdown)
            activeFolderFilter?.let { folderPath ->
                val loc = remember(folderPath) { Formatters.friendlyLocation(folderPath) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = true,
                        onClick = { activeFolderFilter = null },
                        label = { Text("Folder: ${loc.title}  ×") }
                    )
                }
            }

            // Secondary smart filter bar (size, 4K, source, file type)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SortChip(sortMode) { sortMode = it; visibleLimit = 150 }
                val sources = result?.sources.orEmpty()
                if (sources.size > 1 || sourceFilter != null) {
                    ChoiceChip(
                        selected = sourceFilter,
                        options = listOf<String?>(null) + sources.map { it.name },
                        label = { name ->
                            val source = sources.firstOrNull { it.name == name }
                            if (name == null) "From anywhere"
                            else sourceLabel(name, appNames) + (source?.let { " · ${it.count} · ${Formatters.formatBytes(it.bytes)}" } ?: "")
                        },
                        chipLabel = sourceFilter?.let { "From ${sourceLabel(it, appNames)}" } ?: "From anywhere",
                        onSelect = { sourceFilter = it; visibleLimit = 150 },
                        highlighted = sourceFilter != null
                    )
                }
                availableSubFilters.forEach { sf ->
                    FilterChip(
                        selected = subFilter == sf,
                        onClick = {
                            subFilter = sf
                            visibleLimit = 150
                        },
                        label = { Text(sf.label, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }

            // Live compression queue / history banner
            if (state.isCompressingOrQueued || (selectedType == MediaType.VIDEO && state.compressedHistory.isNotEmpty())) {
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

            if (result == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else if (filteredItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyStateView(
                        icon = Icons.Outlined.FilterList,
                        title = "No matching items",
                        subtitle = "Try switching media type or clearing your filter."
                    )
                }
            } else {
                val displayedIds = remember(displayed) { displayed.map { it.id } }
                val allDisplayedSelected = displayedIds.isNotEmpty() && displayedIds.all { it in state.selectedForRemoval }
                val compSummary = remember(selectedType, filteredItems) {
                    if (selectedType == MediaType.VIDEO) VideoCompressionEstimator.estimateLibrarySavings(filteredItems)
                    else null
                }

                // A new sorting or filter starts at the top of the list.
                val viewKey = result?.viewKey
                val listState = rememberSaveable(viewKey, saver = LazyListState.Saver) { LazyListState() }
                val sections = remember(displayed, result?.sort) {
                    if (result?.sort?.isByDate == true) displayed.groupBy { monthLabel(it) } else mapOf("" to displayed)
                }
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (compSummary != null && compSummary.shrinkableVideoCount > 0) {
                        item(key = "browse_comp_banner") {
                            CompressionSavingsBanner(
                                shrinkableCount = compSummary.shrinkableVideoCount,
                                estimatedSavedBytes = compSummary.totalEstimatedSavedBytes
                            )
                        }
                    }

                    item(key = "browse_bar") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (selectedType == MediaType.VIDEO) "Tap Play to watch · Tap tile to select" else "Tap to select · Tap zoom to inspect",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = {
                                    if (allDisplayedSelected) onDeselectAll(displayedIds) else onSelectAll(displayedIds)
                                }
                            ) {
                                Text(if (allDisplayedSelected) "Deselect" else "Select shown")
                            }
                        }
                    }

                    sections.forEach { (month, sectionItems) ->
                    if (month.isNotEmpty()) item(key = "month_$month") { MonthHeader(month) }
                    if (gridMode && selectedType != MediaType.FILE) {
                        val rows = sectionItems.chunked(3)
                        items(rows, key = { r -> "brow_${r.first().id}" }) { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { item ->
                                    val isSelected = item.id in state.selectedForRemoval
                                    BrowseGridTile(
                                        item = item,
                                        isSelected = isSelected,
                                        modifier = Modifier.weight(1f),
                                        onToggleSelect = { onToggleSelect(item.id) },
                                        onLongPress = { selectByLongPress(item) },
                                        onTapPreview = { if (longPressSelecting) onToggleSelect(item.id) else previewItem = item }
                                    )
                                }
                                repeat((3 - rowItems.size).coerceAtLeast(0)) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        items(sectionItems, key = { it.id }) { item ->
                            val isSelected = item.id in state.selectedForRemoval
                            CleanCard(
                                containerColor = if (isSelected) ext.dangerContainer.copy(alpha = 0.42f) else MaterialTheme.colorScheme.surfaceContainerLow,
                                borderColor = if (isSelected) ext.danger.copy(alpha = 0.6f) else ext.cardBorder,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .combinedClickable(
                                        onClick = { onToggleSelect(item.id) },
                                        onLongClick = { selectByLongPress(item) }
                                    )
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        if (item.type == MediaType.FILE) {
                                            FileTypeIconTile(
                                                fileName = item.displayName,
                                                sizeDp = 52,
                                                modifier = Modifier.combinedClickable(
                                                    onClick = { if (longPressSelecting) onToggleSelect(item.id) else previewItem = item },
                                                    onLongClick = { selectByLongPress(item) }
                                                )
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(68.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                    .combinedClickable(
                                                        onClick = { if (longPressSelecting) onToggleSelect(item.id) else previewItem = item },
                                                        onLongClick = { selectByLongPress(item) }
                                                    ),
                                                contentAlignment = Alignment.Center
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
                                                            .size(30.dp)
                                                            .clip(CircleShape)
                                                            .background(Color.Black.copy(alpha = 0.6f)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            Icons.Default.PlayArrow,
                                                            contentDescription = "Watch video",
                                                            tint = Color.White,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(item.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                buildString {
                                                    append(Formatters.formatBytes(item.sizeBytes))
                                                    if (item.durationMillis > 0L) append(" · ${Formatters.formatDuration(item.durationMillis)}")
                                                    append(" · ${Formatters.formatShortDate(DateAndSourceRules.effectiveDateMillis(item))}")
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            val loc = remember(item.folderPath) { Formatters.friendlyLocation(item.folderPath) }
                                            if (item.folderPath.isNotBlank()) {
                                                CompactTag(text = loc.title)
                                            }
                                        }
                                        Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect(item.id) })
                                    }

                                    if (item.type == MediaType.VIDEO) {
                                        val quickEst = remember(item.id) {
                                            VideoCompressionEstimator.estimate(item, VideoCompressionEstimator.recommendedTarget(item))
                                        }
                                        val activeJob = state.compressionJobForItem(item.id)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            OutlinedButton(
                                                onClick = { previewItem = item },
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Watch")
                                            }
                                            CompressVideoButton(
                                                item = item,
                                                job = activeJob,
                                                onClick = {
                                                    if (activeJob != null) onOpenCompressions()
                                                    else shrinkDialogItem = item
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                modifier = Modifier.weight(1.25f)
                                            )
                                        }
                                    } else if (item.type == MediaType.FILE) {
                                        val isPdf = item.displayName.lowercase().endsWith(".pdf") || item.mimeType == "application/pdf"
                                        OutlinedButton(
                                            onClick = { previewItem = item },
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
                    }

                    }

                    if (filteredItems.size > displayed.size) {
                        item(key = "load_more") {
                            OutlinedButton(
                                onClick = { visibleLimit += 150 },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Load more (${filteredItems.size - displayed.size} remaining)")
                            }
                        }
                    }

                    item { Spacer(Modifier.height(92.dp)) }
                }
            }
        }
    }

    previewItem?.let { item ->
        MediaPreviewDialog(
            item = item,
            isSelected = item.id in state.selectedForRemoval,
            onDismiss = { previewItem = null },
            onToggleSelect = { onToggleSelect(item.id) },
            onMoveToTrash = { onMoveToTrash(item) },
            onProtect = { onSetDecision(item, DecisionState.PROTECTED) },
            onShrinkVideo = if (item.type == MediaType.VIDEO) { { shrinkDialogItem = item } } else null
        )
    }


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
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BrowseGridTile(
    item: MediaItem,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onToggleSelect: () -> Unit,
    onLongPress: () -> Unit,
    onTapPreview: () -> Unit
) {
    val ext = CleanSpaceTheme.extended
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(
                width = if (isSelected) 2.5.dp else 1.dp,
                color = if (isSelected) ext.danger else ext.cardBorder,
                shape = RoundedCornerShape(14.dp)
            )
            .combinedClickable(onClick = onToggleSelect, onLongClick = onLongPress)
    ) {
        // Documents have no picture: show their type and name instead of an empty tile.
        if (item.type == MediaType.FILE) Column(
            modifier = Modifier.align(Alignment.Center).padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FileTypeIconTile(fileName = item.displayName, sizeDp = 38)
            Text(item.displayName, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else AsyncImage(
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
                    .background(Color.Black.copy(alpha = 0.6f))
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
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.48f))
                    .combinedClickable(onClick = onTapPreview, onLongClick = onLongPress),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.ZoomIn, contentDescription = "Preview", tint = Color.White, modifier = Modifier.size(15.dp))
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
                .padding(horizontal = 6.dp, vertical = 5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    Formatters.formatBytes(item.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                if (item.durationMillis > 0L) {
                    Text(
                        Formatters.formatDuration(item.durationMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.88f),
                        maxLines = 1
                    )
                }
            }
        }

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
                Icon(Icons.Default.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(15.dp))
            }
        }
    }
}
