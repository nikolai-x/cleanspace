package com.cleanspace.app.ui.screens

import com.cleanspace.core.rules.MediaSources
import com.cleanspace.core.rules.MediaSort
import com.cleanspace.app.ui.components.rememberInBackground
import com.cleanspace.app.ui.components.SortChip
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Apps
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.cleanspace.app.ui.components.SoftButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleanspace.app.BuildConfig
import com.cleanspace.app.ui.AppScreen
import com.cleanspace.app.ui.CleanSpaceUiState
import com.cleanspace.app.ui.Formatters
import com.cleanspace.app.ui.components.categoryIconFor
import com.cleanspace.app.ui.components.CleanCard
import com.cleanspace.app.ui.components.CompressionQueueBanner
import com.cleanspace.app.ui.components.EmptyStateView
import com.cleanspace.app.ui.components.BottomTabs
import com.cleanspace.app.ui.components.RoundIconButton
import com.cleanspace.app.ui.components.PrimaryActionButton
import com.cleanspace.app.ui.components.LiveAnalysisBanner
import com.cleanspace.app.ui.components.LiveDiscoveryPill
import com.cleanspace.app.ui.components.NavTabItem
import com.cleanspace.app.ui.components.StorageBar
import com.cleanspace.app.ui.components.cardDependsOnDeepAnalysis
import com.cleanspace.app.ui.components.glassSource
import com.cleanspace.app.ui.components.rememberGlassBackdrop
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.CardSummary
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.model.MonthSummary
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    state: CleanSpaceUiState,
    hasSelectionBar: Boolean,
    onSelectTab: (Int) -> Unit,
    onFullRescan: () -> Unit,
    onContinueGuided: () -> Unit,
    onOpenCard: (CleanupCard) -> Unit,
    onOpenMonth: (String) -> Unit,
    onSetMonthSort: (MediaSort) -> Unit,
    onToggleNewOnly: (Boolean) -> Unit,
    onRequestMediaPermissions: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onNavigate: (AppScreen) -> Unit
) {
    val navItems = remember(state.activeTrash.size) {
        listOf(
            NavTabItem("Clean", Icons.Outlined.CleaningServices),
            NavTabItem("Timeline", Icons.Outlined.CalendarMonth),
            NavTabItem("Trash", Icons.Outlined.DeleteOutline, badgeCount = state.activeTrash.size),
            NavTabItem("Settings", Icons.Outlined.Settings)
        )
    }

    val backdrop = rememberGlassBackdrop()
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .glassSource(backdrop)
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 18.dp, top = 14.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.homeTab == 0) "CleanSpace" else "Timeline",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (state.allItemsById.isNotEmpty()) {
                            "${Formatters.itemCount(state.allItemsById.size)} on this phone"
                        } else {
                            "Calm, offline phone storage cleanup"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RoundIconButton(
                        icon = Icons.Outlined.Refresh,
                        contentDescription = "Rescan storage",
                        onClick = onFullRescan,
                        enabled = !state.isScanning
                    )
                    RoundIconButton(
                        icon = Icons.Outlined.History,
                        contentDescription = "Cleanup history",
                        onClick = { onNavigate(AppScreen.History) }
                    )
                }
            }

            AnimatedContent(
                targetState = state.homeTab,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(200)) + slideInHorizontally(tween(200)) { dir * (it / 16) }) togetherWith
                        (fadeOut(tween(150)) + slideOutHorizontally(tween(180)) { -dir * (it / 16) })
                },
                label = "homeTabSwitch",
                modifier = Modifier.weight(1f)
            ) { tab ->
                if (tab == 0) {
                    ByTypeTab(
                        state = state,
                        onFullRescan = onFullRescan,
                        onContinueGuided = onContinueGuided,
                        onOpenCard = onOpenCard,
                        onToggleNewOnly = onToggleNewOnly,
                        onRequestMediaPermissions = onRequestMediaPermissions,
                        onRequestAllFilesAccess = onRequestAllFilesAccess,
                        onNavigate = onNavigate
                    )
                } else {
                    ByMonthTab(
                        state = state,
                        onOpenMonth = onOpenMonth,
                        onSetSort = onSetMonthSort,
                        onRequestMediaPermissions = onRequestMediaPermissions,
                        onFullRescan = onFullRescan
                    )
                }
            }
        }

        BottomTabs(
            items = navItems,
            selectedIndex = state.homeTab,
            onSelect = { idx ->
                when (idx) {
                    0 -> onSelectTab(0)
                    1 -> onSelectTab(1)
                    2 -> onNavigate(AppScreen.Trash)
                    3 -> onNavigate(AppScreen.Settings)
                }
            },
            aboveSystemBar = !hasSelectionBar,
            backdrop = backdrop,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun ByTypeTab(
    state: CleanSpaceUiState,
    onFullRescan: () -> Unit,
    onContinueGuided: () -> Unit,
    onOpenCard: (CleanupCard) -> Unit,
    onToggleNewOnly: (Boolean) -> Unit,
    onRequestMediaPermissions: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onNavigate: (AppScreen) -> Unit
) {
    val cards = state.snapshot?.cardSummaries.orEmpty()
    val skippedCount = state.snapshot?.skippedItemIds?.size ?: 0
    val ext = CleanSpaceTheme.extended
    var showAllCards by remember { mutableStateOf(false) }

    val orderedCards = remember(cards) {
        // "App files" is a place to browse, not a suggestion; it has its own tile above.
        cards.filter { !it.card.isReadOnly }.sortedWith(
            compareByDescending<CardSummary> { it.reclaimableBytes >= 1024L * 1024L }
                .thenByDescending { it.unreviewedItems > 0 }
                .thenByDescending { it.reclaimableBytes }
                .thenBy { it.card.orderIndex }
        )
    }
    val visibleCards = remember(orderedCards, showAllCards) {
        if (showAllCards || orderedCards.size <= 6) orderedCards else orderedCards.take(5)
    }
    val previewUrisByCard = remember(state.snapshot, state.allItemsById) {
        val snap = state.snapshot ?: return@remember emptyMap()
        mapOf(
            CleanupCard.EXACT_DUPLICATES to snap.exactDuplicateGroups
                .flatMap { g -> g.members.take(1).mapNotNull { state.allItemsById[it.itemId] } }
                .filter { it.type != MediaType.FILE }
                .take(4)
                .map { it.uri },
            CleanupCard.LARGE_VIDEOS to snap.largeVideos
                .take(4)
                .map { it.item.uri },
            CleanupCard.SIMILAR_SETS to snap.similarSetGroups
                .flatMap { g -> g.members.take(1).mapNotNull { state.allItemsById[it.itemId] } }
                .filter { it.type != MediaType.FILE }
                .take(4)
                .map { it.uri },
            CleanupCard.NOT_FROM_CAMERA to snap.notFromCameraItems
                .filter { it.item.type != MediaType.FILE }
                .take(4)
                .map { it.item.uri },
            CleanupCard.SCREENSHOTS to snap.screenshotItems
                .take(4)
                .map { it.item.uri },
            CleanupCard.PROBABLY_NOT_KEEPERS to snap.probablyNotKeeperItems
                .filter { it.item.type != MediaType.FILE }
                .take(4)
                .map { it.item.uri }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Missing permissions callout
        if (!state.hasAnyScanPermission) {
            item(key = "perm_missing") {
                CleanCard(
                    containerColor = ext.warningContainer.copy(alpha = 0.72f),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = ext.warning)
                            Text("Storage permission needed", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            "Allow CleanSpace to read your photos, videos, and files so it can find duplicates, large videos, screenshots, and clutter. Everything stays 100% offline.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        PrimaryActionButton(
                            text = "Allow Photos & Videos Access",
                            onClick = onRequestMediaPermissions,
                        )
                        if (BuildConfig.IS_FULL_FLAVOR) {
                            SoftButton(
                                onClick = onRequestAllFilesAccess,
                                shape = CircleShape,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Allow All Files Access (PDFs, WhatsApp, APKs)")
                            }
                        }
                    }
                }
            }
        } else if (state.hasPartialMediaOnly) {
            item(key = "perm_partial") {
                CleanCard(
                    containerColor = ext.warningContainer.copy(alpha = 0.65f),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Limited photo access", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Only selected photos can be scanned. Allow all photos for complete suggestions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onRequestMediaPermissions) { Text("Allow all") }
                    }
                }
            }
        }

        // 2. Scan error banner if any
        state.lastScanError?.let { err ->
            item(key = "scan_err") {
                CleanCard(
                    containerColor = ext.dangerContainer.copy(alpha = 0.78f),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Scan note: $err",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onFullRescan) { Text("Retry") }
                    }
                }
            }
        }

        // 2b. 1-tap crash report shortcut if an uncaught crash was captured previously
        if (state.lastCrashLog != null) {
            item(key = "crash_log_banner") {
                CleanCard(
                    containerColor = ext.warningContainer.copy(alpha = 0.78f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onNavigate(AppScreen.CrashLog) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = ext.warning,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Something went wrong earlier",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Tap to see and copy the details",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // 3. Luminous Hero Panel with StorageRing + glossy PrimaryActionButton
        item(key = "hero_dashboard") {
            StorageHeroPanel(
                state = state,
                onContinueGuided = onContinueGuided,
                onFullRescan = onFullRescan,
                onToggleNewOnly = onToggleNewOnly,
                onNavigate = onNavigate
            )
        }

        // 4. Live scanning / background deep analysis banner with real-time "Found so far" pills
        if (state.isScanning || state.isAnalyzing) {
            item(key = "live_analysis") {
                val livePills = remember(state.snapshot, ext) {
                    state.snapshot?.cardSummaries.orEmpty()
                        .filter { !it.card.isReadOnly && it.unreviewedItems > 0 }
                        .sortedByDescending { it.reclaimableBytes }
                        .take(5)
                        .map { s ->
                            val (accent, container) = when (s.card) {
                                CleanupCard.LARGE_VIDEOS -> ext.neutral to ext.neutralContainer
                                CleanupCard.EXACT_DUPLICATES -> ext.warning to ext.warningContainer
                                CleanupCard.SIMILAR_SETS -> ext.success to ext.successContainer
                                CleanupCard.PROBABLY_NOT_KEEPERS -> ext.danger to ext.dangerContainer
                                CleanupCard.SCREENSHOTS -> ext.neutral to ext.neutralContainer
                                CleanupCard.NOT_FROM_CAMERA -> ext.neutral to ext.neutralContainer
                                else -> ext.neutral to ext.neutralContainer
                            }
                            LiveDiscoveryPill(
                                label = "${s.unreviewedItems} ${s.card.title.lowercase()} · ${Formatters.formatBytes(s.reclaimableBytes)}",
                                accent = accent,
                                container = container
                            )
                        }
                }
                LiveAnalysisBanner(
                    isScanning = state.isScanning,
                    analyzedCount = state.analyzedMediaCount,
                    totalMediaCount = state.totalMediaCount,
                    foundTotalText = if (state.totalReclaimableBytes > 0L) Formatters.formatBytes(state.totalReclaimableBytes) else null,
                    discoveries = livePills
                )
            }
        }

        // 4a. Live video compression queue / history banner
        if (state.isCompressingOrQueued || state.compressionsToCheck > 0) {
            item(key = "live_compression_queue") {
                val activeJob = state.activeCompressionJob
                CompressionQueueBanner(
                    activeName = activeJob?.let { "${it.item.displayName} (${it.target.label})" },
                    activeProgress = activeJob?.progress ?: 0f,
                    queuedCount = state.queuedCompressionJobs.size,
                    toCheckCount = state.compressionsToCheck,
                    onOpenQueue = { onNavigate(AppScreen.Compressions) }
                )
            }
        }

        // 4b. Everything on the phone, one tap away
        if (state.allItemsById.isNotEmpty()) {
            item(key = "browse_tiles") { BrowseTiles(state, onNavigate) }
        }

        // 5. Section header
        item(key = "categories_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Cleanup suggestions",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // 6. All suggestions in one list
        item(key = "categories") {
            CleanCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    visibleCards.forEach { summary ->
                        SuggestionRow(
                            summary = summary,
                            isLibraryEmpty = state.allItemsById.isEmpty(),
                            isLibraryLoaded = state.isLibraryLoaded,
                            isDeepAnalyzing = state.isAnalyzing && cardDependsOnDeepAnalysis(summary.card),
                            previewUri = previewUrisByCard[summary.card]?.firstOrNull(),
                            onClick = { onOpenCard(summary.card) }
                        )
                    }
                    if (orderedCards.size > 6) {
                        TextButton(onClick = { showAllCards = !showAllCards }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (showAllCards) "Show fewer" else "Show ${orderedCards.size - 5} more")
                        }
                    }
                }
            }
        }

        if (state.allItemsById.isNotEmpty()) {
            item(key = "more_links") {
                CleanCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        if (state.compressedHistory.isNotEmpty()) {
                            HomeLinkRow(
                                Icons.Outlined.Movie,
                                "Compressed videos · ${Formatters.formatBytes(state.totalCompressionReductionBytes)} smaller"
                            ) { onNavigate(AppScreen.Compressions) }
                        }
                        if (skippedCount > 0) {
                            HomeLinkRow(Icons.Outlined.History, "Skipped earlier ($skippedCount)") {
                                onNavigate(AppScreen.CardList(CleanupCard.PROBABLY_NOT_KEEPERS, showSkippedOnly = true))
                            }
                        }
                        HomeLinkRow(Icons.Outlined.Shield, "Tips to prevent clutter") { onNavigate(AppScreen.PreventClutter) }
                    }
                }
            }
        }

        // 7. Full-flavor All Files tip
        if (BuildConfig.IS_FULL_FLAVOR && state.hasAnyScanPermission && !state.hasAllFilesPermission) {
            item(key = "all_files_tip") {
                CleanCard(
                    containerColor = ext.panel,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(ext.neutralContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = ext.neutral)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Unlock PDFs, Downloads & WhatsApp", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Allow All Files Access to scan documents, APKs, and hidden messenger folders.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onRequestAllFilesAccess) { Text("Enable") }
                    }
                }
            }
        }
    }
}

private class BrowseStats(
    val videos: Pair<Int, Long>,
    val photos: Pair<Int, Long>,
    val files: Pair<Int, Long>,
    val appBytes: Long
)

@Composable
private fun BrowseTiles(state: CleanSpaceUiState, onNavigate: (AppScreen) -> Unit) {
    val stats by rememberInBackground(state.allItemsById) {
        val visible = state.allItemsById.values.filter { !it.isTrashed }
        fun of(type: MediaType) = visible.filter { it.type == type }.let { list -> list.size to list.sumOf { it.sizeBytes } }
        val sourceOf = MediaSources.lookup()
        BrowseStats(
            of(MediaType.VIDEO), of(MediaType.PHOTO), of(MediaType.FILE),
            visible.sumOf { if (MediaSources.isApp(sourceOf(it))) it.sizeBytes else 0L }
        )
    }
    fun size(pair: Pair<Int, Long>?) = pair?.let { Formatters.formatBytes(it.second) } ?: "…"

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("On this phone", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        val tiles = buildList<@Composable (Modifier) -> Unit> {
            add { m ->
                QuickBrowseCard(Icons.Outlined.Movie, "Videos", size(stats?.videos), m) {
                    onNavigate(AppScreen.BrowseMedia(MediaType.VIDEO))
                }
            }
            add { m ->
                QuickBrowseCard(Icons.Outlined.PhotoLibrary, "Photos", size(stats?.photos), m) {
                    onNavigate(AppScreen.BrowseMedia(MediaType.PHOTO))
                }
            }
            add { m ->
                QuickBrowseCard(Icons.Outlined.InsertDriveFile, "Files", size(stats?.files), m) {
                    onNavigate(AppScreen.BrowseMedia(MediaType.FILE))
                }
            }
            add { m ->
                QuickBrowseCard(Icons.Outlined.FolderOpen, "Folders", "By place", m) {
                    onNavigate(AppScreen.Folders())
                }
            }
            if (BuildConfig.IS_FULL_FLAVOR) add { m ->
                QuickBrowseCard(
                    Icons.Outlined.Apps, "Apps",
                    stats?.let { Formatters.formatBytes(it.appBytes) } ?: "…", m
                ) { onNavigate(AppScreen.BiggestApps) }
            }
            add { m ->
                QuickBrowseCard(Icons.Outlined.Storage, "All", "Biggest first", m) {
                    onNavigate(AppScreen.BrowseMedia())
                }
            }
        }
        tiles.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { tile -> tile(Modifier.weight(1f)) }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun QuickBrowseCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    CleanCard(modifier = modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StorageHeroPanel(
    state: CleanSpaceUiState,
    onContinueGuided: () -> Unit,
    onFullRescan: () -> Unit,
    onToggleNewOnly: (Boolean) -> Unit,
    onNavigate: (AppScreen) -> Unit
) {
    val usedBytes = (state.deviceTotalBytes - state.deviceFreeBytes).coerceAtLeast(0L)
    val usedFraction = if (state.deviceTotalBytes > 0L) {
        (usedBytes.toFloat() / state.deviceTotalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val reclaimableFraction = if (state.deviceTotalBytes > 0L) {
        (state.totalReclaimableBytes.toFloat() / state.deviceTotalBytes.toFloat()).coerceIn(0f, usedFraction)
    } else 0f

    Column(modifier = Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column {
            Text(
                text = when {
                    !state.isLibraryLoaded -> "Loading your library"
                    state.allItemsById.isEmpty() -> "Ready to scan"
                    else -> "You can free up"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = if (!state.isLibraryLoaded) "…" else Formatters.formatBytes(state.totalReclaimableBytes),
                style = MaterialTheme.typography.displaySmall
            )
            val status = when {
                !state.hasAnyScanPermission -> "Allow access to your files to begin"
                !state.isLibraryLoaded -> null
                // Results already found stay the headline; a quick re-scan only adds a note.
                state.totalSuggestedCount > 0 && state.isScanning -> "Checking for new files…"
                state.isScanning -> "Scanning your phone…"
                state.allItemsById.isEmpty() -> "Tap below to scan your phone"
                state.totalSuggestedCount > 0 -> null
                state.isAnalyzing -> "Checking for duplicates and blurry photos…"
                else -> "Nothing left to clean up"
            }
            if (status != null) Text(status, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (state.deviceTotalBytes > 0L) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StorageBar(usedFraction, reclaimableFraction)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    val style = MaterialTheme.typography.bodySmall
                    val color = MaterialTheme.colorScheme.onSurfaceVariant
                    Text("${(usedFraction * 100f).roundToInt()}% full", style = style, color = color)
                    Text("${Formatters.formatBytes(state.deviceFreeBytes)} free", style = style, color = color)
                }
            }
        }

        when {
            !state.hasAnyScanPermission || !state.isLibraryLoaded -> Unit
            state.allItemsById.isEmpty() && !state.isScanning && state.totalMediaCount == 0 -> {
                PrimaryActionButton(
                    text = "Scan phone storage now",
                    leadingIcon = Icons.Outlined.Refresh,
                    onClick = onFullRescan
                )
            }
            state.allStepsDone && !state.newSinceLastCleanupOnly -> {
                PrimaryActionButton(
                    text = "Review new items",
                    onClick = { onToggleNewOnly(true) }
                )
            }
            state.totalSuggestedCount > 0 -> {
                val nextWin = state.nextGuidedSummary
                val ctaLabel = if (nextWin != null && nextWin.reclaimableBytes > 0L) {
                    "Review ${nextWin.card.title.replaceFirstChar { it.lowercase() }}"
                } else {
                    "Start guided cleanup"
                }
                PrimaryActionButton(
                    text = ctaLabel,
                    onClick = onContinueGuided
                )
            }
        }

        if (state.inTrashBytes > 0L) {
            // Files in the trash still take up space, which is easy to miss.
            HomeLinkRow(
                icon = Icons.Outlined.DeleteOutline,
                text = "${Formatters.formatBytes(state.inTrashBytes)} still in the trash",
                onClick = { onNavigate(AppScreen.Trash) }
            )
        }
    }
}

@Composable
private fun HomeLinkRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SuggestionRow(
    summary: CardSummary,
    isLibraryEmpty: Boolean,
    isLibraryLoaded: Boolean,
    isDeepAnalyzing: Boolean,
    previewUri: String?,
    onClick: () -> Unit
) {
    val isDone = isLibraryLoaded && !isLibraryEmpty && !isDeepAnalyzing && summary.isDone
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(scheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(categoryIconFor(summary.card), contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
            if (previewUri != null) {
                AsyncImage(
                    model = Uri.parse(previewUri),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(summary.card.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = when {
                    !isLibraryLoaded -> "Loading library…"
                    isLibraryEmpty -> "Waiting for scan"
                    isDeepAnalyzing && summary.totalItems == 0 -> "Analyzing photos…"
                    summary.totalItems == 0 -> "Nothing found"
                    summary.preSelectedCount > 0 ->
                        "${Formatters.itemCount(summary.unreviewedItems)} · ${summary.preSelectedCount} suggested"
                    else -> Formatters.itemCount(summary.unreviewedItems)
                },
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
        }
        if (isDone) {
            Icon(Icons.Default.CheckCircle, contentDescription = "Clean", tint = scheme.primary, modifier = Modifier.size(20.dp))
        } else if (summary.reclaimableBytes > 0L) {
            Text(Formatters.formatBytes(summary.reclaimableBytes), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun ByMonthTab(
    state: CleanSpaceUiState,
    onOpenMonth: (String) -> Unit,
    onSetSort: (MediaSort) -> Unit,
    onRequestMediaPermissions: () -> Unit,
    onFullRescan: () -> Unit
) {
    val months = state.snapshot?.monthSummaries.orEmpty()
    val byDate = months.sortedWith(compareByDescending<MonthSummary> { it.year }.thenByDescending { it.monthStart })
    val sortedMonths = when (state.monthSort) {
        MediaSort.NEWEST -> byDate
        MediaSort.OLDEST -> byDate.reversed()
        MediaSort.LARGEST -> months.sortedByDescending { it.unreviewedBytes }
    }
    val byYear = months.groupBy { it.year }.toSortedMap(compareByDescending { it })
    val ext = CleanSpaceTheme.extended

    if (months.isEmpty()) {
        if (!state.isLibraryLoaded || (state.isScanning && state.hasAnyScanPermission)) {
            Box(modifier = Modifier.fillMaxSize().padding(bottom = 96.dp), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text(
                        if (!state.isLibraryLoaded) "Loading your timeline…" else "Scanning your gallery…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return
        }
        Box(modifier = Modifier.fillMaxSize().padding(bottom = 96.dp), contentAlignment = Alignment.Center) {
            EmptyStateView(
                icon = Icons.Outlined.PhotoLibrary,
                title = if (!state.hasAnyScanPermission) "No gallery access yet" else "No photos or videos scanned",
                subtitle = if (!state.hasAnyScanPermission) {
                    "Allow photo & video access so CleanSpace can organize your gallery by month."
                } else {
                    "Tap Rescan to index your library and browse by month."
                },
                action = {
                    Button(
                        onClick = if (!state.hasAnyScanPermission) onRequestMediaPermissions else onFullRescan,
                        shape = CircleShape
                    ) {
                        Text(if (!state.hasAnyScanPermission) "Allow Photos & Videos" else "Rescan now")
                    }
                }
            )
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "coverage_map") {
            CleanCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Jump to a month", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Green means reviewed",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        SortChip(state.monthSort, onSetSort)
                    }

                    byYear.forEach { (year, yearSummaries) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                year.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(36.dp)
                            )
                            for (m in 1..12) {
                                val matching = yearSummaries.firstOrNull { m in it.monthStart..it.monthEnd }
                                val bg = when {
                                    matching == null -> Color(0xFF25272B).copy(alpha = 0.55f)
                                    matching.isDone -> ext.success
                                    else -> MaterialTheme.colorScheme.outline
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(18.dp)
                                        .clip(RoundedCornerShape(5.dp))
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

        items(sortedMonths, key = { it.key }) { month ->
            val previewUris = remember(month.key, state.allItemsById) {
                month.moments
                    .flatMap { it.itemIds }
                    .mapNotNull { state.allItemsById[it] }
                    .filter { it.type != MediaType.FILE }
                    .take(4)
                    .map { it.uri }
            }

            CleanCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onOpenMonth(month.key) }
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(month.label, style = MaterialTheme.typography.titleMedium)
                                if (month.isDone) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = "Done",
                                        tint = ext.success,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                if (month.unreviewedItems == month.totalItems) Formatters.itemCount(month.totalItems)
                                else "${month.unreviewedItems} of ${Formatters.itemCount(month.totalItems)} left to review",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                Formatters.formatBytes(month.unreviewedBytes),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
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
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            previewUris.forEach { uri ->
                                AsyncImage(
                                    model = Uri.parse(uri),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(84.dp)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                )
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
}
