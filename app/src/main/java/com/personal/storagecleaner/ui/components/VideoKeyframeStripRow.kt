package com.personal.storagecleaner.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.ui.Formatters
import com.personal.storagecleaner.video.VideoKeyframeExtractor
import java.util.Locale

/**
 * High-Speed Decision UI: Keyframe Strip (Multi-Take Videos).
 * Shows Duration, File Size, Resolution, and 4 extracted keyframes (start, mid, end)
 * via Media3 FrameExtractor so you don't have to play five 4K videos.
 */
@UnstableApi
@Composable
fun VideoKeyframeStripRow(
    video: FileRecordEntity,
    isStaged: Boolean,
    onToggleStage: () -> Unit,
    onProtectForever: () -> Unit
) {
    val context = LocalContext.current
    var frames by remember(video.fileKey) { mutableStateOf<List<Bitmap>>(emptyList()) }

    LaunchedEffect(video.fileKey) {
        frames = VideoKeyframeExtractor.extractKeyframes(
            context = context,
            videoPath = video.absolutePath,
            durationMillis = video.durationMillis,
            frameCount = 4
        )
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = isStaged, onCheckedChange = { onToggleStage() })
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = video.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val res = if (video.width > 0 && video.height > 0) {
                        "${video.width}×${video.height}"
                    } else {
                        "Video"
                    }
                    Text(
                        text = "${formatDuration(video.durationMillis)} • ${Formatters.formatBytes(video.sizeBytes)} • $res",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onProtectForever) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Protect Forever",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // 4-frame horizontal keyframe strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (frames.isEmpty()) {
                    repeat(4) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        )
                    }
                } else {
                    frames.forEach { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp)
                                .clip(RoundedCornerShape(6.dp))
                        )
                    }
                }
            }
        }
    }
}

private fun formatDuration(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", min, sec)
}
