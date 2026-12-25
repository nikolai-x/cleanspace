package com.cleanspace.app.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.cleanspace.app.ui.components.CategoryIconTile
import com.cleanspace.app.ui.components.CleanCard
import com.cleanspace.app.ui.components.CompactTag
import com.cleanspace.app.ui.components.CompressionQueueBanner
import com.cleanspace.app.ui.components.EmptyStateView
import com.cleanspace.app.ui.components.FloatingGlassNavBar
import com.cleanspace.app.ui.components.FrostedIconButton
import com.cleanspace.app.ui.components.GradientActionButton
import com.cleanspace.app.ui.components.LiveAnalysisBanner
import com.cleanspace.app.ui.components.LiveDiscoveryPill
import com.cleanspace.app.ui.components.LuminousPanel
import com.cleanspace.app.ui.components.NavTabItem
import com.cleanspace.app.ui.components.StorageRing
import com.cleanspace.app.ui.components.calmFilterChipBorder
import com.cleanspace.app.ui.components.calmFilterChipColors
import com.cleanspace.app.ui.components.cardDependsOnDeepAnalysis
import com.cleanspace.app.ui.components.categoryVisualFor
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
    onToggleMonthSort: () -> Unit,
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

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Spacious editorial header (inspired by language-app)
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
                            "${state.allItemsById.size} items indexed · 100% offline"
                        } else {
                            "Calm, offline phone storage cleanup"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FrostedIconButton(
                        icon = Icons.Outlined.Refresh,
                        contentDescription = "Rescan storage",
                        onClick = onFullRescan,
                        enabled = !state.isScanning
                    )
                    FrostedIconButton(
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
                        onToggleSort = onToggleMonthSort,
                        onRequestMediaPermissions = onRequestMediaPermissions,
                        onFullRescan = onFullRescan
                    )
                }
            }
        }

        // Floating frosted sea-glass pill navigation bar (inspired by language-app's TabGlass)
        FloatingGlassNavBar(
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
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .then(if (!hasSelectionBar) Modifier.navigationBarsPadding() else Modifier)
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
    var sortCardsByImpact by remember { mutableStateOf(true) }
    var showAllCards by remember { mutableStateOf(false) }

    val orderedCards = remember(cards, sortCardsByImpact) {
        if (!sortCardsByImpact) {
            cards
        } else {
            cards.sortedWith(
                compareByDescending<CardSummary> { !it.card.isReadOnly && it.reclaimableBytes >= 1024L * 1024L }
                    .thenByDescending { !it.card.isReadOnly && it.unreviewedItems > 0 }
                    .thenByDescending { if (it.card.isReadOnly) -1L else it.reclaimableBytes }
                    .thenBy { it.card.orderIndex }
            )
        }
    }
    val visibleCards = remember(orderedCards, showAllCards) {
        if (showAllCards || orderedCards.size <= 6) orderedCards else orderedCards.take(5)
    }
    val topWinCard = state.nextGuidedSummary?.takeIf { it.reclaimableBytes >= 1024L * 1024L }?.card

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
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Missing permissions callout
        if (!state.hasAnyScanPermission) {
            item(key = "perm_missing") {
                CleanCard(
                    containerColor = ext.warningContainer.copy(alpha = 0.72f),
                    borderColor = ext.warning.copy(alpha = 0.45f)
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
                        GradientActionButton(
                            text = "Allow Photos & Videos Access",
                            onClick = onRequestMediaPermissions,
                            showTrailingArrow = false
                        )
                        if (BuildConfig.IS_FULL_FLAVOR) {
                            OutlinedButton(
                                onClick = onRequestAllFilesAccess,
                                shape = RoundedCornerShape(14.dp),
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
                    borderColor = ext.warning.copy(alpha = 0.4f)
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
                    borderColor = ext.danger.copy(alpha = 0.45f)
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
                    borderColor = ext.warning.copy(alpha = 0.50f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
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
                                "Crash report captured",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Tap to view & copy the exact error details",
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

        // 3. Luminous Hero Panel with StorageRing + glossy GradientActionButton
        item(key = "hero_dashboard") {
            StorageHeroPanel(
                state = state,
                skippedCount = skippedCount,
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
                                CleanupCard.LARGE_VIDEOS -> ext.purple to ext.purpleContainer
                                CleanupCard.EXACT_DUPLICATES -> ext.warning to ext.warningContainer
                                CleanupCard.SIMILAR_SETS -> ext.success to ext.successContainer
                                CleanupCard.PROBABLY_NOT_KEEPERS -> ext.danger to ext.dangerContainer
                                CleanupCard.SCREENSHOTS -> ext.cyan to ext.cyanContainer
                                CleanupCard.NOT_FROM_CAMERA -> ext.teal to ext.tealContainer
                                else -> ext.slate to ext.slateContainer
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
        if (state.isCompressingOrQueued || state.compressedHistory.isNotEmpty()) {
            item(key = "live_compression_queue") {
                val activeJob = state.activeCompressionJob
                CompressionQueueBanner(
                    activeName = activeJob?.let { "${it.item.displayName} (${it.target.label})" },
                    activeProgress = activeJob?.progress ?: 0f,
                    queuedCount = state.queuedCompressionJobs.size,
                    completedCount = state.compressedHistory.size,
                    totalReductionText = Formatters.formatBytes(state.totalCompressionReductionBytes),
                    onOpenQueue = { onNavigate(AppScreen.Compressions) }
                )
            }
        }

        // 4b. Quick browse & filter tiles (All Videos, All Photos, All Files)
        if (state.allItemsById.isNotEmpty()) {
            item(key = "quick_browse_row") {
                val mediaStats = remember(state.allItemsById) {
                    var vidCount = 0; var vidBytes = 0L
                    var picCount = 0; var picBytes = 0L
                    var fileCount = 0; var fileBytes = 0L
                    state.allItemsById.values.forEach { item ->
                        if (item.isTrashed) return@forEach
                        when (item.type) {
                            MediaType.VIDEO -> { vidCount++; vidBytes += item.sizeBytes }
                            MediaType.PHOTO -> { picCount++; picBytes += item.sizeBytes }
                            MediaType.FILE -> { fileCount++; fileBytes += item.sizeBytes }
                        }
                    }
                    Triple(vidCount to vidBytes, picCount to picBytes, fileCount to fileBytes)
                }
                val (vids, pics, files) = mediaStats

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Browse & filter",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickBrowseCard(
                            icon = Icons.Outlined.Movie,
                            accent = ext.purple,
                            container = ext.purpleContainer,
                            title = "Videos",
                            subtitle = "${vids.first} · ${Formatters.formatBytes(vids.second)}",
                            onClick = { onNavigate(AppScreen.BrowseMedia(MediaType.VIDEO)) }
                        )
                        QuickBrowseCard(
                            icon = Icons.Default.Compress,
                            accent = ext.success,
                            container = ext.successContainer,
                            title = "Compressions",
                            subtitle = when {
                                state.isCompressingOrQueued -> "${(if (state.activeCompressionJob != null) 1 else 0) + state.queuedCompressionJobs.size} in queue"
                                state.compressedHistory.isNotEmpty() -> "${state.compressedHistory.size} · ${Formatters.formatBytes(state.totalCompressionReductionBytes)} smaller"
                                else -> "Queue & history"
                            },
                            onClick = { onNavigate(AppScreen.Compressions) }
                        )
                        QuickBrowseCard(
                            icon = Icons.Outlined.PhotoLibrary,
                            accent = ext.cyan,
                            container = ext.cyanContainer,
                            title = "Photos",
                            subtitle = "${pics.first} · ${Formatters.formatBytes(pics.second)}",
                            onClick = { onNavigate(AppScreen.BrowseMedia(MediaType.PHOTO)) }
                        )
                        if (files.first > 0) {
                            QuickBrowseCard(
                                icon = Icons.Outlined.InsertDriveFile,
                                accent = ext.slate,
                                container = ext.slateContainer,
                                title = "Files",
                                subtitle = "${files.first} · ${Formatters.formatBytes(files.second)}",
                                onClick = { onNavigate(AppScreen.BrowseMedia(MediaType.FILE)) }
                            )
                        }
                    }
                }
            }
        }

        // 4c. Visual breakdown card: inspect storage By Category or By Size
        if (state.allItemsById.isNotEmpty()) {
            item(key = "storage_breakdown_card") {
                StorageBreakdownCard(
                    state = state,
                    onOpenCard = onOpenCard,
                    onOpenSizeTier = { tier ->
                        onNavigate(AppScreen.BrowseMedia(initialType = null, initialSizeTier = tier))
                    }
                )
            }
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
                FilterChip(
                    selected = sortCardsByImpact,
                    onClick = { sortCardsByImpact = !sortCardsByImpact },
                    colors = calmFilterChipColors(),
                    border = calmFilterChipBorder(sortCardsByImpact),
                    label = { Text(if (sortCardsByImpact) "Biggest savings" else "Default order") }
                )
            }
        }

        // 6. Cleanup category cards (PracticeTile-inspired luminous frosted rows)
        items(visibleCards, key = { it.card.name }) { summary ->
            CleanupCategoryCard(
                summary = summary,
                isTopWin = summary.card == topWinCard,
                isLibraryEmpty = state.allItemsById.isEmpty(),
                isLibraryLoaded = state.isLibraryLoaded,
                isDeepAnalyzing = state.isAnalyzing && cardDependsOnDeepAnalysis(summary.card),
                previewUris = previewUrisByCard[summary.card].orEmpty(),
                onClick = { onOpenCard(summary.card) }
            )
        }

        if (orderedCards.size > 6) {
            item(key = "more_categories") {
                TextButton(onClick = { showAllCards = !showAllCards }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (showAllCards) "Show fewer" else "Show ${orderedCards.size - 5} more categories")
                }
            }
        }

        // 7. Full-flavor All Files tip
        if (BuildConfig.IS_FULL_FLAVOR && state.hasAnyScanPermission && !state.hasAllFilesPermission) {
            item(key = "all_files_tip") {
                CleanCard(
                    containerColor = ext.glassSurface,
                    borderColor = ext.glassBorder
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
                                .background(ext.slateContainer)
                                .border(1.dp, ext.slate.copy(alpha = 0.25f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = ext.slate)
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

private data class BreakdownSlice(
    val id: String,
    val label: String,
    val count: Int,
    val bytes: Long,
    val accent: Color,
    val card: CleanupCard? = null,
    val sizeTier: String? = null
)

@Composable
private fun StorageBreakdownCard(
    state: CleanSpaceUiState,
    onOpenCard: (CleanupCard) -> Unit,
    onOpenSizeTier: (String) -> Unit
) {
    val ext = CleanSpaceTheme.extended
    var mode by remember { mutableIntStateOf(0) } // 0 = By category, 1 = By size

    val categorySlices = remember(state.snapshot, ext) {
        state.snapshot?.cardSummaries.orEmpty()
            .filter { !it.card.isReadOnly && it.reclaimableBytes > 0L }
            .sortedByDescending { it.reclaimableBytes }
            .take(5)
            .map { s ->
                val accent = when (s.card) {
                    CleanupCard.LARGE_VIDEOS -> ext.purple
                    CleanupCard.EXACT_DUPLICATES -> ext.warning
                    CleanupCard.NOT_FROM_CAMERA -> ext.teal
                    CleanupCard.SCREENSHOTS -> ext.cyan
                    CleanupCard.PROBABLY_NOT_KEEPERS -> ext.danger
                    CleanupCard.SIMILAR_SETS -> ext.success
                    else -> ext.slate
                }
                BreakdownSlice(
                    id = s.card.name,
                    label = s.card.title,
                    count = s.unreviewedItems,
                    bytes = s.reclaimableBytes,
                    accent = accent,
                    card = s.card
                )
            }
    }

    val sizeSlices = remember(state.allItemsById, ext) {
        val mb = 1024L * 1024L
        var hugeCount = 0; var hugeBytes = 0L
        var largeCount = 0; var largeBytes = 0L
        var medCount = 0; var medBytes = 0L
        var smallCount = 0; var smallBytes = 0L
        state.allItemsById.values.forEach { item ->
            if (item.isTrashed) return@forEach
            val b = item.sizeBytes
            when {
                b >= 100L * mb -> { hugeCount++; hugeBytes += b }
                b >= 10L * mb -> { largeCount++; largeBytes += b }
                b >= mb -> { medCount++; medBytes += b }
                else -> { smallCount++; smallBytes += b }
            }
        }
        listOf(
            BreakdownSlice("HUGE", "Huge (> 100 MB)", hugeCount, hugeBytes, ext.danger, sizeTier = "HUGE"),
            BreakdownSlice("LARGE", "Large (10–100 MB)", largeCount, largeBytes, ext.warning, sizeTier = "LARGE"),
            BreakdownSlice("MEDIUM", "Medium (1–10 MB)", medCount, medBytes, ext.blue, sizeTier = "MEDIUM"),
            BreakdownSlice("SMALL", "Small (< 1 MB)", smallCount, smallBytes, ext.slate, sizeTier = "SMALL")
        ).filter { it.count > 0 }
    }

    val activeSlices = if (mode == 0 && categorySlices.isNotEmpty()) categorySlices else sizeSlices
    if (activeSlices.isEmpty()) return
    val totalBytes = activeSlices.sumOf { it.bytes }.coerceAtLeast(1L)

    CleanCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Storage breakdown",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (mode == 0 && categorySlices.isNotEmpty()) "Tap a category to review"
                        else "Tap a size tier to inspect files",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (categorySlices.isNotEmpty()) {
                        FilterChip(
                            selected = mode == 0,
                            onClick = { mode = 0 },
                            colors = calmFilterChipColors(),
                            border = calmFilterChipBorder(mode == 0),
                            label = { Text("Category", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                    FilterChip(
                        selected = mode == 1 || categorySlices.isEmpty(),
                        onClick = { mode = 1 },
                        colors = calmFilterChipColors(),
                        border = calmFilterChipBorder(mode == 1 || categorySlices.isEmpty()),
                        label = { Text("Size", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            // Stacked horizontal bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF0C181C)),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                activeSlices.forEach { slice ->
                    val frac = (slice.bytes.toFloat() / totalBytes.toFloat()).coerceAtLeast(0.03f)
                    Box(
                        modifier = Modifier
                            .weight(frac)
                            .fillMaxHeight()
                            .background(slice.accent)
                    )
                }
            }

            // Interactive rows
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                activeSlices.forEach { slice ->
                    val pct = ((slice.bytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                slice.card?.let(onOpenCard)
                                slice.sizeTier?.let(onOpenSizeTier)
                            }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(slice.accent)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                slice.label,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${slice.count} item${if (slice.count == 1) "" else "s"} · $pct%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            Formatters.formatBytes(slice.bytes),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickBrowseCard(
    icon: ImageVector,
    accent: Color,
    container: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    CleanCard(
        modifier = Modifier
            .width(156.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(container)
                    .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun StorageHeroPanel(
    state: CleanSpaceUiState,
    skippedCount: Int,
    onContinueGuided: () -> Unit,
    onFullRescan: () -> Unit,
    onToggleNewOnly: (Boolean) -> Unit,
    onNavigate: (AppScreen) -> Unit
) {
    val ext = CleanSpaceTheme.extended
    val usedBytes = (state.deviceTotalBytes - state.deviceFreeBytes).coerceAtLeast(0L)
    val usedFraction = if (state.deviceTotalBytes > 0L) {
        (usedBytes.toFloat() / state.deviceTotalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val reclaimableFraction = if (state.deviceTotalBytes > 0L) {
        (state.totalReclaimableBytes.toFloat() / state.deviceTotalBytes.toFloat()).coerceIn(0f, usedFraction)
    } else 0f

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LuminousPanel(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Top row: eyebrow + huge reclaimable number + StorageRing
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = ext.success,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = when {
                                    !state.isLibraryLoaded -> "LOADING LIBRARY"
                                    state.allItemsById.isEmpty() -> "READY TO SCAN"
                                    else -> "POTENTIAL SAVINGS"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.success,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = if (!state.isLibraryLoaded) "Loading…" else Formatters.formatBytes(state.totalReclaimableBytes),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when {
                                !state.hasAnyScanPermission -> "Grant storage permission to begin"
                                !state.isLibraryLoaded -> "Restoring your indexed library…"
                                // Results already found stay the headline; a quick re-scan only adds a note.
                                state.totalSuggestedCount > 0 && state.isScanning ->
                                    "${state.totalSuggestedCount} items ready to review · checking for new ones"
                                state.isScanning -> "Scanning your phone storage…"
                                state.allItemsById.isEmpty() -> "Tap below to scan your library"
                                state.totalSuggestedCount > 0 -> "${state.totalSuggestedCount} items ready to review"
                                state.isAnalyzing -> "Checking duplicates & blur…"
                                else -> "Your gallery looks calm & clean"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (state.deviceTotalBytes > 0L) {
                        Spacer(Modifier.width(12.dp))
                        StorageRing(
                            usedFraction = usedFraction,
                            reclaimableFraction = reclaimableFraction,
                            centerValue = "${(usedFraction * 100f).roundToInt()}%",
                            centerCaption = "used"
                        )
                    }
                }

                // Calm frosted storage telemetry pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.deviceTotalBytes > 0L) {
                        StatMiniPill(
                            label = "Free",
                            value = Formatters.formatBytes(state.deviceFreeBytes),
                            accent = ext.blue,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    StatMiniPill(
                        label = "In trash",
                        value = Formatters.formatBytes(state.inTrashBytes),
                        accent = ext.warning,
                        modifier = Modifier.weight(1f)
                    )
                    StatMiniPill(
                        label = "Freed",
                        value = Formatters.formatBytes(state.permanentlyFreedBytes),
                        accent = ext.success,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Quick secondary frosted links
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = { onNavigate(AppScreen.PreventClutter) },
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF0E1D22).copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, ext.glassBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Outlined.Shield, contentDescription = null, tint = ext.success, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Prevent clutter", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }

                    if (skippedCount > 0) {
                        Surface(
                            onClick = {
                                onNavigate(AppScreen.CardList(CleanupCard.PROBABLY_NOT_KEEPERS, showSkippedOnly = true))
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF0E1D22).copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, ext.glassBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text("Skipped ($skippedCount)", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                    } else {
                        Surface(
                            onClick = { onNavigate(AppScreen.Trash) },
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF0E1D22).copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, ext.glassBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Trash (${state.activeTrash.size})", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // Primary glossy gradient CTA right below hero panel (matches language-app's signature CTA placement!)
        when {
            !state.hasAnyScanPermission || !state.isLibraryLoaded -> Unit
            state.allItemsById.isEmpty() && !state.isScanning && state.totalMediaCount == 0 -> {
                GradientActionButton(
                    text = "Scan phone storage now",
                    leadingIcon = Icons.Outlined.Refresh,
                    onClick = onFullRescan
                )
            }
            state.allStepsDone && !state.newSinceLastCleanupOnly -> {
                GradientActionButton(
                    text = "Review new items",
                    onClick = { onToggleNewOnly(true) }
                )
            }
            state.totalSuggestedCount > 0 -> {
                val nextWin = state.nextGuidedSummary
                val ctaLabel = if (nextWin != null && nextWin.reclaimableBytes > 0L) {
                    "Start · ${nextWin.card.title} (${Formatters.formatBytes(nextWin.reclaimableBytes)})"
                } else {
                    "Start guided cleanup"
                }
                GradientActionButton(
                    text = ctaLabel,
                    leadingIcon = Icons.Default.PlayArrow,
                    onClick = onContinueGuided
                )
            }
        }
    }
}

@Composable
private fun StatMiniPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0D1B20).copy(alpha = 0.68f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.24f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CleanupCategoryCard(
    summary: CardSummary,
    isTopWin: Boolean,
    isLibraryEmpty: Boolean,
    isLibraryLoaded: Boolean,
    isDeepAnalyzing: Boolean,
    previewUris: List<String>,
    onClick: () -> Unit
) {
    val visual = categoryVisualFor(summary.card)
    val ext = CleanSpaceTheme.extended
    val isActuallyDone = isLibraryLoaded && !isLibraryEmpty && !isDeepAnalyzing && summary.isDone

    CleanCard(
        borderColor = if (isTopWin) ext.success.copy(alpha = 0.55f) else ext.cardBorder,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(13.dp)
            ) {
                CategoryIconTile(card = summary.card, sizeDp = 46)

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = summary.card.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isTopWin) {
                            CompactTag(
                                text = "Biggest win",
                                containerColor = ext.successContainer,
                                contentColor = ext.success
                            )
                        } else if (isActuallyDone && !summary.card.isReadOnly) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = "Clean",
                                tint = ext.success,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = summary.card.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val statusLine = when {
                        summary.card.isReadOnly -> if (summary.totalItems > 0) "${summary.totalItems} apps" else "Tap to inspect app sizes"
                        !isLibraryLoaded -> "Loading library…"
                        isLibraryEmpty -> "Waiting for scan"
                        isDeepAnalyzing && summary.totalItems == 0 -> "Analyzing photos…"
                        summary.totalItems == 0 -> "Nothing found"
                        summary.preSelectedCount > 0 ->
                            "${summary.unreviewedItems} items · ${summary.preSelectedCount} suggested to review"
                        else -> "${summary.unreviewedItems} items to review"
                    }
                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            isDeepAnalyzing && summary.totalItems == 0 -> ext.success
                            summary.totalItems > 0 -> visual.accent
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    if (summary.reclaimableBytes > 0L) {
                        Text(
                            text = Formatters.formatBytes(summary.reclaimableBytes),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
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

            if (previewUris.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    previewUris.forEach { uri ->
                        AsyncImage(
                            model = Uri.parse(uri),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .clip(RoundedCornerShape(12.dp))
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

@Composable
private fun ByMonthTab(
    state: CleanSpaceUiState,
    onOpenMonth: (String) -> Unit,
    onToggleSort: () -> Unit,
    onRequestMediaPermissions: () -> Unit,
    onFullRescan: () -> Unit
) {
    val months = state.snapshot?.monthSummaries.orEmpty()
    val sortedMonths = if (state.monthSortNewestFirst) {
        months.sortedWith(compareByDescending<MonthSummary> { it.year }.thenByDescending { it.monthStart })
    } else {
        months.sortedByDescending { it.unreviewedBytes }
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
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(if (!state.hasAnyScanPermission) "Allow Photos & Videos" else "Rescan now")
                    }
                }
            )
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "coverage_map") {
            LuminousPanel(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Gallery coverage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Tap any month tile to jump right in",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilterChip(
                            selected = state.monthSortNewestFirst,
                            onClick = onToggleSort,
                            colors = calmFilterChipColors(),
                            border = calmFilterChipBorder(state.monthSortNewestFirst),
                            label = { Text(if (state.monthSortNewestFirst) "Newest" else "Biggest") }
                        )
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
                                    matching == null -> Color(0xFF1D3138).copy(alpha = 0.55f)
                                    matching.isDone -> ext.success
                                    else -> ext.blue.copy(alpha = 0.42f)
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
                    .clip(RoundedCornerShape(22.dp))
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
                                "${month.unreviewedItems} of ${month.totalItems} items · ${month.moments.size} moments",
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
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            previewUris.forEach { uri ->
                                AsyncImage(
                                    model = Uri.parse(uri),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(54.dp)
                                        .clip(RoundedCornerShape(12.dp))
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
