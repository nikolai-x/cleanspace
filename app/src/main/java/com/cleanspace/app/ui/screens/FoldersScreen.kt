package com.cleanspace.app.ui.screens

import com.cleanspace.app.ui.components.AccentIconTile
import com.cleanspace.app.ui.components.Accents
import android.net.Uri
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.cleanspace.app.ui.CleanSpaceUiState
import com.cleanspace.app.ui.Formatters
import com.cleanspace.app.ui.components.CleanCard
import com.cleanspace.app.ui.components.EmptyStateView
import com.cleanspace.app.ui.components.calmTopAppBarColors
import com.cleanspace.app.ui.components.rememberInBackground
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.rules.FolderBrowser
import com.cleanspace.core.rules.MediaSources

/** Everything one app or place has saved on the phone. */
internal class SourceSummary(val name: String, val count: Int, val bytes: Long, val biggest: List<MediaItem>)

internal fun summarizeSources(items: Collection<MediaItem>): List<SourceSummary> =
    items.filter { !it.isTrashed }.groupBy(MediaSources.lookup()).map { (name, list) ->
        SourceSummary(
            name = name,
            count = list.size,
            bytes = list.sumOf { it.sizeBytes },
            biggest = list.sortedByDescending { it.sizeBytes }.filter { it.type != MediaType.FILE }.take(4)
        )
    }.sortedByDescending { it.bytes }

private fun sourceIcon(name: String): ImageVector = when {
    name == MediaSources.CAMERA -> Icons.Outlined.CameraAlt
    name == MediaSources.SCREENSHOTS -> Icons.Outlined.Screenshot
    name == MediaSources.DOWNLOADS -> Icons.Outlined.Download
    name.startsWith(MediaSources.APP_PREFIX) -> Icons.Outlined.Apps
    MediaSources.isApp(name) -> Icons.Outlined.Forum
    else -> Icons.Outlined.Folder
}

/** Walk through the phone's folders, biggest first. [path] is null at the start. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoldersScreen(
    path: String?,
    state: CleanSpaceUiState,
    onBack: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onShowFiles: (String) -> Unit,
    onShowSource: (String) -> Unit
) {
    val folder = path ?: FolderBrowser.ROOT
    val appNames = remember(state.snapshot) { state.snapshot?.appUsageItems.orEmpty().associate { it.packageName to it.appName } }
    fun friendly(name: String) = name.split(" › ").joinToString(" › ") { appNames[it] ?: it }

    val listing by rememberInBackground(state.allItemsById, folder) {
        FolderBrowser.list(state.allItemsById.values.filter { !it.isTrashed }, folder)
    }
    val sources by rememberInBackground(state.allItemsById, path) {
        if (path == null) summarizeSources(state.allItemsById.values) else emptyList()
    }
    val folders = listing?.folders.orEmpty()
    val here = listing?.filesHere.orEmpty()
    val totalBytes = folders.sumOf { it.totalBytes } + here.sumOf { it.sizeBytes }
    val totalCount = folders.sumOf { it.itemCount } + here.size

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = calmTopAppBarColors(),
                title = {
                    Column {
                        Text(
                            if (path == null) "Folders" else friendly(path.substringAfterLast('/')),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "$totalCount files · ${Formatters.formatBytes(totalBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                }
            )
        }
    ) { padding ->
        if (listing == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        if (totalCount == 0) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyStateView(icon = Icons.Outlined.FolderOpen, title = "Nothing here", subtitle = "No scanned files in this folder.")
            }
            return@Scaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            if (path == null) {
                val shown = sources.orEmpty().filter { it.name != MediaSources.OTHER }.take(6)
                if (shown.isNotEmpty()) item(key = "sources_header") { MonthHeader("Where files came from") }
                items(shown, key = { "source_${it.name}" }) { source ->
                    StorageRow(
                        icon = sourceIcon(source.name),
                        title = sourceLabel(source.name, appNames),
                        count = source.count,
                        bytes = source.bytes,
                        totalBytes = totalBytes,
                        onClick = { onShowSource(source.name) }
                    )
                }
                item(key = "folders_header") { MonthHeader("All folders") }
            } else {
                item(key = "all_files") {
                    StorageRow(
                        icon = Icons.Outlined.FolderOpen,
                        title = "Show all files in here",
                        count = totalCount,
                        bytes = totalBytes,
                        totalBytes = totalBytes,
                        onClick = { onShowFiles(folder) }
                    )
                }
            }
            items(folders, key = { "folder_${it.path}" }) { entry ->
                StorageRow(
                    icon = Icons.Outlined.Folder,
                    title = friendly(entry.name),
                    count = entry.itemCount,
                    bytes = entry.totalBytes,
                    totalBytes = totalBytes,
                    onClick = { if (entry.hasSubfolders) onOpenFolder(entry.path) else onShowFiles(entry.path) }
                )
            }
            item(key = "end_space") { Spacer(Modifier.height(92.dp)) }
        }
    }
}

/** "App files": what each app has saved, biggest first. */
@Composable
internal fun SavedByAppsList(state: CleanSpaceUiState, onShowSource: (String) -> Unit, onOpenFolders: () -> Unit) {
    val appNames = remember(state.snapshot) { state.snapshot?.appUsageItems.orEmpty().associate { it.packageName to it.appName } }
    val summaries by rememberInBackground(state.allItemsById) {
        summarizeSources(state.allItemsById.values).filter { MediaSources.isApp(it.name) || it.name == MediaSources.DOWNLOADS }
    }
    val apps = summaries
    if (apps == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val total = apps.sumOf { it.bytes }
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (apps.isEmpty()) {
            item(key = "none") {
                EmptyStateView(icon = Icons.Outlined.Apps, title = "No app files found", subtitle = "Files saved by WhatsApp, Telegram and other apps appear here.")
            }
        }
        items(apps, key = { it.name }) { app ->
            StorageRow(
                icon = sourceIcon(app.name),
                title = sourceLabel(app.name, appNames),
                count = app.count,
                bytes = app.bytes,
                totalBytes = total,
                previews = app.biggest,
                onClick = { onShowSource(app.name) }
            )
        }
        item(key = "folders_link") {
            Text(
                "Browse by folder instead",
                style = MaterialTheme.typography.labelLarge,
                color = CleanSpaceTheme.extended.success,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onOpenFolders).padding(12.dp)
            )
        }
        item(key = "end_space") { Spacer(Modifier.height(92.dp)) }
    }
}

@Composable
private fun StorageRow(
    icon: ImageVector,
    title: String,
    count: Int,
    bytes: Long,
    totalBytes: Long,
    previews: List<MediaItem> = emptyList(),
    onClick: () -> Unit
) {
    // The same colours as on the home page.
    val accent = when (icon.name.substringAfterLast('.')) {
        "Forum" -> Accents.mint
        "PhotoCamera", "CameraAlt" -> Accents.aqua
        "Screenshot" -> Accents.pink
        "Download", "FileDownload" -> Accents.amber
        else -> Accents.blue
    }
    CleanCard(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AccentIconTile(icon, accent, size = 42.dp)
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        "$count file${if (count == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(Formatters.formatBytes(bytes), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (totalBytes > 0L && bytes < totalBytes) {
                LinearProgressIndicator(
                    progress = { bytes.toFloat() / totalBytes },
                    color = accent,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )
            }
            if (previews.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    previews.forEach { item ->
                        AsyncImage(
                            model = Uri.parse(item.uri),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        )
                    }
                    repeat(4 - previews.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
