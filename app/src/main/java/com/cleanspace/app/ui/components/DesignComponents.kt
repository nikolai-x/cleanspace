package com.cleanspace.app.ui.components

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Compress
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
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.CleanupCard

data class NavTabItem(
    val label: String,
    val icon: ImageVector,
    val badgeCount: Int = 0
)

/** Flat background: the content brings the colour. */
@Composable
fun CalmBackdrop(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun calmTopAppBarColors(): TopAppBarColors = TopAppBarDefaults.topAppBarColors(
    containerColor = Color.Transparent,
    scrolledContainerColor = MaterialTheme.colorScheme.background,
    titleContentColor = MaterialTheme.colorScheme.onBackground,
    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
    actionIconContentColor = MaterialTheme.colorScheme.onBackground
)

/** The one main action of a screen. */
@Composable
fun PrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        modifier = modifier.fillMaxWidth().heightIn(min = 54.dp)
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 2)
    }
}

/** How full the phone is: used space, the part that could be freed, and what is still empty. */
@Composable
fun StorageBar(usedFraction: Float, reclaimableFraction: Float, modifier: Modifier = Modifier) {
    val used by animateFloatAsState(usedFraction.coerceIn(0f, 1f), tween(650, easing = FastOutSlowInEasing), label = "storageUsed")
    // A sliver stays visible even when little can be freed.
    val free = if (reclaimableFraction > 0f) reclaimableFraction.coerceIn(0.02f, 1f).coerceAtMost(used) else 0f
    val track = MaterialTheme.colorScheme.secondaryContainer
    val usedColor = MaterialTheme.colorScheme.outline
    val accent = MaterialTheme.colorScheme.primary
    Canvas(modifier.fillMaxWidth().height(12.dp).clip(CircleShape)) {
        val gap = 3.dp.toPx()
        val keepEnd = size.width * (used - free)
        val usedEnd = size.width * used
        drawRect(usedColor, size = Size(keepEnd.coerceAtLeast(0f), size.height))
        if (free > 0f) drawRect(accent, Offset(keepEnd + gap, 0f), Size((usedEnd - keepEnd - gap).coerceAtLeast(0f), size.height))
        drawRect(track, Offset(usedEnd + gap, 0f), Size((size.width - usedEnd - gap).coerceAtLeast(0f), size.height))
    }
}

@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        ),
        modifier = modifier.size(42.dp)
    ) {
        Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(21.dp))
    }
}

/** Floating glass tab bar. [aboveSystemBar] is false when a selection bar already sits below it. */
@Composable
fun BottomTabs(
    items: List<NavTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    aboveSystemBar: Boolean,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .then(if (aboveSystemBar) Modifier.navigationBarsPadding() else Modifier)
            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
            .fillMaxWidth()
            .height(66.dp)
            .glass(backdrop, CircleShape)
            // Taps between the tabs must not reach the list underneath.
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(6.dp)
            .selectableGroup()
    ) {
        items.forEachIndexed { index, item ->
            val selected = index == selectedIndex
            val pill by animateColorAsState(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent, label = "tabPill")
            val tint = if (selected) scheme.onSurface else scheme.onSurface.copy(alpha = 0.72f)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(pill)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(index) }),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                BadgedBox(badge = {
                    if (item.badgeCount > 0) Badge(containerColor = scheme.error, contentColor = scheme.onError) { Text("${item.badgeCount}") }
                }) {
                    Icon(item.icon, contentDescription = null, tint = if (selected) scheme.primary else tint, modifier = Modifier.size(23.dp))
                }
                Spacer(Modifier.height(3.dp))
                Text(item.label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
            }
        }
    }
}

fun categoryIconFor(card: CleanupCard): ImageVector = when (card) {
    CleanupCard.EXACT_DUPLICATES -> Icons.Outlined.FileCopy
    CleanupCard.LARGE_VIDEOS -> Icons.Outlined.Movie
    CleanupCard.BIGGEST_APPS -> Icons.Outlined.Apps
    CleanupCard.NOT_FROM_CAMERA -> Icons.Outlined.Forum
    CleanupCard.SCREENSHOTS -> Icons.Outlined.Screenshot
    CleanupCard.PROBABLY_NOT_KEEPERS -> Icons.Outlined.AutoFixHigh
    CleanupCard.SIMILAR_SETS -> Icons.Outlined.BurstMode
    CleanupCard.REFERENCE_PHOTOS -> Icons.Outlined.Description
    CleanupCard.FILES -> Icons.Outlined.FolderZip
}

fun cardDependsOnDeepAnalysis(card: CleanupCard): Boolean = when (card) {
    CleanupCard.EXACT_DUPLICATES,
    CleanupCard.SIMILAR_SETS,
    CleanupCard.PROBABLY_NOT_KEEPERS -> true
    else -> false
}

/** A card is a lighter surface. It only gets an outline when [borderColor] says something, such as "selected". */
@Composable
fun CleanCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    borderColor: Color = Color.Transparent,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor, contentColor = MaterialTheme.colorScheme.onSurface),
        border = if (borderColor == Color.Transparent) null else BorderStroke(1.5.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        content()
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
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.5.dp)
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
        color = bg,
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

data class LiveDiscoveryPill(
    val label: String,
    val accent: Color,
    val container: Color
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveAnalysisBanner(
    isScanning: Boolean,
    analyzedCount: Int,
    totalMediaCount: Int,
    foundTotalText: String? = null,
    discoveries: List<LiveDiscoveryPill> = emptyList(),
    modifier: Modifier = Modifier
) {
    val ext = CleanSpaceTheme.extended
    val progress = if (totalMediaCount > 0) (analyzedCount.toFloat() / totalMediaCount.toFloat()).coerceIn(0f, 1f) else 0f

    CleanCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = ext.successContainer.copy(alpha = 0.65f),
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
                    color = ext.success
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isScanning) "Scanning your phone storage…" else "Deep analysis running",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isScanning) {
                            if (totalMediaCount > 0) "Indexed $totalMediaCount media items so far…"
                            else "Indexing photos, videos, and files…"
                        } else {
                            val foundSuffix = foundTotalText?.let { " · Found $it so far" }.orEmpty()
                            "Analyzed $analyzedCount of $totalMediaCount$foundSuffix"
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
                    color = ext.success,
                    trackColor = Color(0xFF33363B),
                    strokeCap = StrokeCap.Round
                )
            } else {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = ext.success,
                    trackColor = Color(0xFF33363B),
                    strokeCap = StrokeCap.Round
                )
            }
            if (discoveries.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    discoveries.forEach { pill ->
                        CompactTag(
                            text = pill.label,
                            containerColor = pill.container,
                            contentColor = pill.accent
                        )
                    }
                }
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
    val ext = CleanSpaceTheme.extended
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(ext.panel),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ext.success,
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
        "mp3", "m4a", "wav", "ogg", "flac", "aac" -> Triple(Icons.Outlined.AudioFile, extColors.neutral, extColors.neutralContainer)
        "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub" ->
            Triple(Icons.Outlined.Description, extColors.blue, extColors.blueContainer)
        else -> Triple(Icons.Outlined.InsertDriveFile, extColors.neutral, extColors.neutralContainer)
    }
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(container),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size((sizeDp * 0.50f).dp))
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
    val ext = CleanSpaceTheme.extended
    CleanCard(
        containerColor = ext.panel.copy(alpha = 0.9f),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Guided cleanup · Step $stepNumber of $totalSteps",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = ext.success
                )
                Text(
                    text = nextLabel?.let { "Next up: $it" } ?: "Final step in this guided pass",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(onClick = onNextStep) {
                Text(if (nextLabel != null) "Next" else "Done", color = ext.success)
                Spacer(Modifier.width(3.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = ext.success, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/**
 * Clickable live status banner showing currently compressing video, queue count, or compressed total.
 */
@Composable
fun CompressionQueueBanner(
    activeName: String?,
    activeProgress: Float,
    queuedCount: Int,
    toCheckCount: Int,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = CleanSpaceTheme.extended
    val isActive = activeName != null || queuedCount > 0

    CleanCard(
        containerColor = if (isActive) ext.neutralContainer.copy(alpha = 0.78f) else ext.successContainer.copy(alpha = 0.55f),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpenQueue)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (isActive) ext.neutralContainer else ext.successContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Compress,
                        contentDescription = null,
                        tint = if (isActive) ext.neutral else ext.success,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (activeName != null) {
                            "Compressing: $activeName"
                        } else if (queuedCount > 0) {
                            "$queuedCount video${if (queuedCount == 1) "" else "s"} queued for compression"
                        } else {
                            "$toCheckCount compressed video${if (toCheckCount == 1) "" else "s"} to check"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            if (activeName != null) {
                                append("${(activeProgress * 100).toInt().coerceIn(0, 100)}%")
                                if (queuedCount > 0) append(" · +$queuedCount waiting in queue")
                                append(" · Tap to view queue")
                            } else {
                                append("Compare, then keep the smaller one")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                CompactTag(
                    text = if (isActive) "Queue" else "View",
                    containerColor = if (isActive) ext.neutralContainer else ext.successContainer,
                    contentColor = if (isActive) ext.neutral else ext.success
                )
            }
            if (activeName != null) {
                LinearProgressIndicator(
                    progress = { activeProgress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = ext.neutral,
                    trackColor = Color(0xFF33363B),
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}
