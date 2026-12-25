package com.cleanspace.app.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cleanspace.app.ui.CompressionJob
import com.cleanspace.app.ui.CompressionJobStatus
import com.cleanspace.app.ui.Formatters
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.rules.VideoCompressionEstimator

/**
 * The one "compress this video" button used in every video list: shows the likely saving,
 * or the progress while the video is queued or being compressed.
 */
@Composable
fun CompressVideoButton(
    item: MediaItem,
    job: CompressionJob?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
) {
    val ext = CleanSpaceTheme.extended
    val estimate = remember(item.id, item.sizeBytes) {
        VideoCompressionEstimator.estimate(item, VideoCompressionEstimator.recommendedTarget(item))
    }
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        contentPadding = contentPadding,
        modifier = modifier
    ) {
        Icon(
            Icons.Default.Compress,
            contentDescription = null,
            tint = if (job != null) ext.purple else ext.success,
            modifier = Modifier.size(17.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = when (job?.status) {
                CompressionJobStatus.RUNNING -> "${(job.progress * 100).toInt()}%"
                CompressionJobStatus.QUEUED -> "In queue"
                else -> if (estimate.likelyWorthwhile) "Save ~${Formatters.formatBytes(estimate.estimatedSavedBytes)}" else "Compress"
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
