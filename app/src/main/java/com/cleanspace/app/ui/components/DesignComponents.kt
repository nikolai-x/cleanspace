package com.cleanspace.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.BurstMode
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.CleanupCard

data class CategoryVisual(
    val icon: ImageVector,
    val accent: Color,
    val container: Color
)

@Composable
fun categoryVisualFor(card: CleanupCard): CategoryVisual {
    val ext = CleanSpaceTheme.extended
    return when (card) {
        CleanupCard.EXACT_DUPLICATES -> CategoryVisual(Icons.Outlined.FileCopy, ext.warning, ext.warningContainer)
        CleanupCard.LARGE_VIDEOS -> CategoryVisual(Icons.Outlined.Movie, ext.purple, ext.purpleContainer)
        CleanupCard.BIGGEST_APPS -> CategoryVisual(Icons.Outlined.Apps, ext.blue, ext.blueContainer)
        CleanupCard.NOT_FROM_CAMERA -> CategoryVisual(Icons.Outlined.Forum, ext.teal, ext.tealContainer)
        CleanupCard.SCREENSHOTS -> CategoryVisual(Icons.Outlined.Screenshot, ext.cyan, ext.cyanContainer)
        CleanupCard.PROBABLY_NOT_KEEPERS -> CategoryVisual(Icons.Outlined.AutoFixHigh, ext.danger, ext.dangerContainer)
        CleanupCard.SIMILAR_SETS -> CategoryVisual(Icons.Outlined.BurstMode, ext.success, ext.successContainer)
        CleanupCard.REFERENCE_PHOTOS -> CategoryVisual(Icons.Outlined.Description, ext.slate, ext.slateContainer)
        CleanupCard.FILES -> CategoryVisual(Icons.Outlined.FolderZip, ext.slate, ext.slateContainer)
    }
}

fun cardDependsOnDeepAnalysis(card: CleanupCard): Boolean = when (card) {
    CleanupCard.EXACT_DUPLICATES,
    CleanupCard.SIMILAR_SETS,
    CleanupCard.PROBABLY_NOT_KEEPERS -> true
    else -> false
}

@Composable
fun CleanCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    borderColor: Color = CleanSpaceTheme.extended.cardBorder,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        content()
    }
}

@Composable
fun CategoryIconTile(
    card: CleanupCard,
    modifier: Modifier = Modifier,
    sizeDp: Int = 44
) {
    val visual = categoryVisualFor(card)
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(visual.container),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = visual.icon,
            contentDescription = null,
            tint = visual.accent,
            modifier = Modifier.size((sizeDp * 0.52f).dp)
        )
    }
}

@Composable
fun CompactTag(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = containerColor
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    granted: Boolean,
    modifier: Modifier = Modifier
) {
    val ext = CleanSpaceTheme.extended
    val bg = if (granted) ext.successContainer else ext.warningContainer
    val fg = if (granted) ext.success else ext.warning
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (granted) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(14.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(fg)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = fg
            )
        }
    }
}

@Composable
fun LiveAnalysisBanner(
    isScanning: Boolean,
    analyzedCount: Int,
    totalMediaCount: Int,
    modifier: Modifier = Modifier
) {
    val ext = CleanSpaceTheme.extended
    val progress = if (totalMediaCount > 0) (analyzedCount.toFloat() / totalMediaCount.toFloat()).coerceIn(0f, 1f) else 0f

    CleanCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isScanning) "Scanning your phone storage…" else "Deep analysis running",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isScanning) {
                            "Indexing photos, videos, and files"
                        } else {
                            "Checking duplicates, blur & bursts ($analyzedCount of $totalMediaCount) — results update live"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!isScanning && totalMediaCount > 0) {
                    CompactTag(
                        text = "${(progress * 100).toInt()}%",
                        containerColor = ext.successContainer,
                        contentColor = ext.success
                    )
                }
            }
            if (isScanning) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    strokeCap = StrokeCap.Round
                )
            } else {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (action != null) {
            Spacer(Modifier.height(18.dp))
            action()
        }
    }
}

@Composable
fun FileTypeIconTile(
    fileName: String,
    modifier: Modifier = Modifier,
    sizeDp: Int = 48
) {
    val extColors = CleanSpaceTheme.extended
    val ext = fileName.substringAfterLast('.', "").lowercase()
    val (icon, accent, container) = when (ext) {
        "pdf" -> Triple(Icons.Outlined.PictureAsPdf, extColors.danger, extColors.dangerContainer)
        "apk" -> Triple(Icons.Outlined.Android, extColors.success, extColors.successContainer)
        "zip", "rar", "7z", "tar", "gz" -> Triple(Icons.Outlined.FolderZip, extColors.warning, extColors.warningContainer)
        "mp3", "m4a", "wav", "ogg", "flac", "aac" -> Triple(Icons.Outlined.AudioFile, extColors.purple, extColors.purpleContainer)
        "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub" ->
            Triple(Icons.Outlined.Description, extColors.blue, extColors.blueContainer)
        else -> Triple(Icons.Outlined.InsertDriveFile, extColors.slate, extColors.slateContainer)
    }
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(container),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size((sizeDp * 0.52f).dp))
    }
}

@Composable
fun GuidedStepBanner(
    stepNumber: Int,
    totalSteps: Int,
    nextLabel: String?,
    onNextStep: () -> Unit,
    modifier: Modifier = Modifier
) {
    CleanCard(
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Guided cleanup · Step $stepNumber of $totalSteps",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = nextLabel?.let { "Next up: $it" } ?: "Final step in this guided pass",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            TextButton(onClick = onNextStep) {
                Text(if (nextLabel != null) "Next" else "Done")
                Spacer(Modifier.width(3.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
    }
}
