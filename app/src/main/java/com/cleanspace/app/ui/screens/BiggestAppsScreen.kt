package com.cleanspace.app.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cleanspace.app.ui.CleanSpaceUiState
import com.cleanspace.app.ui.Formatters
import com.cleanspace.app.ui.components.CleanCard
import com.cleanspace.app.ui.components.CompactTag
import com.cleanspace.app.ui.components.EmptyStateView
import com.cleanspace.app.ui.components.calmFilterChipBorder
import com.cleanspace.app.ui.components.calmFilterChipColors
import com.cleanspace.app.ui.components.calmTopAppBarColors
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.AppUsageInfo
import com.cleanspace.core.model.MediaItem

private data class AppFolderSlice(
    val folderPath: String,
    val title: String,
    val itemCount: Int,
    val totalBytes: Long
)

private fun appPathKeywords(packageName: String): List<String> = when {
    packageName == "com.whatsapp" || packageName == "com.whatsapp.w4b" -> listOf("/whatsapp/", "/android/media/$packageName/")
    packageName.startsWith("org.telegram") -> listOf("/telegram/", "/android/media/$packageName/")
    packageName == "com.instagram.android" -> listOf("/instagram/", "/android/media/$packageName/")
    packageName == "com.zhiliaoapp.musically" || packageName == "com.ss.android.ugc.trill" -> listOf("/tiktok/", "/android/media/$packageName/")
    packageName == "com.reddit.frontpage" -> listOf("/reddit/", "/android/media/$packageName/")
    packageName == "com.facebook.orca" -> listOf("/messenger/", "/android/media/$packageName/")
    packageName == "com.viber.voip" -> listOf("/viber/", "/android/media/$packageName/")
    packageName == "org.thoughtcrime.securesms" -> listOf("/signal/", "/android/media/$packageName/")
    packageName == "com.snapchat.android" -> listOf("/snapchat/", "/android/media/$packageName/")
    packageName == "com.android.chrome" || packageName == "org.mozilla.firefox" -> listOf("/download/", "/downloads/")
    else -> listOf("/android/media/${packageName.lowercase()}/", "/${packageName.lowercase()}/")
}

private enum class AppSortMode(val label: String) {
    TOTAL_SIZE("Largest"),
    BIGGEST_CACHE("Big cache"),
    BIGGEST_DATA("Big data"),
    LEAST_USED("Least used")
}

private enum class AppFilterMode(val label: String) {
    TO_REVIEW("To review"),
    ALL("All"),
    HAS_FILES("With files to pick"),
    BIG_CACHE("Cache > 100 MB"),
    UNUSED_90D("Unused 90d+"),
    LARGE_500MB("> 500 MB"),
    KEPT("Kept")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BiggestAppsScreen(
    state: CleanSpaceUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRequestUsageAccess: () -> Unit,
    onOpenOwnAppInfo: () -> Unit,
    onOpenAppStorage: (String) -> Unit,
    onOpenApp: (String) -> Unit,
    onUninstallApp: (String) -> Unit,
    onToggleKeepApp: (String, String) -> Unit,
    onBrowseAppFolder: (String) -> Unit
) {
    val allApps = state.snapshot?.appUsageItems.orEmpty()
    val keptSet = state.keptAppPackages
    val ext = CleanSpaceTheme.extended

    var sortMode by remember { mutableStateOf(AppSortMode.TOTAL_SIZE) }
    var filterMode by remember { mutableStateOf(AppFilterMode.HAS_FILES) }
    var includeSystemApps by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    // Match scanned phone files to each app's shared folders so users can pick individual files to delete/keep
    val appFoldersByPkg: Map<String, List<AppFolderSlice>> = remember(allApps, state.allItemsById) {
        val visibleItems = state.allItemsById.values.filter { !it.isTrashed && it.folderPath.isNotBlank() }
        if (visibleItems.isEmpty()) return@remember emptyMap()
        val byFolder = visibleItems.groupBy { it.folderPath }
        val folderNormEntries = byFolder.entries.map { (folder, items) ->
            Triple("/${folder.replace('\\', '/').trim('/').lowercase()}/", folder, items)
        }
        val out = HashMap<String, List<AppFolderSlice>>()
        for (app in allApps) {
            val keys = appPathKeywords(app.packageName)
            val matched = folderNormEntries
                .filter { (norm, _, _) -> keys.any { k -> norm.contains(k) } }
                .map { (_, rawFolder, items) ->
                    val loc = Formatters.friendlyLocation(rawFolder)
                    AppFolderSlice(
                        folderPath = rawFolder,
                        title = loc.title,
                        itemCount = items.size,
                        totalBytes = items.sumOf { it.sizeBytes }
                    )
                }
                .sortedByDescending { it.totalBytes }
            if (matched.isNotEmpty()) {
                out[app.packageName] = matched
            }
        }
        out
    }

    // Ensure apps are loaded when this screen opens
    LaunchedEffect(Unit) {
        if (allApps.isEmpty() && !state.isLoadingApps) {
            onRefresh()
        }
    }

    val nowMillis = remember(allApps.size) { System.currentTimeMillis() }
    val unusedCutoff = nowMillis - (90L * 86_400_000L)
    val mb = 1024L * 1024L

    val filteredApps = remember(allApps, sortMode, filterMode, includeSystemApps, searchQuery, keptSet, appFoldersByPkg) {
        val q = searchQuery.trim().lowercase()
        val list = allApps.filter { app ->
            if (!includeSystemApps && app.isSystemApp) return@filter false
            if (q.isNotEmpty() &&
                !app.appName.lowercase().contains(q) &&
                !app.packageName.lowercase().contains(q)
            ) return@filter false

            val lastOpened = app.lastOpenedMillis
            val isKept = app.packageName in keptSet
            when (filterMode) {
                AppFilterMode.TO_REVIEW -> !isKept
                AppFilterMode.ALL -> true
                AppFilterMode.HAS_FILES -> !appFoldersByPkg[app.packageName].isNullOrEmpty()
                AppFilterMode.BIG_CACHE -> app.cacheBytes >= 100L * mb
                AppFilterMode.UNUSED_90D -> lastOpened != null && lastOpened < unusedCutoff
                AppFilterMode.LARGE_500MB -> app.totalBytes >= 500L * mb
                AppFilterMode.KEPT -> isKept
            }
        }
        when (sortMode) {
            AppSortMode.TOTAL_SIZE -> list.sortedByDescending { it.totalBytes }
            AppSortMode.BIGGEST_CACHE -> list.sortedByDescending { it.cacheBytes }
            AppSortMode.BIGGEST_DATA -> list.sortedByDescending { it.dataBytes }
            AppSortMode.LEAST_USED -> list.sortedWith(
                compareBy<AppUsageInfo> { it.lastOpenedMillis ?: Long.MAX_VALUE }
                    .thenByDescending { it.totalBytes }
            )
        }
    }

    val totalFilteredBytes = remember(filteredApps) { filteredApps.sumOf { it.totalBytes } }
    val totalCacheBytes = remember(filteredApps) { filteredApps.sumOf { it.cacheBytes } }
    val unusedCount = remember(filteredApps) {
        filteredApps.count { it.lastOpenedMillis?.let { ts -> ts < unusedCutoff } == true }
    }
    val hasExactStats = remember(allApps) { allApps.any { it.hasExactStorageStats } }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = calmTopAppBarColors(),
                title = {
                    Column {
                        Text("App files", style = MaterialTheme.typography.titleLarge)
                        if (filteredApps.isNotEmpty()) {
                            Text(
                                "${filteredApps.size} apps · ${Formatters.formatBytes(totalFilteredBytes)}",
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
                    FilterChip(
                        selected = sortMode != AppSortMode.TOTAL_SIZE,
                        onClick = {
                            val entries = AppSortMode.entries
                            sortMode = entries[(sortMode.ordinal + 1) % entries.size]
                        },
                        label = { Text(sortMode.label) }
                    )
                    IconButton(onClick = { showSearch = !showSearch; if (!showSearch) searchQuery = "" }) {
                        Icon(
                            if (showSearch) Icons.Default.Close else Icons.Outlined.Search,
                            contentDescription = "Search apps"
                        )
                    }
                    IconButton(onClick = onRefresh, enabled = !state.isLoadingApps) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh app stats")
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
                    placeholder = { Text("Search apps (e.g. WhatsApp, Instagram, Spotify)…") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            // Filter chip bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AppFilterMode.entries.forEach { mode ->
                    val show = when (mode) {
                        AppFilterMode.TO_REVIEW, AppFilterMode.ALL, AppFilterMode.HAS_FILES, AppFilterMode.LARGE_500MB -> true
                        AppFilterMode.KEPT -> keptSet.isNotEmpty()
                        AppFilterMode.BIG_CACHE, AppFilterMode.UNUSED_90D -> hasExactStats
                    }
                    if (show) {
                        val label = if (mode == AppFilterMode.KEPT) "Kept (${keptSet.size})" else mode.label
                        FilterChip(
                            selected = filterMode == mode,
                            onClick = { filterMode = if (filterMode == mode && mode != AppFilterMode.TO_REVIEW) AppFilterMode.TO_REVIEW else mode },
                            colors = calmFilterChipColors(),
                            border = calmFilterChipBorder(filterMode == mode),
                            label = { Text(label) }
                        )
                    }
                }
                FilterChip(
                    selected = includeSystemApps,
                    onClick = { includeSystemApps = !includeSystemApps },
                    colors = calmFilterChipColors(),
                    border = calmFilterChipBorder(includeSystemApps),
                    label = { Text("System apps") }
                )
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // Usage Access banner (with Android 13+ sideload restricted settings helper!)
                if (!state.hasUsagePermission) {
                    item(key = "usage_access_banner") {
                        CleanCard(
                            containerColor = ext.warningContainer.copy(alpha = 0.55f),
                            borderColor = ext.warning.copy(alpha = 0.4f)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = ext.warning)
                                    Text(
                                        "Enable Usage Access for exact Data & Cache sizes",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    "Right now you're seeing base APK sizes. Grant Usage Access to unlock real App Data, clearable Cache sizes, and Last Opened dates.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = onRequestUsageAccess,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Grant Usage Access")
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.Info,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                "Greyed out on Android 13–15?",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            "For sideloaded APKs, open CleanSpace's App Info, tap ⋮ (top-right) → \"Allow restricted settings\", then turn on Usage Access.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        OutlinedButton(
                                            onClick = onOpenOwnAppInfo,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Open CleanSpace App Info")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Summary stats card when exact stats are available
                if (hasExactStats && filteredApps.isNotEmpty()) {
                    item(key = "apps_summary") {
                        CleanCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text("Total shown", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(Formatters.formatBytes(totalFilteredBytes), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("Clearable cache", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            Formatters.formatBytes(totalCacheBytes),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = ext.warning
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CompactTag(
                                        text = "${filteredApps.size} apps",
                                        containerColor = ext.blueContainer,
                                        contentColor = ext.blue
                                    )
                                    if (unusedCount > 0) {
                                        CompactTag(
                                            text = "$unusedCount unused 90d+",
                                            containerColor = ext.dangerContainer,
                                            contentColor = ext.danger
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (state.isLoadingApps && filteredApps.isEmpty()) {
                    item(key = "loading_apps") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator()
                                Text("Reading installed apps & storage…", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                } else if (filteredApps.isEmpty()) {
                    item(key = "empty_apps") {
                        EmptyStateView(
                            icon = Icons.Outlined.Apps,
                            title = "No matching apps",
                            subtitle = if (filterMode != AppFilterMode.ALL || searchQuery.isNotBlank()) {
                                "Try clearing your filter or search."
                            } else {
                                "Tap Refresh to reload installed apps."
                            },
                            action = {
                                Button(onClick = {
                                    filterMode = AppFilterMode.ALL
                                    searchQuery = ""
                                    onRefresh()
                                }, shape = RoundedCornerShape(12.dp)) {
                                    Text("Reset & Refresh")
                                }
                            }
                        )
                    }
                } else {
                    items(filteredApps, key = { it.packageName }) { app ->
                        AppStorageCard(
                            app = app,
                            isKept = app.packageName in keptSet,
                            matchedFolders = appFoldersByPkg[app.packageName].orEmpty(),
                            nowMillis = nowMillis,
                            onToggleKeep = { onToggleKeepApp(app.packageName, app.appName) },
                            onBrowseFolder = onBrowseAppFolder,
                            onOpenStorage = { onOpenAppStorage(app.packageName) },
                            onOpenApp = { onOpenApp(app.packageName) },
                            onUninstall = { onUninstallApp(app.packageName) }
                        )
                    }
                }

                item { Spacer(Modifier.height(64.dp)) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppStorageCard(
    app: AppUsageInfo,
    isKept: Boolean,
    matchedFolders: List<AppFolderSlice>,
    nowMillis: Long,
    onToggleKeep: () -> Unit,
    onBrowseFolder: (String) -> Unit,
    onOpenStorage: () -> Unit,
    onOpenApp: () -> Unit,
    onUninstall: () -> Unit
) {
    var showStorageWarning by remember { mutableStateOf(false) }
    if (showStorageWarning) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showStorageWarning = false },
            title = { Text("Open ${app.appName} storage settings?") },
            text = { Text("Android's settings page can clear this app's cache or data. Clearing data signs you out and deletes local content. To remove specific files instead, use the folders listed on this card.") },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { showStorageWarning = false; onOpenStorage() }) { Text("Open settings") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { showStorageWarning = false }) { Text("Cancel") } }
        )
    }
    val context = LocalContext.current
    val ext = CleanSpaceTheme.extended
    var showFolders by remember(app.packageName) { mutableStateOf(false) }
    val matchedFileCount = remember(matchedFolders) { matchedFolders.sumOf { it.itemCount } }
    val matchedBytes = remember(matchedFolders) { matchedFolders.sumOf { it.totalBytes } }

    val iconBitmap = remember(app.packageName) {
        runCatching {
            val drawable = context.packageManager.getApplicationIcon(app.packageName)
            drawableToBitmap(drawable).asImageBitmap()
        }.getOrNull()
    }

    val lastOpenedText = remember(app.lastOpenedMillis, nowMillis, app.hasExactStorageStats) {
        val lastOpened = app.lastOpenedMillis
        when {
            !app.hasExactStorageStats -> "Base APK only · grant Usage Access for data & cache"
            lastOpened == null -> "Not opened recently"
            else -> {
                val days = ((nowMillis - lastOpened) / 86_400_000L).coerceAtLeast(0L)
                when {
                    days == 0L -> "Opened today"
                    days == 1L -> "Opened yesterday"
                    days < 30L -> "Opened $days days ago"
                    days < 365L -> "Opened ${days / 30} mo ago"
                    else -> "Opened over 1 yr ago"
                }
            }
        }
    }

    CleanCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap,
                        contentDescription = app.appName,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ext.blueContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Apps, contentDescription = null, tint = ext.blue)
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = lastOpenedText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (app.totalBytes > 0L) Formatters.formatBytes(app.totalBytes) else "—",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (!app.hasExactStorageStats) {
                        Text("APK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Visual App / Data / Cache breakdown bar when exact stats are available
            if (app.hasExactStorageStats && app.totalBytes > 0L) {
                val total = app.totalBytes.toFloat()
                val appFrac = (app.appBytes / total).coerceIn(0f, 1f)
                val dataFrac = (app.dataBytes / total).coerceIn(0f, 1f - appFrac)
                val cacheFrac = (app.cacheBytes / total).coerceIn(0f, 1f - appFrac - dataFrac)

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    ) {
                        if (appFrac > 0.01f) {
                            Box(Modifier.weight(appFrac).fillMaxHeight().background(ext.blue))
                        }
                        if (dataFrac > 0.01f) {
                            Box(Modifier.weight(dataFrac).fillMaxHeight().background(ext.purple))
                        }
                        if (cacheFrac > 0.01f) {
                            Box(Modifier.weight(cacheFrac).fillMaxHeight().background(ext.warning))
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        BreakdownDot("App ${Formatters.formatBytes(app.appBytes)}", ext.blue)
                        BreakdownDot("Data ${Formatters.formatBytes(app.dataBytes)}", ext.purple)
                        BreakdownDot("Cache ${Formatters.formatBytes(app.cacheBytes)}", ext.warning)
                    }
                }
            }

            if (app.chips.isNotEmpty() || app.isSystemApp) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    app.chips.forEach { chip ->
                        val isCache = chip.contains("cache", ignoreCase = true)
                        CompactTag(
                            text = chip,
                            containerColor = if (isCache) ext.warningContainer else ext.dangerContainer,
                            contentColor = if (isCache) ext.warning else ext.danger
                        )
                    }
                    if (app.isSystemApp) {
                        CompactTag(text = "System app")
                    }
                }
            }

            app.storageHint?.let { hint ->
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Granular per-app shared files & folders picker (when CleanSpace found files from this app)
            if (matchedFolders.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF0E1D23).copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, ext.success.copy(alpha = 0.30f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showFolders = !showFolders },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = ext.success, modifier = Modifier.size(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Pick files to delete or keep",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ext.success
                                )
                                Text(
                                    "$matchedFileCount files (${Formatters.formatBytes(matchedBytes)}) in ${matchedFolders.size} folder${if (matchedFolders.size == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = if (showFolders) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = "Show app folders",
                                tint = ext.success
                            )
                        }

                        if (showFolders) {
                            matchedFolders.forEach { folder ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ext.panelTop.copy(alpha = 0.6f))
                                        .clickable { onBrowseFolder(folder.folderPath) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            folder.title,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${folder.itemCount} files · ${Formatters.formatBytes(folder.totalBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        "Inspect",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.success,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = ext.success,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Granular control actions: Keep toggle, Cache/Storage (clear cache without uninstalling), Open, Uninstall
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onToggleKeep,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (isKept) ext.success else MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isKept) ext.success.copy(alpha = 0.6f) else ext.glassBorder
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = if (isKept) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (isKept) "Kept" else "Keep", maxLines = 1)
                }

                OutlinedButton(
                    onClick = { showStorageWarning = true },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Storage", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                if (!app.isSystemApp) {
                    OutlinedButton(
                        onClick = onUninstall,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.danger),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Uninstall", maxLines = 1)
                    }
                }

                IconButton(onClick = onOpenApp, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = "Open ${app.appName}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BreakdownDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun drawableToBitmap(drawable: Drawable): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        return drawable.bitmap
    }
    val size = 96
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    drawable.setBounds(0, 0, size, size)
    drawable.draw(canvas)
    return bmp
}
