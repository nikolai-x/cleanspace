package com.cleanspace.app.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DeleteOutline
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
import com.cleanspace.app.ui.components.calmTopAppBarColors
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.AppUsageInfo

private enum class AppSortMode(val label: String) {
    TOTAL_SIZE("Largest"),
    BIGGEST_CACHE("Big cache"),
    BIGGEST_DATA("Big data"),
    LEAST_USED("Least used")
}

private enum class AppFilterMode(val label: String) {
    ALL("All"),
    BIG_CACHE("Cache > 100 MB"),
    UNUSED_90D("Unused 90d+"),
    LARGE_500MB("> 500 MB")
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
    onUninstallApp: (String) -> Unit
) {
    val allApps = state.snapshot?.appUsageItems.orEmpty()
    val ext = CleanSpaceTheme.extended

    var sortMode by remember { mutableStateOf(AppSortMode.TOTAL_SIZE) }
    var filterMode by remember { mutableStateOf(AppFilterMode.ALL) }
    var includeSystemApps by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    // Ensure apps are loaded when this screen opens
    LaunchedEffect(Unit) {
        if (allApps.isEmpty() && !state.isLoadingApps) {
            onRefresh()
        }
    }

    val nowMillis = remember(allApps.size) { System.currentTimeMillis() }
    val unusedCutoff = nowMillis - (90L * 86_400_000L)
    val mb = 1024L * 1024L

    val filteredApps = remember(allApps, sortMode, filterMode, includeSystemApps, searchQuery) {
        val q = searchQuery.trim().lowercase()
        val list = allApps.filter { app ->
            if (!includeSystemApps && app.isSystemApp) return@filter false
            if (q.isNotEmpty() &&
                !app.appName.lowercase().contains(q) &&
                !app.packageName.lowercase().contains(q)
            ) return@filter false

            val lastOpened = app.lastOpenedMillis
            when (filterMode) {
                AppFilterMode.ALL -> true
                AppFilterMode.BIG_CACHE -> app.cacheBytes >= 100L * mb
                AppFilterMode.UNUSED_90D -> lastOpened != null && lastOpened < unusedCutoff
                AppFilterMode.LARGE_500MB -> app.totalBytes >= 500L * mb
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
                        Text("Biggest apps", style = MaterialTheme.typography.titleLarge)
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
                    if (mode == AppFilterMode.ALL || hasExactStats || mode == AppFilterMode.LARGE_500MB) {
                        FilterChip(
                            selected = filterMode == mode,
                            onClick = { filterMode = if (filterMode == mode) AppFilterMode.ALL else mode },
                            label = { Text(mode.label) }
                        )
                    }
                }
                FilterChip(
                    selected = includeSystemApps,
                    onClick = { includeSystemApps = !includeSystemApps },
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
                            nowMillis = nowMillis,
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
    nowMillis: Long,
    onOpenStorage: () -> Unit,
    onOpenApp: () -> Unit,
    onUninstall: () -> Unit
) {
    val context = LocalContext.current
    val ext = CleanSpaceTheme.extended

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

            // Control actions: Storage/Cache, Open app, and Uninstall (for user apps)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOpenStorage,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Cache & storage", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                if (!app.isSystemApp) {
                    OutlinedButton(
                        onClick = onUninstall,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.danger),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Uninstall")
                    }
                }

                IconButton(onClick = onOpenApp) {
                    Icon(
                        Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = "Open ${app.appName}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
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
