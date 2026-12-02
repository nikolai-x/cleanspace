package com.personal.storagecleaner.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.ui.Formatters
import com.personal.storagecleaner.ui.theme.CleanSpaceColors
import java.io.File

/**
 * CleanSpace minimal mint leaf brand mark.
 */
@Composable
fun CleanSpaceLeafMark(
    size: Dp = 26.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val leaf = Path().apply {
            moveTo(w * 0.14f, h * 0.84f)
            cubicTo(w * 0.14f, h * 0.34f, w * 0.44f, h * 0.10f, w * 0.90f, h * 0.12f)
            cubicTo(w * 0.88f, h * 0.58f, w * 0.62f, h * 0.88f, w * 0.14f, h * 0.84f)
            close()
        }
        drawPath(leaf, color = CleanSpaceColors.Mint)

        val shadowHalf = Path().apply {
            moveTo(w * 0.14f, h * 0.84f)
            lineTo(w * 0.90f, h * 0.12f)
            cubicTo(w * 0.88f, h * 0.58f, w * 0.62f, h * 0.88f, w * 0.14f, h * 0.84f)
            close()
        }
        drawPath(shadowHalf, color = CleanSpaceColors.MintDeep.copy(alpha = 0.7f))
    }
}

/**
 * Segmented storage bar:
 * [  Used (slate)  | Recoverable (mint) |   Free (dark track)  ]
 */
@Composable
fun SegmentedStorageBar(
    usedFraction: Float,
    recoverableFraction: Float,
    modifier: Modifier = Modifier
) {
    val clampedUsed = usedFraction.coerceIn(0f, 1f)
    val clampedRecoverable = recoverableFraction.coerceIn(0f, clampedUsed)
    val keptUsed = (clampedUsed - clampedRecoverable).coerceAtLeast(0f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(CleanSpaceColors.BarTrack)
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            if (keptUsed > 0.005f) {
                Box(
                    modifier = Modifier
                        .weight(keptUsed)
                        .fillMaxSize()
                        .background(CleanSpaceColors.BarUsed)
                )
            }
            if (clampedRecoverable > 0.005f) {
                Box(
                    modifier = Modifier
                        .weight(clampedRecoverable)
                        .fillMaxSize()
                        .background(CleanSpaceColors.Mint)
                )
            }
            val free = (1f - clampedUsed).coerceAtLeast(0.001f)
            Box(
                modifier = Modifier
                    .weight(free)
                    .fillMaxSize()
            )
        }
    }
}

/**
 * Media-first rounded thumbnail for Discover and Timeline rows.
 */
@Composable
fun MediaThumbnail(
    path: String?,
    mimeType: String,
    size: Dp = 56.dp,
    cornerRadius: Dp = 12.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isVisual = mimeType.startsWith("image/") || mimeType.startsWith("video/")
    val isVideo = mimeType.startsWith("video/")

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(CleanSpaceColors.SurfaceElevated)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (isVisual && !path.isNullOrBlank()) {
            AsyncImage(
                model = File(path),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (isVideo) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color(0xAA000000)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        } else {
            Icon(
                imageVector = Icons.Default.InsertDriveFile,
                contentDescription = null,
                tint = CleanSpaceColors.TextSecondary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * Instant tap-to-inspect full-screen photo preview with pinch-zoom.
 */
@Composable
fun FullScreenPhotoPreviewDialog(
    file: FileRecordEntity,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = file.displayName,
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${Formatters.formatBytes(file.sizeBytes)} • ${Formatters.shortFolderPath(file.parentFolderPath)}",
                            color = CleanSpaceColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val next = (scale * zoom).coerceIn(1f, 6f)
                                scale = next
                                offset = if (next > 1f) offset + pan else Offset.Zero
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = File(file.absolutePath),
                        contentDescription = file.displayName,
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
                }
            }
        }
    }
}
