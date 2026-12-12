package com.cleanspace.app.ui.components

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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.PictureAsPdf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.cleanspace.app.ui.Formatters
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.rules.DateAndSourceRules
import com.cleanspace.core.rules.VideoCompressionEstimator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

fun openItemExternally(context: Context, item: MediaItem) {
    runCatching {
        val parsed = runCatching { Uri.parse(item.uri) }.getOrNull()
        val contentUri = when {
            parsed != null && parsed.scheme == "content" -> parsed
            item.path.isNotBlank() && File(item.path).exists() ->
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(item.path))
            else -> return
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, item.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Open with"))
    }
}

@Composable
fun MediaPreviewDialog(
    item: MediaItem,
    isSelected: Boolean,
    onDismiss: () -> Unit,
    onToggleSelect: (() -> Unit)? = null,
    onProtect: (() -> Unit)? = null,
    onShrinkVideo: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val ext = CleanSpaceTheme.extended
    val isPdf = item.displayName.lowercase().endsWith(".pdf") || item.mimeType == "application/pdf"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF071014),
            contentColor = MaterialTheme.colorScheme.onBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                // Sleek frosted top bar
                Row(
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
                                if (item.width > 0 && item.height > 0) append(" · ${item.width}×${item.height}")
                                if (item.durationMillis > 0L) append(" · ${Formatters.formatDuration(item.durationMillis)}")
                                append(" · ${Formatters.formatShortDate(DateAndSourceRules.effectiveDateMillis(item))}")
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
                }

                // Clean frosted bottom dock (at most 2 well-spaced, single-line buttons — never cramped!)
                Surface(
                    color = ext.panelMid.copy(alpha = 0.96f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    border = BorderStroke(1.dp, ext.glassBorderBright),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                        .weight(1.15f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Default.Compress, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (quickEst.likelyWorthwhile) {
                                            "Save ~${Formatters.formatBytes(quickEst.estimatedSavedBytes)}"
                                        } else {
                                            "Shrink"
                                        },
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else if (item.type == MediaType.FILE) {
                                OutlinedButton(
                                    onClick = { openItemExternally(context, item) },
                                    shape = RoundedCornerShape(15.dp),
                                    border = BorderStroke(1.dp, ext.glassBorderBright),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open", maxLines = 1, softWrap = false)
                                }
                            }

                            if (onToggleSelect != null) {
                                Button(
                                    onClick = onToggleSelect,
                                    shape = RoundedCornerShape(15.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSelected) Color(0xFF2B7A72) else Color(0xFFA94D58),
                                        contentColor = Color(0xFFF6FFFD)
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(
                                        if (isSelected) Icons.Default.Check else Icons.Outlined.DeleteOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (isSelected) "In trash" else "Trash",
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
                                        .height(48.dp)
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
            Text("Open with system viewer")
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
    initialPositionMs: Long = 0L,
    initialPlayWhenReady: Boolean = true,
    onPlaybackSnapshot: ((Long, Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = CleanSpaceTheme.extended

    val exoPlayer = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoMediaItem.fromUri(Uri.parse(uri)))
            prepare()
            if (initialPositionMs > 0L) seekTo(initialPositionMs)
            playWhenReady = initialPlayWhenReady
        }
    }

    var isPlaying by remember(uri) { mutableStateOf(initialPlayWhenReady) }
    var isBuffering by remember(uri) { mutableStateOf(true) }
    var isEnded by remember(uri) { mutableStateOf(false) }
    var playbackError by remember(uri) { mutableStateOf<String?>(null) }
    var isMuted by remember(uri) { mutableStateOf(false) }
    var speedIndex by remember(uri) { mutableIntStateOf(1) } // 0=0.5x, 1=1x, 2=1.5x, 3=2x
    val speeds = remember { listOf(0.5f, 1.0f, 1.5f, 2.0f) }
    val speedLabels = remember { listOf("0.5×", "1×", "1.5×", "2×") }

    var durationMs by remember(uri) { mutableLongStateOf(fallbackDurationMs.coerceAtLeast(0L)) }
    var positionMs by remember(uri) { mutableLongStateOf(initialPositionMs.coerceAtLeast(0L)) }
    var isScrubbing by remember(uri) { mutableStateOf(false) }
    var scrubFraction by remember(uri) { mutableFloatStateOf(0f) }
    var showCenterControls by remember(uri) { mutableStateOf(false) }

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

    // Smooth 200ms progress polling while playing
    LaunchedEffect(exoPlayer, isScrubbing) {
        while (true) {
            if (!isScrubbing) {
                val d = exoPlayer.duration
                if (d > 0L) durationMs = d
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                positionMs = pos
                onPlaybackSnapshot?.invoke(pos, exoPlayer.isPlaying)
            }
            delay(200L)
        }
    }

    // Auto-hide center overlay controls 2.8s after tapping while playing
    LaunchedEffect(showCenterControls, isPlaying, isEnded) {
        if (showCenterControls && isPlaying && !isEnded) {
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

    Column(modifier = modifier) {
        // Pure video canvas + floating center play/pause/skip overlay
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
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
                modifier = Modifier.fillMaxSize()
            )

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

        // Sleek frosted sea-glass scrub & playback bar sitting cleanly above the bottom dock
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

private fun formatPlayerClock(millis: Long): String {
    val totalSec = (millis / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0L) "%d:%02d:%02d".format(hrs, mins, secs) else "%d:%02d".format(mins, secs)
}

/**
 * Full-screen Before & After video comparison dialog for compressed videos.
 * Preserves exact playback timestamp when toggling between Original (Before) and Compressed (After)
 * so you can inspect visual quality on the exact same scene.
 */
@Composable
fun BeforeAfterVideoDialog(
    displayName: String,
    targetLabel: String,
    originalBytes: Long,
    shrunkBytes: Long,
    savedBytes: Long,
    afterUri: String,
    beforeUri: String?,
    canRestoreOriginal: Boolean,
    onRestoreOriginal: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val ext = CleanSpaceTheme.extended
    var showingAfter by remember(afterUri) { mutableStateOf(true) }
    var sharedPositionMs by remember(afterUri) { mutableLongStateOf(0L) }
    var sharedPlaying by remember(afterUri) { mutableStateOf(true) }
    val pctSaved = if (originalBytes > 0L) {
        ((savedBytes * 100L) / originalBytes).toInt().coerceIn(0, 99)
    } else 0

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF071014),
            contentColor = MaterialTheme.colorScheme.onBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                // Top bar
                Row(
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
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${Formatters.formatBytes(originalBytes)} → ${Formatters.formatBytes(shrunkBytes)} · Saved ${Formatters.formatBytes(savedBytes)} (-$pctSaved%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.success,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Segmented Before / After switcher (preserves playback timestamp!)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ext.panelMid.copy(alpha = 0.90f),
                    border = BorderStroke(1.dp, ext.glassBorderBright),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            onClick = { showingAfter = true },
                            shape = RoundedCornerShape(12.dp),
                            color = if (showingAfter) ext.successContainer else Color.Transparent,
                            border = if (showingAfter) BorderStroke(1.dp, ext.success.copy(alpha = 0.55f)) else null,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                            ) {
                                Text(
                                    "After · Compressed",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (showingAfter) ext.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                                Text(
                                    "${Formatters.formatBytes(shrunkBytes)} · $targetLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }

                        Surface(
                            onClick = { showingAfter = false },
                            shape = RoundedCornerShape(12.dp),
                            color = if (!showingAfter) ext.purpleContainer else Color.Transparent,
                            border = if (!showingAfter) BorderStroke(1.dp, ext.purple.copy(alpha = 0.55f)) else null,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                            ) {
                                Text(
                                    "Before · Original",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (!showingAfter) ext.purple else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                                Text(
                                    Formatters.formatBytes(originalBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Active player stage
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    val activeUri = if (showingAfter) afterUri else beforeUri
                    if (!activeUri.isNullOrBlank()) {
                        androidx.compose.runtime.key(activeUri) {
                            InlineVideoPlayer(
                                uri = activeUri,
                                initialPositionMs = sharedPositionMs,
                                initialPlayWhenReady = sharedPlaying,
                                onPlaybackSnapshot = { pos, playing ->
                                    sharedPositionMs = pos
                                    sharedPlaying = playing
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else {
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
                                    "Original video unavailable",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    "The original copy was already permanently deleted from trash or moved outside CleanSpace.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // Bottom frosted dock
                Surface(
                    color = ext.panelMid.copy(alpha = 0.96f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    border = BorderStroke(1.dp, ext.glassBorderBright),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Switch between After and Before above to compare quality at the exact same timestamp.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (canRestoreOriginal && onRestoreOriginal != null) {
                                OutlinedButton(
                                    onClick = {
                                        onRestoreOriginal()
                                        onDismiss()
                                    },
                                    shape = RoundedCornerShape(15.dp),
                                    border = BorderStroke(1.dp, ext.warning.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Default.Restore, contentDescription = null, tint = ext.warning, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Restore original", color = ext.warning, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Button(
                                onClick = onDismiss,
                                shape = RoundedCornerShape(15.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Done", maxLines = 1)
                            }
                        }
                    }
                }
            }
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
