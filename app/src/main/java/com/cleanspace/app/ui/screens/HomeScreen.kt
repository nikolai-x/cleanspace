package com.cleanspace.app.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.cleanspace.app.BuildConfig
import com.cleanspace.app.ui.AppScreen
import com.cleanspace.app.ui.CleanSpaceUiState
import com.cleanspace.app.ui.Formatters
import com.cleanspace.app.ui.components.CategoryIconTile
import com.cleanspace.app.ui.components.CleanCard
import com.cleanspace.app.ui.components.CompactTag
import com.cleanspace.app.ui.components.EmptyStateView
import com.cleanspace.app.ui.components.LiveAnalysisBanner
import com.cleanspace.app.ui.components.cardDependsOnDeepAnalysis
import com.cleanspace.app.ui.components.categoryVisualFor
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.CardSummary
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.model.MonthSummary

@OptIn(ExperimentalMaterial3Api::class)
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
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primary,
                                            CleanSpaceTheme.extended.teal
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                "CleanSpace",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            if (state.allItemsById.isNotEmpty()) {
                                Text(
                                    "${state.allItemsById.size} items indexed",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onFullRescan, enabled = !state.isScanning) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Rescan storage")
                    }
                    IconButton(onClick = { onNavigate(AppScreen.History) }) {
                        Icon(Icons.Outlined.History, contentDescription = "Cleanup history")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 0.dp,
                windowInsets = if (hasSelectionBar) WindowInsets(0, 0, 0, 0) else NavigationBarDefaults.windowInsets
            ) {
                NavigationBarItem(
                    selected = state.homeTab == 0,
                    onClick = { onSelectTab(0) },
                    icon = { Icon(Icons.Outlined.CleaningServices, contentDescription = null) },
                    label = { Text("Clean") }
                )
                NavigationBarItem(
                    selected = state.homeTab == 1,
                    onClick = { onSelectTab(1) },
                    icon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null) },
                    label = { Text("Timeline") }
                )
                NavigationBarItem(
                    selected = false,
                    onClick = { onNavigate(AppScreen.Trash) },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (state.activeTrash.isNotEmpty()) {
                                    Badge { Text("${state.activeTrash.size}") }
                                }
                            }
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                        }
                    },
                    label = { Text("Trash") }
                )
                NavigationBarItem(
                    selected = false,
                    onClick = { onNavigate(AppScreen.Settings) },
                    icon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                    label = { Text("Settings") }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (state.homeTab == 0) {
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
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Missing permissions callout
        if (!state.hasAnyScanPermission) {
            item(key = "perm_missing") {
                CleanCard(
                    containerColor = ext.warningContainer.copy(alpha = 0.55f),
                    borderColor = ext.warning.copy(alpha = 0.4f)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = ext.warning
                            )
                            Text(
                                "Storage permission needed",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            "CleanSpace needs access to your photos, videos, and files to find duplicates, large videos, screenshots, and clutter. Everything stays 100% offline on your phone.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onRequestMediaPermissions,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Allow Photos & Videos Access")
                        }
                        if (BuildConfig.IS_FULL_FLAVOR) {
                            OutlinedButton(
                                onClick = onRequestAllFilesAccess,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Allow All Files Access (WhatsApp, APKs, Files)")
                            }
                        }
                    }
                }
            }
        } else if (state.hasPartialMediaOnly) {
            item(key = "perm_partial") {
                CleanCard(
                    containerColor = ext.warningContainer.copy(alpha = 0.45f),
                    borderColor = ext.warning.copy(alpha = 0.35f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Limited photo access",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                "Only selected photos can be scanned. Allow all photos for complete suggestions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onRequestMediaPermissions) {
                            Text("Allow all")
                        }
                    }
                }
            }
        }

        // 2. Scan error banner if any
        state.lastScanError?.let { err ->
            item(key = "scan_err") {
                CleanCard(
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                    borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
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

        // 3. Storage & Reclaimable Hero Dashboard
        item(key = "hero_dashboard") {
            StorageHeroCard(
                state = state,
                skippedCount = skippedCount,
                onContinueGuided = onContinueGuided,
                onFullRescan = onFullRescan,
                onToggleNewOnly = onToggleNewOnly,
                onNavigate = onNavigate
            )
        }

        // 4. Live scanning / background deep analysis banner
        if (state.isScanning || state.isAnalyzing) {
            item(key = "live_analysis") {
                LiveAnalysisBanner(
                    isScanning = state.isScanning,
                    analyzedCount = state.analyzedMediaCount,
                    totalMediaCount = state.totalMediaCount
                )
            }
        }

        // 4b. Quick browse & filter shortcuts (All Videos, All Photos, All Files)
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

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

        // 5. Section header
        item(key = "categories_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 2.dp),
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
                    label = { Text(if (sortCardsByImpact) "Biggest savings" else "Default order") }
                )
            }
        }

        // 6. Cleanup category cards
        items(orderedCards, key = { it.card.name }) { summary ->
            CleanupCategoryCard(
                summary = summary,
                isTopWin = summary.card == topWinCard,
                isLibraryEmpty = state.allItemsById.isEmpty(),
                isDeepAnalyzing = state.isAnalyzing && cardDependsOnDeepAnalysis(summary.card),
                previewUris = previewUrisByCard[summary.card].orEmpty(),
                onClick = { onOpenCard(summary.card) }
            )
        }

        // 7. Full-flavor All Files prompt if user only granted MediaStore so far
        if (BuildConfig.IS_FULL_FLAVOR && state.hasAnyScanPermission && !state.hasAllFilesPermission) {
            item(key = "all_files_tip") {
                CleanCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    borderColor = CleanSpaceTheme.extended.cardBorder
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
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ext.slateContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = ext.slate)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Unlock Files & WhatsApp Sent", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Allow All Files Access to scan downloads, APKs, and hidden messenger folders.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onRequestAllFilesAccess) {
                            Text("Enable")
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(84.dp)) }
    }
}

@Composable
private fun QuickBrowseCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    container: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    CleanCard(
        modifier = Modifier
            .width(148.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(container),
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
private fun StorageHeroCard(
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

    CleanCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        borderColor = ext.cardBorder
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top metric row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (state.allItemsById.isEmpty()) "READY TO SCAN" else "READY TO REVIEW",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = Formatters.formatBytes(state.totalReclaimableBytes),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            !state.hasAnyScanPermission -> "Grant storage permission to begin"
                            state.isScanning -> "Scanning your phone storage…"
                            state.allItemsById.isEmpty() -> "Tap Rescan to index your library"
                            state.totalSuggestedCount > 0 -> "${state.totalSuggestedCount} items found across categories"
                            state.isAnalyzing -> "Analyzing photos for duplicates & blur…"
                            else -> "Your gallery looks clean!"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (state.permanentlyFreedBytes > 0L) {
                        CompactTag(
                            text = "Freed ${Formatters.formatBytes(state.permanentlyFreedBytes)}",
                            containerColor = ext.successContainer,
                            contentColor = ext.success
                        )
                    }
                    if (state.inTrashBytes > 0L) {
                        CompactTag(
                            text = "${Formatters.formatBytes(state.inTrashBytes)} in trash",
                            containerColor = ext.warningContainer,
                            contentColor = ext.warning
                        )
                    }
                }
            }

            // Device storage bar
            if (state.deviceTotalBytes > 0L) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    ) {
                        // Used storage
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(usedFraction)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (usedFraction > 0.88f) ext.danger else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                )
                        )
                        // Reclaimable portion highlighted in bright emerald
                        if (reclaimableFraction > 0.01f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(reclaimableFraction.coerceAtLeast(0.03f))
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Phone storage: ${Formatters.formatBytes(usedBytes)} / ${Formatters.formatBytes(state.deviceTotalBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "${Formatters.formatBytes(state.deviceFreeBytes)} free",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (usedFraction > 0.88f) ext.danger else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Primary action button
            when {
                !state.hasAnyScanPermission -> Unit
                state.allItemsById.isEmpty() && !state.isScanning -> {
                    Button(
                        onClick = onFullRescan,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Scan phone storage now")
                    }
                }
                state.allStepsDone && !state.newSinceLastCleanupOnly -> {
                    Button(
                        onClick = { onToggleNewOnly(true) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Review new items since last cleanup")
                    }
                }
                state.totalSuggestedCount > 0 -> {
                    val nextWin = state.nextGuidedSummary
                    val ctaLabel = if (nextWin != null && nextWin.reclaimableBytes > 0L) {
                        "Start biggest win · ${nextWin.card.title} (${Formatters.formatBytes(nextWin.reclaimableBytes)})"
                    } else {
                        "Start guided cleanup"
                    }
                    Button(
                        onClick = onContinueGuided,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(ctaLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            // Secondary quick pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = { onNavigate(AppScreen.PreventClutter) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Prevent clutter", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }

                if (skippedCount > 0) {
                    Surface(
                        onClick = {
                            onNavigate(AppScreen.CardList(CleanupCard.PROBABLY_NOT_KEEPERS, showSkippedOnly = true))
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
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
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Trash (${state.activeTrash.size})",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CleanupCategoryCard(
    summary: CardSummary,
    isTopWin: Boolean,
    isLibraryEmpty: Boolean,
    isDeepAnalyzing: Boolean,
    previewUris: List<String>,
    onClick: () -> Unit
) {
    val visual = categoryVisualFor(summary.card)
    val ext = CleanSpaceTheme.extended
    val isActuallyDone = !isLibraryEmpty && !isDeepAnalyzing && summary.isDone

    CleanCard(
        borderColor = if (isTopWin) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else ext.cardBorder,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CategoryIconTile(card = summary.card, sizeDp = 44)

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
                        isLibraryEmpty -> "Waiting for scan"
                        isDeepAnalyzing && summary.totalItems == 0 -> "Analyzing photos…"
                        summary.totalItems == 0 -> "Nothing found"
                        summary.preSelectedCount > 0 ->
                            "${summary.unreviewedItems} items · ${summary.preSelectedCount} ready (${Formatters.formatBytes(summary.preSelectedBytes)})"
                        else -> "${summary.unreviewedItems} items to review"
                    }
                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            isDeepAnalyzing && summary.totalItems == 0 -> MaterialTheme.colorScheme.primary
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

            // Visual thumbnail preview strip when photos are available
            if (previewUris.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    previewUris.forEach { uri ->
                        AsyncImage(
                            model = Uri.parse(uri),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .clip(RoundedCornerShape(10.dp))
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
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (!state.hasAnyScanPermission) "Allow Photos & Videos" else "Rescan now")
                    }
                }
            )
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Coverage map
        item(key = "coverage_map") {
            CleanCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Gallery timeline", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Tap any month square to jump straight in",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilterChip(
                            selected = state.monthSortNewestFirst,
                            onClick = onToggleSort,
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
                                    matching == null -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
                                    matching.isDone -> ext.success
                                    else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)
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
                    .filter { it.type == MediaType.PHOTO }
                    .take(4)
                    .map { it.uri }
            }

            CleanCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onOpenMonth(month.key) }
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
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
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            previewUris.forEach { uri ->
                                AsyncImage(
                                    model = Uri.parse(uri),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .clip(RoundedCornerShape(10.dp))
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

        item { Spacer(Modifier.height(84.dp)) }
    }
}
