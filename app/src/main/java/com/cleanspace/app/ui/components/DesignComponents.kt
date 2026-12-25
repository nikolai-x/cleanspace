package com.cleanspace.app.ui.components

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.shadow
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
    val content = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (enabled) Modifier.shadow(12.dp, CircleShape, ambientColor = ActionGlow, spotColor = ActionGlow) else Modifier)
            .clip(CircleShape)
            .background(if (enabled) ActionBrush else SolidColor(MaterialTheme.colorScheme.surfaceContainerHigh))
            .border(1.dp, if (enabled) ActionEdge else SolidColor(MaterialTheme.colorScheme.outlineVariant), CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.titleMedium, color = content, textAlign = TextAlign.Center, maxLines = 2)
    }
}

private val ActionGlow = Color(0xFF35B8F5)
internal val ActionBrush = Brush.horizontalGradient(listOf(Color(0xFF3B5BE8), Color(0xFF1273CC), Color(0xFF0B8178)))
internal val ActionEdge = Brush.verticalGradient(listOf(Color(0xFFDDF6FF).copy(alpha = 0.75f), Color(0xFF7FD8FF).copy(alpha = 0.35f)))

/** Each kind of clutter has its own colour, the same everywhere in the app. */
object Accents {
    val violet = Color(0xFFC0A8FF)
    val aqua = Color(0xFF7DDCFF)
    val mint = Color(0xFF85EBC1)
    val amber = Color(0xFFFFC978)
    val coral = Color(0xFFFFA48F)
    val pink = Color(0xFFFF9FCB)
    val blue = Color(0xFF93B9FF)
}

fun categoryAccentFor(card: CleanupCard): Color = when (card) {
    CleanupCard.LARGE_VIDEOS -> Accents.violet
    CleanupCard.EXACT_DUPLICATES -> Accents.amber
    CleanupCard.SIMILAR_SETS -> Accents.aqua
    CleanupCard.NOT_FROM_CAMERA -> Accents.mint
    CleanupCard.SCREENSHOTS -> Accents.pink
    CleanupCard.PROBABLY_NOT_KEEPERS -> Accents.coral
    CleanupCard.FILES, CleanupCard.REFERENCE_PHOTOS, CleanupCard.BIGGEST_APPS -> Accents.blue
}

/** Icon on a softly lit tile. */
@Composable
fun AccentIconTile(icon: ImageVector, accent: Color, modifier: Modifier = Modifier, size: Dp = 46.dp) {
    val shape = RoundedCornerShape(size * 0.32f)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.40f), accent.copy(alpha = 0.13f))))
            .border(1.dp, accent.copy(alpha = 0.42f), shape),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = lerp(accent, Color.White, 0.35f), modifier = Modifier.size(size * 0.52f))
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
        modifier = modifier.size(44.dp).border(1.dp, Color(0xFFD6ECFF).copy(alpha = 0.28f), CircleShape)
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
            .glass(backdrop, RoundedCornerShape(27.dp))
            // Taps between the tabs must not reach the list underneath.
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(6.dp)
            .selectableGroup()
    ) {
        items.forEachIndexed { index, item ->
            val selected = index == selectedIndex
            val lit by animateFloatAsState(if (selected) 1f else 0f, tween(210), label = "tabPill")
            val tint = if (selected) Color.White else Color(0xFFCBD7F2)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(21.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF4FB4F2).copy(alpha = 0.62f * lit), Color(0xFF2B62D0).copy(alpha = 0.50f * lit))))
                    .border(1.dp, Color(0xFFBFE8FF).copy(alpha = 0.45f * lit), RoundedCornerShape(21.dp))
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(index) }),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                BadgedBox(badge = {
                    if (item.badgeCount > 0) Badge(containerColor = scheme.error, contentColor = scheme.onError) { Text("${item.badgeCount}") }
                }) {
                    Icon(item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(23.dp))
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

/** Raised panel with a soft light from the top left. [borderColor] marks something, such as "selected". */
@Composable
fun CleanCard(
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Unspecified,
    borderColor: Color = Color.Transparent,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    val marked = borderColor != Color.Transparent
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (containerColor.isSpecified) SolidColor(containerColor) else PanelBrush)
            .border(if (marked) 1.5.dp else 1.dp, if (marked) SolidColor(borderColor) else PanelEdge, shape)
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface, content = content)
    }
}

private val PanelBrush = Brush.linearGradient(listOf(Color(0xFF293C74), Color(0xFF1B2853), Color(0xFF141E42)))
private val PanelEdge = Brush.verticalGradient(listOf(Color(0xFF9DBBF5).copy(alpha = 0.42f), Color(0xFF7F9BDB).copy(alpha = 0.18f)))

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
                    trackColor = Color(0xFF2B3A6B),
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
                    trackColor = Color(0xFF2B3A6B),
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
        AccentIconTile(icon, Accents.aqua, size = 76.dp)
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
        containerColor = if (isActive) ext.neutralContainer else Color.Unspecified,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onOpenQueue)
    ) {
        Column(
            modifier = Modifier
                .background(Brush.horizontalGradient(0f to Accents.mint.copy(alpha = 0.26f), 1f to Accents.mint.copy(alpha = 0.06f)))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AccentIconTile(Icons.Default.Compress, if (isActive) Accents.blue else Accents.mint, size = 42.dp)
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
                    containerColor = Color.White.copy(alpha = 0.12f),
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
                    trackColor = Color(0xFF2B3A6B),
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}
