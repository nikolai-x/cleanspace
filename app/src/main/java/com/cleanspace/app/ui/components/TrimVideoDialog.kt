package com.cleanspace.app.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.cleanspace.app.ui.Formatters
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.ports.ShrinkTarget
import com.cleanspace.core.rules.VideoCompressionEstimator
import com.cleanspace.platform.analyzer.AndroidAnalyzer
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Composable
fun TrimVideoDialog(
    video: MediaItem,
    analyzer: AndroidAnalyzer,
    isQueueBusy: Boolean = false,
    onDismiss: () -> Unit,
    onConfirmTrim: (startMs: Long, endMs: Long, target: ShrinkTarget) -> Unit
) {
    val context = LocalContext.current
    val ext = CleanSpaceTheme.extended

    var durationMs by remember(video.id) {
        mutableLongStateOf(video.durationMillis.coerceAtLeast(1_000L))
    }
    var range by remember(video.id) { mutableStateOf(0f..1f) }
    var alsoCompress by remember(video.id) { mutableStateOf(false) }
    var filmstrip by remember(video.id) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var smartSuggestion by remember(video.id) { mutableStateOf<Pair<Long, Long>?>(null) }
    var suggestionChecked by remember(video.id) { mutableStateOf(false) }
    var fineStep by remember(video.id) { mutableStateOf(false) }
    var isPlaying by remember(video.id) { mutableStateOf(false) }
    var isMuted by remember(video.id) { mutableStateOf(false) }
    var currentPosMs by remember(video.id) { mutableLongStateOf(0L) }

    val startMs = (range.start * durationMs).toLong().coerceIn(0L, durationMs)
    val endMs = (range.endInclusive * durationMs).toLong().coerceIn(startMs, durationMs)
    val keptMs = (endMs - startMs).coerceAtLeast(0L)
    val cutMs = (durationMs - keptMs).coerceAtLeast(0L)
    val canConfirm = keptMs >= 1_000L && cutMs >= 500L

    val recommendedTarget = remember(video) { VideoCompressionEstimator.recommendedTarget(video) }
    val chosenTarget = if (alsoCompress) recommendedTarget else ShrinkTarget.ORIGINAL

    val estimatedSavedBytes = remember(video, keptMs, durationMs, chosenTarget) {
        val ratio = if (durationMs > 0L) (keptMs.toDouble() / durationMs.toDouble()).coerceIn(0.05, 1.0) else 1.0
        val outBytes = if (chosenTarget == ShrinkTarget.ORIGINAL) {
            (video.sizeBytes * ratio * 0.88).toLong()
        } else {
            VideoCompressionEstimator.estimate(video.copy(durationMillis = keptMs), chosenTarget).estimatedOutputBytes
        }
        (video.sizeBytes - outBytes).coerceAtLeast(0L)
    }
    val savedPct = if (video.sizeBytes > 0L) {
        ((estimatedSavedBytes * 100.0) / video.sizeBytes).roundToInt().coerceIn(0, 98)
    } else 0

    val exoPlayer = remember(video.uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoMediaItem.fromUri(Uri.parse(video.uri)))
            prepare()
            playWhenReady = false
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && exoPlayer.duration > 0L) {
                    durationMs = exoPlayer.duration
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            runCatching { exoPlayer.release() }
        }
    }

    // Loop preview smoothly within [startMs, endMs] while playing
    LaunchedEffect(exoPlayer, startMs, endMs, isPlaying) {
        while (true) {
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            currentPosMs = pos
            if (isPlaying && endMs > startMs && pos >= endMs - 80L) {
                exoPlayer.seekTo(startMs)
            }
            delay(120L)
        }
    }

    // Independent effects so the suggestion never waits for thumbnails (and vice versa).
    LaunchedEffect(video.id) {
        val frameCount = (video.durationMillis / 30_000L).toInt().coerceIn(8, 14)
        filmstrip = analyzer.extractFilmstripFrames(video, count = frameCount, fullSpan = true)
    }
    LaunchedEffect(video.id) {
        smartSuggestion = analyzer.suggestSmartTrimRange(video)
        suggestionChecked = true
    }

    // Moves one handle by deltaMs, keeping at least 1s between handles, and previews that frame.
    fun nudge(moveStart: Boolean, deltaMs: Long) {
        val total = durationMs.toFloat()
        if (moveStart) {
            val newStart = (startMs + deltaMs).coerceIn(0L, (endMs - 1_000L).coerceAtLeast(0L))
            range = (newStart / total)..range.endInclusive
            exoPlayer.pause()
            exoPlayer.seekTo(newStart)
        } else {
            val newEnd = (endMs + deltaMs).coerceIn((startMs + 1_000L).coerceAtMost(durationMs), durationMs)
            range = range.start..(newEnd / total)
            exoPlayer.pause()
            exoPlayer.seekTo((newEnd - 300L).coerceAtLeast(startMs))
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = ext.panelMid,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, ext.glassBorderBright),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Outlined.ContentCut,
                        contentDescription = null,
                        tint = ext.teal,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Trim video", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "Cuts the start or end · ${video.displayName} · ${Formatters.formatBytes(video.sizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                // Live video preview stage
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                setShutterBackgroundColor(AndroidColor.BLACK)
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        update = { it.player = exoPlayer },
                        modifier = Modifier.fillMaxSize()
                    )

                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (exoPlayer.isPlaying) {
                                        exoPlayer.pause()
                                    } else {
                                        if (exoPlayer.currentPosition < startMs || exoPlayer.currentPosition >= endMs - 100L) {
                                            exoPlayer.seekTo(startMs)
                                        }
                                        exoPlayer.play()
                                    }
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.White
                                )
                            }
                            Text(
                                text = "${formatTrimClock(currentPosMs)} / ${formatTrimClock(durationMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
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
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Suggestion slot: fixed height so the layout never jumps when analysis finishes.
                Box(
                    modifier = Modifier.fillMaxWidth().height(40.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    val suggestion = smartSuggestion
                    if (suggestion != null) {
                        val (sugStart, sugEnd) = suggestion
                        val sugStartFrac = (sugStart.toFloat() / durationMs.toFloat()).coerceIn(0f, 0.95f)
                        val sugEndFrac = (sugEnd.toFloat() / durationMs.toFloat()).coerceIn(sugStartFrac + 0.05f, 1f)
                        Surface(
                            onClick = {
                                range = sugStartFrac..sugEndFrac
                                exoPlayer.pause()
                                exoPlayer.seekTo(sugStart)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = ext.successContainer.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, ext.success.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = ext.success,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Tap to skip dark/static ends (${formatTrimClock(sugStart)} – ${formatTrimClock(sugEnd)})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    } else {
                        Text(
                            text = if (suggestionChecked) "No dark or static ends found" else "Checking for dark or static ends…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }

                // Filmstrip with dimmed cut regions + RangeSlider
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0C171B))
                            .border(1.dp, ext.glassBorder, RoundedCornerShape(12.dp))
                    ) {
                        val validFrames = remember(filmstrip) { filmstrip.filter { !it.isRecycled } }
                        if (validFrames.isNotEmpty()) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                validFrames.forEach { bmp ->
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                    )
                                }
                            }
                        }
                        // Dimmed overlays showing cut-out head & tail
                        val leftWidth = maxWidth * range.start.coerceIn(0f, 1f)
                        val rightWidth = maxWidth * (1f - range.endInclusive.coerceIn(0f, 1f))
                        if (leftWidth > 0.dp) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .width(leftWidth)
                                    .fillMaxHeight()
                                    .background(Color.Black.copy(alpha = 0.68f))
                            )
                        }
                        if (rightWidth > 0.dp) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .width(rightWidth)
                                    .fillMaxHeight()
                                    .background(Color.Black.copy(alpha = 0.68f))
                            )
                        }
                    }

                    RangeSlider(
                        value = range,
                        onValueChange = { next ->
                            val minSpan = (1_000f / durationMs.toFloat()).coerceIn(0.01f, 0.5f)
                            val clampedStart = next.start.coerceIn(0f, (1f - minSpan).coerceAtLeast(0f))
                            val clampedEnd = next.endInclusive.coerceIn((clampedStart + minSpan).coerceAtMost(1f), 1f)
                            val startMoved = kotlin.math.abs(clampedStart - range.start) >= kotlin.math.abs(clampedEnd - range.endInclusive)
                            range = clampedStart..clampedEnd
                            exoPlayer.pause()
                            val seekMs = ((if (startMoved) clampedStart else clampedEnd) * durationMs).toLong()
                            exoPlayer.seekTo(seekMs)
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = ext.teal,
                            activeTrackColor = ext.teal,
                            inactiveTrackColor = Color(0xFF22373F)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Start ${formatTrimClock(startMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        CompactTag(
                            text = "Keep ${formatTrimClock(keptMs)}",
                            containerColor = ext.tealContainer,
                            contentColor = ext.teal
                        )
                        Text(
                            "End ${formatTrimClock(endMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    val step = if (fineStep) 100L else 1_000L
                    val stepLabel = if (fineStep) "0.1s" else "1s"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { nudge(true, -step) }) { Text("Start −$stepLabel") }
                            TextButton(onClick = { nudge(true, step) }) { Text("+$stepLabel") }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { nudge(false, -step) }) { Text("End −$stepLabel") }
                            TextButton(onClick = { nudge(false, step) }) { Text("+$stepLabel") }
                        }
                    }
                    TextButton(
                        onClick = { fineStep = !fineStep },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(if (fineStep) "Precision: 0.1s (tap for 1s)" else "Precision: 1s (tap for 0.1s)")
                    }
                }

                // Live savings & optional compression switch
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ext.glassSurface,
                    border = BorderStroke(1.dp, ext.glassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (canConfirm) "Estimated savings" else "Drag handles to trim",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (canConfirm) {
                                Text(
                                    text = "~${Formatters.formatBytes(estimatedSavedBytes)} ($savedPct%)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ext.success
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Also compress (${recommendedTarget.label})",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "Off keeps original resolution; on trims & shrinks in one pass",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = alsoCompress,
                                onCheckedChange = { alsoCompress = it }
                            )
                        }
                    }
                }

                Text(
                    "Preserves original date, GPS & folder. Compare Before & After in Compressions before trashing the original.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = { onConfirmTrim(startMs, endMs, chosenTarget) },
                        enabled = canConfirm,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1.3f).heightIn(min = 46.dp)
                    ) {
                        Text(if (isQueueBusy) "Queue trim" else "Trim video")
                    }
                }
            }
        }
    }
}

private fun formatTrimClock(millis: Long): String {
    val totalSec = (millis / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%d:%02d".format(mins, secs)
}
