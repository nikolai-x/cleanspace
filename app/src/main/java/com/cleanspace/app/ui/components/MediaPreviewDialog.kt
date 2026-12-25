package com.cleanspace.app.ui.components

import com.cleanspace.core.rules.FileKinds
import androidx.compose.runtime.produceState
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.cleanspace.app.ui.Formatters
import com.cleanspace.app.ui.MediaMetadataReader
import com.cleanspace.app.ui.ViewerMetadata
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.rules.DateAndSourceRules
import com.cleanspace.core.rules.VideoCompressionEstimator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/** The file's real type; reads the first bytes, because received files often have no or a wrong label. */
private fun openMimeType(context: Context, item: MediaItem): String? {
    val head = if (item.type != MediaType.FILE) null else runCatching {
        val file = File(item.path)
        val stream = if (item.path.isNotBlank() && file.canRead()) file.inputStream()
        else context.contentResolver.openInputStream(Uri.parse(item.uri))
        stream?.use { input ->
            val buffer = ByteArray(1024)
            val read = input.read(buffer)
            if (read > 0) buffer.copyOf(read) else null
        }
    }.getOrNull()
    return FileKinds.mimeType(item.displayName, item.mimeType, head)
        ?: android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(item.displayName.substringAfterLast('.', "").lowercase())
}

/** Opens the file in the app the person normally uses for this type. */
fun openItemExternally(context: Context, item: MediaItem) {
    val mimeType = openMimeType(context, item)
    val stored = runCatching { Uri.parse(item.uri) }.getOrNull()?.takeIf { it.scheme == "content" }
    val shared = runCatching {
        File(item.path).takeIf { item.path.isNotBlank() && it.exists() }
            ?.let { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) }
    }.getOrNull()
    // Android repeats its own label for its links. When that label is useless, viewers refuse the file.
    val uri = if (FileKinds.isGeneric(item.mimeType)) shared ?: stored else stored ?: shared
    if (uri == null) {
        android.widget.Toast.makeText(context, "This file can no longer be found", android.widget.Toast.LENGTH_LONG).show()
        return
    }
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, mimeType ?: "*/*")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        // A known type opens directly, so Android uses or remembers the default app.
        // Only for an unknown type is every app offered.
        context.startActivity(if (mimeType != null) intent else Intent.createChooser(intent, "Unknown file type, open with"))
    } catch (_: android.content.ActivityNotFoundException) {
        android.widget.Toast.makeText(context, "No installed app can open this type of file", android.widget.Toast.LENGTH_LONG).show()
    } catch (error: Exception) {
        com.cleanspace.platform.crash.CrashLogStore.recordProblem("Open file", error)
        android.widget.Toast.makeText(context, "This file could not be opened", android.widget.Toast.LENGTH_LONG).show()
    }
}

@Composable
fun MediaPreviewDialog(
    item: MediaItem,
    isSelected: Boolean,
    onDismiss: () -> Unit,
    onToggleSelect: (() -> Unit)? = null,
    /** Trashes the file at once and closes the preview; without it the button only selects. */
    onMoveToTrash: (() -> Unit)? = null,
    onProtect: (() -> Unit)? = null,
    onShrinkVideo: (() -> Unit)? = null,
    onTrimVideo: (() -> Unit)? = null,
    isSetReview: Boolean = false
) {
    val context = LocalContext.current
    val ext = CleanSpaceTheme.extended
    val fileType by produceState<String?>(item.mimeType, item.id) {
        if (item.type == MediaType.FILE) value = withContext(Dispatchers.IO) { openMimeType(context, item) }
    }
    val isPdf = item.type == MediaType.FILE && fileType == "application/pdf"
    // A video gets all the room there is: its date moves to the title and its buttons share one row.
    val isVideo = item.type == MediaType.VIDEO
    var metadata by remember(item.id) { mutableStateOf(MediaMetadataReader.initialFor(item)) }
    LaunchedEffect(item.id) {
        metadata = MediaMetadataReader.read(context, item)
    }

    var fullscreen by remember(item.id) { mutableStateOf(false) }
    MediaViewerDialog(fullscreen, { if (fullscreen) fullscreen = false else onDismiss() }) { safeInsets ->
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = if (fullscreen) Color.Black else Color(0xFF071014),
            contentColor = MaterialTheme.colorScheme.onBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(safeInsets)
            ) {
                // Sleek frosted top bar
                if (!fullscreen) Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FrostedIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = "Close",
                        onClick = onDismiss
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = item.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(Formatters.formatBytes(item.sizeBytes))
                                metadata.resolutionLabel?.let { append(" · $it") }
                                if (item.durationMillis > 0L) append(" · ${Formatters.formatDuration(item.durationMillis)}")
                                if (isVideo) append(" · ${Formatters.formatShortDate(DateAndSourceRules.effectiveDateMillis(item))}")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (onProtect != null) {
                        FrostedIconButton(
                            icon = Icons.Default.Lock,
                            contentDescription = "Protect forever",
                            onClick = {
                                onProtect()
                                onDismiss()
                            }
                        )
                    }
                    FrostedIconButton(
                        icon = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = "Open in external app",
                        onClick = { openItemExternally(context, item) }
                    )
                }

                // Always-visible Date, Folder Location & GPS metadata strip
                if (!fullscreen && !isVideo) {
                    AlwaysVisibleMetadataStrip(
                        metadata = metadata,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 2.dp)
                    )
                }

                // Main media stage (video includes its own clean custom controls above the bottom dock)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        item.type == MediaType.VIDEO -> {
                            InlineVideoPlayer(
                                uri = item.uri,
                                fallbackDurationMs = item.durationMillis,
                                fullscreen = fullscreen,
                                onToggleFullscreen = { fullscreen = !fullscreen },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        item.type == MediaType.PHOTO -> {
                            ZoomablePhotoStage(
                                uri = item.uri,
                                contentDescription = item.displayName,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        isPdf -> {
                            InlinePdfPreviewStage(
                                item = item,
                                onOpenExternally = { openItemExternally(context, item) },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        else -> {
                            FileInfoStage(
                                item = item,
                                onOpenExternally = { openItemExternally(context, item) }
                            )
                        }
                    }

                    // Keep Date & Location clearly visible even in fullscreen playback!
                    if (fullscreen) {
                        FullscreenMetadataOverlay(
                            metadata = metadata,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                // Clean frosted bottom dock (savings on its own row, then at most 2 buttons)
                if (!fullscreen) Surface(
                    color = ext.panelMid.copy(alpha = 0.96f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    border = BorderStroke(1.dp, ext.glassBorderBright),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = if (isVideo) 8.dp else 14.dp),
                        verticalArrangement = Arrangement.spacedBy(if (isVideo) 6.dp else 10.dp)
                    ) {
                        if (item.folderPath.isNotBlank()) {
                            val loc = remember(item.folderPath) { Formatters.friendlyLocation(item.folderPath) }
                            Text(
                                text = "${loc.title} · ${loc.breadcrumb}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (item.type == MediaType.VIDEO && onShrinkVideo != null) {
                                val quickEst = remember(item.id) {
                                    VideoCompressionEstimator.estimate(
                                        item,
                                        VideoCompressionEstimator.recommendedTarget(item)
                                    )
                                }
                                Button(
                                    onClick = {
                                        onDismiss()
                                        onShrinkVideo()
                                    },
                                    shape = RoundedCornerShape(15.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Default.Compress, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (isSetReview) {
                                            "Shrink"
                                        } else if (quickEst.likelyWorthwhile) {
                                            "Save ~${Formatters.formatBytes(quickEst.estimatedSavedBytes)}"
                                        } else {
                                            "Shrink"
                                        },
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (item.type == MediaType.FILE) {
                                OutlinedButton(
                                    onClick = { openItemExternally(context, item) },
                                    shape = RoundedCornerShape(15.dp),
                                    border = BorderStroke(1.dp, ext.glassBorderBright),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open", maxLines = 1, softWrap = false)
                                }
                            }

                            if (item.type == MediaType.VIDEO && onTrimVideo != null) {
                                OutlinedButton(
                                    onClick = {
                                        onDismiss()
                                        onTrimVideo()
                                    },
                                    shape = RoundedCornerShape(15.dp),
                                    border = BorderStroke(1.dp, ext.glassBorderBright),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Outlined.ContentCut, contentDescription = "Trim", modifier = Modifier.size(18.dp))
                                }
                            }

                            if (onToggleSelect != null) {
                                Button(
                                    onClick = {
                                        if (onMoveToTrash != null) {
                                            onDismiss()
                                            onMoveToTrash()
                                        } else onToggleSelect()
                                    },
                                    shape = RoundedCornerShape(15.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSelected && onMoveToTrash == null) Color(0xFF2B7A72) else Color(0xFFA94D58),
                                        contentColor = Color(0xFFF6FFFD)
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Icon(
                                        if (isSelected && onMoveToTrash == null) Icons.Default.Check else Icons.Outlined.DeleteOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            isSetReview && isSelected -> "Keep"
                                            isSetReview -> "Remove"
                                            onMoveToTrash != null -> "Trash"
                                            isSelected -> "Selected"
                                            else -> "Trash"
                                        },
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else if (item.type == MediaType.VIDEO && onShrinkVideo == null) {
                                OutlinedButton(
                                    onClick = { openItemExternally(context, item) },
                                    shape = RoundedCornerShape(15.dp),
                                    border = BorderStroke(1.dp, ext.glassBorderBright),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open in external player", maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlinePdfPreviewStage(
    item: MediaItem,
    onOpenExternally: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pageIndex by remember(item.id) { mutableIntStateOf(0) }
    var pageCount by remember(item.id) { mutableIntStateOf(0) }
    var pageBitmap by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(item.id) { mutableStateOf(true) }
    var failed by remember(item.id) { mutableStateOf(false) }

    var scale by remember(item.id, pageIndex) { mutableFloatStateOf(1f) }
    var offset by remember(item.id, pageIndex) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(item.id, pageIndex) {
        loading = true
        failed = false
        val rendered = withContext(Dispatchers.IO) {
            runCatching {
                val pfd: ParcelFileDescriptor? = if (item.path.isNotBlank() && File(item.path).exists()) {
                    ParcelFileDescriptor.open(File(item.path), ParcelFileDescriptor.MODE_READ_ONLY)
                } else {
                    context.contentResolver.openFileDescriptor(Uri.parse(item.uri), "r")
                }
                pfd?.use { descriptor ->
                    PdfRenderer(descriptor).use { renderer ->
                        val count = renderer.pageCount
                        if (count <= 0) return@use null
                        val safeIdx = pageIndex.coerceIn(0, count - 1)
                        renderer.openPage(safeIdx).use { page ->
                            val targetW = 1080
                            val targetH = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * targetW)
                                .toInt()
                                .coerceIn(200, 2200)
                            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(AndroidColor.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            count to bmp
                        }
                    }
                }
            }.getOrNull()
        }
        if (rendered != null) {
            pageCount = rendered.first
            pageBitmap = rendered.second
        } else {
            failed = true
        }
        loading = false
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val currentBmp = pageBitmap
        when {
            loading -> CircularProgressIndicator(color = CleanSpaceTheme.extended.success)
            failed || currentBmp == null -> {
                FileInfoStage(item = item, onOpenExternally = onOpenExternally)
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                        .pointerInput(item.id, pageIndex) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = nextScale
                                offset = if (nextScale > 1f) offset + pan else Offset.Zero
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = currentBmp.asImageBitmap(),
                        contentDescription = "PDF page ${pageIndex + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(10.dp))
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y
                            )
                    )
                }

                if (pageCount > 1) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = CleanSpaceTheme.extended.panelMid.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, CleanSpaceTheme.extended.glassBorderBright),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            IconButton(
                                enabled = pageIndex > 0,
                                onClick = { pageIndex-- }
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Previous page",
                                    tint = if (pageIndex > 0) Color.White else Color.White.copy(alpha = 0.35f)
                                )
                            }
                            Text(
                                text = "Page ${pageIndex + 1} / $pageCount",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                            IconButton(
                                enabled = pageIndex < pageCount - 1,
                                onClick = { pageIndex++ }
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Next page",
                                    tint = if (pageIndex < pageCount - 1) Color.White else Color.White.copy(alpha = 0.35f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FileInfoStage(
    item: MediaItem,
    onOpenExternally: () -> Unit
) {
    val ext = item.displayName.substringAfterLast('.', "").lowercase()
    val icon = when (ext) {
        "pdf" -> Icons.Outlined.PictureAsPdf
        "zip", "rar", "7z", "tar", "gz" -> Icons.Outlined.FolderZip
        "mp3", "m4a", "wav", "ogg", "flac", "aac" -> Icons.Outlined.AudioFile
        "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub" -> Icons.Outlined.Description
        else -> Icons.Outlined.InsertDriveFile
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(28.dp)
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(CleanSpaceTheme.extended.panelTop)
                .border(1.dp, CleanSpaceTheme.extended.glassBorderBright, RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = CleanSpaceTheme.extended.success, modifier = Modifier.size(36.dp))
        }
        Text(
            text = item.displayName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Text(
            text = "${Formatters.formatBytes(item.sizeBytes)} · ${Formatters.friendlyLocation(item.folderPath).breadcrumb}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Button(
            onClick = onOpenExternally,
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Open in another app")
        }
    }
}

/**
 * Custom Compose-native video player powered by ExoPlayer with frosted sea-glass controls
 * (replaces Media3's clunky XML controller so layout never clips or looks broken).
 */
@OptIn(UnstableApi::class)
@Composable
fun InlineVideoPlayer(
    uri: String,
    fallbackDurationMs: Long = 0L,
    autoplay: Boolean = true,
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = CleanSpaceTheme.extended

    val exoPlayer = remember(context) { ExoPlayer.Builder(context).build() }

    var isPlaying by remember(exoPlayer) { mutableStateOf(false) }
    var isBuffering by remember(exoPlayer) { mutableStateOf(true) }
    var isEnded by remember(exoPlayer) { mutableStateOf(false) }
    var playbackError by remember(exoPlayer) { mutableStateOf<String?>(null) }
    var isMuted by remember(exoPlayer) { mutableStateOf(false) }
    var speedIndex by remember(exoPlayer) { mutableIntStateOf(1) } // 0=0.5x, 1=1x, 2=1.5x, 3=2x
    val speeds = remember { listOf(0.5f, 1.0f, 1.5f, 2.0f) }
    val speedLabels = remember { listOf("0.5×", "1×", "1.5×", "2×") }

    var durationMs by remember(exoPlayer) { mutableLongStateOf(fallbackDurationMs.coerceAtLeast(0L)) }
    var positionMs by remember(exoPlayer) { mutableLongStateOf(0L) }
    var isScrubbing by remember(exoPlayer) { mutableStateOf(false) }
    var scrubFraction by remember(exoPlayer) { mutableFloatStateOf(0f) }
    var showCenterControls by remember(exoPlayer) { mutableStateOf(true) }
    var isWide by remember(exoPlayer) { mutableStateOf(false) }
    // Not keyed on uri: zoom and pan stay put when switching Before/After, to compare the same spot.
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var zoomOffset by remember { mutableStateOf(Offset.Zero) }
    var stageSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing) showCenterControls = true
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                isEnded = playbackState == Player.STATE_ENDED
                if (isEnded) showCenterControls = true
                val d = exoPlayer.duration
                if (d > 0L) durationMs = d
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0) isWide = videoSize.width * videoSize.pixelWidthHeightRatio > videoSize.height
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                isPlaying = false
                playbackError = error.localizedMessage ?: "Cannot play this video inline"
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, uri) {
        val hasSource = exoPlayer.currentMediaItem != null
        val position = if (hasSource) exoPlayer.currentPosition.coerceAtLeast(0L) else 0L
        val resume = if (hasSource) exoPlayer.playWhenReady && exoPlayer.playbackState != Player.STATE_ENDED else autoplay
        isScrubbing = false
        positionMs = position
        durationMs = fallbackDurationMs
        playbackError = null
        isBuffering = true
        exoPlayer.setMediaItem(ExoMediaItem.fromUri(Uri.parse(uri)), position)
        exoPlayer.playWhenReady = resume
        exoPlayer.prepare()
    }

    // Smooth 200ms progress polling while playing
    LaunchedEffect(exoPlayer, isScrubbing) {
        while (true) {
            if (!isScrubbing) {
                val d = exoPlayer.duration
                if (d > 0L) durationMs = d
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                positionMs = pos
            }
            delay(200L)
        }
    }

    // Auto-hide center overlay controls 2.8s after tapping while playing
    LaunchedEffect(showCenterControls, isPlaying, isEnded, isScrubbing) {
        if (showCenterControls && isPlaying && !isEnded && !isScrubbing) {
            delay(2800L)
            showCenterControls = false
        }
    }

    fun togglePlayPause() {
        if (isEnded) {
            exoPlayer.seekTo(0L)
            exoPlayer.playWhenReady = true
            exoPlayer.play()
        } else if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            exoPlayer.play()
        }
    }

    fun seekBy(deltaMs: Long) {
        val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, durationMs.coerceAtLeast(0L))
        exoPlayer.seekTo(target)
        positionMs = target
    }

    // Full screen turns the phone sideways for wide videos, so they really fill the screen.
    DisposableEffect(fullscreen, isWide) {
        val activity = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<android.app.Activity>().firstOrNull()
        val previous = activity?.requestedOrientation
        if (fullscreen && isWide) activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { if (previous != null) activity.requestedOrientation = previous }
    }

    Box(modifier = modifier) {
        // The video uses the whole area; the controls float on top and hide while it plays.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .onSizeChanged { stageSize = it }
                .pointerInput(Unit) {
                    // Pinch to zoom, drag to pan while zoomed in (taps still reach the clickable below).
                    detectTransformGestures { _, pan, zoom, _ ->
                        val next = (zoomScale * zoom).coerceIn(1f, 6f)
                        val maxX = stageSize.width * (next - 1f) / 2f
                        val maxY = stageSize.height * (next - 1f) / 2f
                        zoomScale = next
                        zoomOffset = if (next > 1f) {
                            Offset(
                                (zoomOffset.x + pan.x).coerceIn(-maxX, maxX),
                                (zoomOffset.y + pan.y).coerceIn(-maxY, maxY)
                            )
                        } else Offset.Zero
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    showCenterControls = !showCenterControls
                },
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShutterBackgroundColor(AndroidColor.TRANSPARENT)
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) {
                        view.player = exoPlayer
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = zoomScale,
                        scaleY = zoomScale,
                        translationX = zoomOffset.x,
                        translationY = zoomOffset.y
                    )
            )

            if (zoomScale > 1.05f) {
                Surface(
                    onClick = {
                        zoomScale = 1f
                        zoomOffset = Offset.Zero
                    },
                    shape = CircleShape,
                    color = ext.panelMid.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, ext.glassBorderBright),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                ) {
                    Text(
                        text = "Reset zoom",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            if (playbackError != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = ext.panelMid.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, ext.warning.copy(alpha = 0.45f)),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Inline playback unavailable",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            playbackError ?: "Use the Open icon above to play in your phone's video app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else if (isBuffering) {
                CircularProgressIndicator(
                    color = ext.success,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(44.dp)
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = playbackError == null && (showCenterControls || !isPlaying || isEnded) && !isBuffering,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    Surface(
                        onClick = { seekBy(-5_000L) },
                        shape = CircleShape,
                        color = ext.panelMid.copy(alpha = 0.80f),
                        border = BorderStroke(1.dp, ext.glassBorderBright),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Replay5,
                                contentDescription = "Rewind 5 seconds",
                                tint = Color(0xFFF3FCFA),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = { togglePlayPause() },
                        shape = CircleShape,
                        color = ext.panelTop.copy(alpha = 0.88f),
                        border = BorderStroke(1.5.dp, ext.success.copy(alpha = 0.65f)),
                        modifier = Modifier.size(68.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = when {
                                    isEnded -> Icons.Default.Replay
                                    isPlaying -> Icons.Default.Pause
                                    else -> Icons.Default.PlayArrow
                                },
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color(0xFFF5FFFD),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = { seekBy(5_000L) },
                        shape = CircleShape,
                        color = ext.panelMid.copy(alpha = 0.80f),
                        border = BorderStroke(1.dp, ext.glassBorderBright),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Forward5,
                                contentDescription = "Forward 5 seconds",
                                tint = Color(0xFFF3FCFA),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }

        // Scrub and playback bar
        androidx.compose.animation.AnimatedVisibility(
            visible = showCenterControls || !isPlaying || isEnded || isScrubbing,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ext.panelMid.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, ext.glassBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val displayPosMs = if (isScrubbing) (scrubFraction * durationMs).toLong() else positionMs
                    val sliderValue = if (isScrubbing) {
                        scrubFraction
                    } else if (durationMs > 0L) {
                        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = formatPlayerClock(displayPosMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold
                        )
                        Slider(
                            value = sliderValue,
                            onValueChange = { frac ->
                                isScrubbing = true
                                scrubFraction = frac
                            },
                            onValueChangeFinished = {
                                val target = (scrubFraction * durationMs).toLong().coerceIn(0L, durationMs.coerceAtLeast(0L))
                                exoPlayer.seekTo(target)
                                positionMs = target
                                isScrubbing = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = ext.success,
                                activeTrackColor = ext.success,
                                inactiveTrackColor = Color(0xFF28424A)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = formatPlayerClock(durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = { togglePlayPause() },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = when {
                                        isEnded -> Icons.Default.Replay
                                        isPlaying -> Icons.Default.Pause
                                        else -> Icons.Default.PlayArrow
                                    },
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = ext.success,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    isMuted = !isMuted
                                    exoPlayer.volume = if (isMuted) 0f else 1f
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = if (isMuted) "Unmute" else "Mute",
                                    tint = if (isMuted) ext.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        IconButton(onClick = onToggleFullscreen, modifier = Modifier.size(44.dp)) {
                            Icon(
                                imageVector = if (fullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                contentDescription = if (fullscreen) "Exit full screen" else "Full screen",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Surface(
                            onClick = {
                                speedIndex = (speedIndex + 1) % speeds.size
                                exoPlayer.setPlaybackSpeed(speeds[speedIndex])
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = if (speedIndex == 1) Color(0xFF0E1D22).copy(alpha = 0.7f) else ext.successContainer,
                            border = BorderStroke(
                                1.dp,
                                if (speedIndex == 1) ext.glassBorder else ext.success.copy(alpha = 0.45f)
                            )
                        ) {
                            Text(
                                text = speedLabels[speedIndex],
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (speedIndex == 1) MaterialTheme.colorScheme.onSurfaceVariant else ext.success,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MediaViewerDialog(
    fullscreen: Boolean,
    onDismiss: () -> Unit,
    content: @Composable (WindowInsets) -> Unit
) {
    // Floating dialog windows can report smaller bar insets than their edge-to-edge host.
    val hostInsets = WindowInsets.safeDrawing.union(WindowInsets.navigationBarsIgnoringVisibility)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false
        )
    ) {
        ImmersiveVideoBars(fullscreen)
        val currentInsets = WindowInsets.safeDrawing
            .union(WindowInsets.mandatorySystemGestures.only(WindowInsetsSides.Bottom))
        // Extra 20dp floor so bottom action buttons never sit under the Android navigation bar/gesture area.
        content(if (fullscreen) currentInsets else currentInsets.union(hostInsets).union(WindowInsets(bottom = 20.dp)))
    }
}

@Composable
private fun ImmersiveVideoBars(fullscreen: Boolean) {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    DisposableEffect(window, fullscreen) {
        val controller = window?.takeIf { fullscreen }?.let {
            WindowCompat.getInsetsController(it, it.decorView)
        }
        val previousBehavior = controller?.systemBarsBehavior
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            if (previousBehavior != null) controller?.systemBarsBehavior = previousBehavior
        }
    }
}

private fun formatPlayerClock(millis: Long): String {
    val totalSec = (millis / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0L) "%d:%02d:%02d".format(hrs, mins, secs) else "%d:%02d".format(mins, secs)
}

/** A button in the comparison; with [confirmText] it asks before running [onClick]. */
class ComparisonAction(
    val label: String,
    val onClick: () -> Unit,
    val confirmTitle: String = "",
    val confirmText: String? = null,
    val confirmLabel: String = label
)

@Composable
fun BeforeAfterVideoDialog(
    displayName: String,
    targetLabel: String,
    originalBytes: Long,
    shrunkBytes: Long,
    savedBytes: Long,
    afterUri: String,
    beforeUri: String?,
    isHdrToneMapped: Boolean,
    note: String?,
    mainAction: ComparisonAction?,
    onDiscardOutput: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val ext = CleanSpaceTheme.extended
    val context = LocalContext.current
    val hasOriginal = !beforeUri.isNullOrBlank()
    var showingAfter by remember(afterUri) { mutableStateOf(!hasOriginal) }
    var fullscreen by remember(afterUri) { mutableStateOf(false) }
    var confirmMain by remember(afterUri) { mutableStateOf(false) }
    val activeUri = if (showingAfter) afterUri else beforeUri.orEmpty()
    var activeMeta by remember(activeUri) { mutableStateOf<ViewerMetadata?>(null) }
    LaunchedEffect(activeUri) {
        activeMeta = if (activeUri.isNotBlank()) MediaMetadataReader.readVideoUri(context, activeUri) else null
    }

    MediaViewerDialog(fullscreen, { if (fullscreen) fullscreen = false else onDismiss() }) { safeInsets ->
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = if (fullscreen) Color.Black else Color(0xFF071014),
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(safeInsets)
            ) {
                if (!fullscreen) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FrostedIconButton(
                            icon = Icons.Default.Close,
                            contentDescription = "Close comparison",
                            onClick = onDismiss
                        )
                        Column {
                            Text(displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "Smaller copy uses ${Formatters.formatBytes(savedBytes)} less",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.success
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VideoComparisonTab(
                        title = "Before / Original",
                        size = if (hasOriginal) Formatters.formatBytes(originalBytes) else "Unavailable",
                        selected = !showingAfter,
                        enabled = hasOriginal,
                        onClick = { showingAfter = false },
                        modifier = Modifier.weight(1f)
                    )
                    VideoComparisonTab(
                        title = "After / Compressed",
                        size = if (afterUri.isBlank()) "Unavailable" else "${Formatters.formatBytes(shrunkBytes)} / $targetLabel",
                        selected = showingAfter,
                        enabled = afterUri.isNotBlank(),
                        onClick = { showingAfter = true },
                        modifier = Modifier.weight(1f)
                    )
                }

                run {
                    var beforeMeta by remember(beforeUri) { mutableStateOf<ViewerMetadata?>(null) }
                    var afterMeta by remember(afterUri) { mutableStateOf<ViewerMetadata?>(null) }
                    LaunchedEffect(beforeUri, afterUri) {
                        beforeMeta = beforeUri?.takeIf { it.isNotBlank() }?.let { MediaMetadataReader.readVideoUri(context, it) }
                        afterMeta = afterUri.takeIf { it.isNotBlank() }?.let { MediaMetadataReader.readVideoUri(context, it) }
                    }
                    val b = beforeMeta
                    val a = afterMeta
                    // The details box below already shows date/place/resolution of the video being played,
                    // so only speak up when the compressed copy lost something from the original.
                    if (b != null && a != null) {
                        val dateOk = b.dateMillis <= 0L || kotlin.math.abs(a.dateMillis - b.dateMillis) < 2000L
                        val gpsOk = b.gpsLabel == null || a.gpsLabel != null
                        val problems = listOfNotNull(
                            "date differs".takeIf { !dateOk },
                            "location missing".takeIf { !gpsOk }
                        )
                        if (problems.isNotEmpty()) {
                            Text(
                                text = "Heads up: " + problems.joinToString(" and ") + " in the compressed copy",
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.warning,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                activeMeta?.let { meta ->
                    if (meta.dateMillis > 0L || meta.gpsLabel != null || meta.resolutionLabel != null) {
                        AlwaysVisibleMetadataStrip(
                            metadata = meta,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }

                InlineVideoPlayer(
                    uri = activeUri,
                    autoplay = false,
                    fullscreen = fullscreen,
                    onToggleFullscreen = { fullscreen = !fullscreen },
                    modifier = Modifier.fillMaxWidth().weight(1f)
                )

                if (!fullscreen) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isHdrToneMapped) {
                            Text("The compressed copy was converted from HDR to SDR.", style = MaterialTheme.typography.bodySmall)
                        }
                        if (note != null) {
                            Text(
                                note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (mainAction != null || onDiscardOutput != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        onDiscardOutput?.invoke()
                                        onDismiss()
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        if (onDiscardOutput != null) "Trash smaller copy" else "Done",
                                        textAlign = TextAlign.Center
                                    )
                                }
                                if (mainAction != null) {
                                    Button(
                                        onClick = {
                                            if (mainAction.confirmText != null) {
                                                confirmMain = true
                                            } else {
                                                mainAction.onClick()
                                                onDismiss()
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(mainAction.label, textAlign = TextAlign.Center)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    val confirmText = mainAction?.confirmText
    if (confirmMain && confirmText != null) {
        AlertDialog(
            onDismissRequest = { confirmMain = false },
            title = { Text(mainAction.confirmTitle) },
            text = { Text(confirmText) },
            dismissButton = {
                TextButton(onClick = { confirmMain = false }) { Text("Cancel") }
            },
            confirmButton = {
                Button(onClick = {
                    confirmMain = false
                    mainAction.onClick()
                    onDismiss()
                }) { Text(mainAction.confirmLabel) }
            }
        )
    }

}

@Composable
private fun VideoComparisonTab(
    title: String,
    size: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val ext = CleanSpaceTheme.extended
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) ext.successContainer else ext.panelMid,
        border = if (selected) BorderStroke(1.dp, ext.success.copy(alpha = 0.55f)) else null,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)
        ) {
            Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Text(
                size,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ZoomablePhotoStage(
    uri: String,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    var scale by remember(uri) { mutableFloatStateOf(1f) }
    var offset by remember(uri) { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier.pointerInput(uri) {
            detectTransformGestures { _, pan, zoom, _ ->
                val nextScale = (scale * zoom).coerceIn(1f, 5f)
                scale = nextScale
                offset = if (nextScale > 1f) offset + pan else Offset.Zero
            }
        },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = Uri.parse(uri),
            contentDescription = contentDescription,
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
        if (scale > 1.05f) {
            Surface(
                onClick = {
                    scale = 1f
                    offset = Offset.Zero
                },
                shape = CircleShape,
                color = CleanSpaceTheme.extended.panelMid.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, CleanSpaceTheme.extended.glassBorderBright),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(14.dp)
            ) {
                Text(
                    text = "Reset zoom",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlwaysVisibleMetadataStrip(
    metadata: ViewerMetadata,
    modifier: Modifier = Modifier
) {
    val ext = CleanSpaceTheme.extended
    val hasDate = metadata.dateMillis > 0L
    val hasFolder = metadata.folderTitle.isNotBlank() || metadata.folderBreadcrumb.isNotBlank()
    val hasGps = !metadata.gpsLabel.isNullOrBlank()
    val hasCamera = !metadata.cameraLabel.isNullOrBlank()
    if (!hasDate && !hasFolder && !hasGps && !hasCamera) return

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ext.panelMid.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, ext.glassBorder),
        modifier = modifier
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (hasDate) {
                MetadataBadgeItem(
                    icon = Icons.Outlined.CalendarToday,
                    text = Formatters.formatDateTime(metadata.dateMillis),
                    tint = ext.teal
                )
            }
            if (hasFolder) {
                val folderLabel = if (metadata.folderBreadcrumb.isNotBlank() &&
                    !metadata.folderBreadcrumb.equals(metadata.folderTitle, ignoreCase = true)
                ) {
                    "${metadata.folderTitle} · ${metadata.folderBreadcrumb}"
                } else {
                    metadata.folderTitle.ifBlank { metadata.folderBreadcrumb }
                }
                MetadataBadgeItem(
                    icon = Icons.Outlined.Folder,
                    text = folderLabel,
                    tint = ext.blue
                )
            }
            if (hasGps) {
                MetadataBadgeItem(
                    icon = Icons.Outlined.LocationOn,
                    text = metadata.gpsLabel!!,
                    tint = ext.success
                )
            }
            if (hasCamera) {
                MetadataBadgeItem(
                    icon = Icons.Outlined.CameraAlt,
                    text = metadata.cameraLabel!!,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MetadataBadgeItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    tint: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FullscreenMetadataOverlay(
    metadata: ViewerMetadata,
    modifier: Modifier = Modifier
) {
    val line = buildList {
        if (metadata.dateMillis > 0L) add(Formatters.formatDateTime(metadata.dateMillis))
        if (metadata.folderTitle.isNotBlank()) add(metadata.folderTitle)
        metadata.gpsLabel?.let { add(it) }
    }.joinToString(" · ")
    if (line.isBlank()) return

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.Black.copy(alpha = 0.62f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (metadata.gpsLabel != null) Icons.Outlined.LocationOn else Icons.Outlined.CalendarToday,
                contentDescription = null,
                tint = CleanSpaceTheme.extended.teal,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = line,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
