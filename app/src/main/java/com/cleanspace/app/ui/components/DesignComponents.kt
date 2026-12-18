package com.cleanspace.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.CleanupCard

data class CategoryVisual(
    val icon: ImageVector,
    val accent: Color,
    val container: Color
)

data class NavTabItem(
    val label: String,
    val icon: ImageVector,
    val badgeCount: Int = 0
)

/**
 * Calm atmospheric backdrop inspired by StudyBackdrop:
 * deep twilight sea-slate gradient + 3 soft radial mist auras + 2 delicate silk light ribbons.
 */
@Composable
fun CalmBackdrop(modifier: Modifier = Modifier) {
    val ext = CleanSpaceTheme.extended
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Base twilight sea-slate gradient
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to ext.bgTop,
                    0.38f to ext.bgMid,
                    1.0f to ext.bgDeep
                )
            )
        )

        // Top-left soft sage mist aura
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF56B89E).copy(alpha = 0.16f),
                    Color(0xFF2D6E64).copy(alpha = 0.05f),
                    Color.Transparent
                ),
                center = Offset(w * 0.18f, h * 0.07f),
                radius = w * 0.72f
            ),
            radius = w * 0.72f,
            center = Offset(w * 0.18f, h * 0.07f)
        )

        // Upper-right calm misty sky aura
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF66B2D1).copy(alpha = 0.13f),
                    Color(0xFF2E5E76).copy(alpha = 0.04f),
                    Color.Transparent
                ),
                center = Offset(w * 0.86f, h * 0.19f),
                radius = w * 0.62f
            ),
            radius = w * 0.62f,
            center = Offset(w * 0.86f, h * 0.19f)
        )

        // Bottom gentle seafoam aura
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF4CA998).copy(alpha = 0.11f),
                    Color(0xFF234F4E).copy(alpha = 0.03f),
                    Color.Transparent
                ),
                center = Offset(w * 0.50f, h * 0.94f),
                radius = w * 0.78f
            ),
            radius = w * 0.78f,
            center = Offset(w * 0.50f, h * 0.94f)
        )

        // Whisper-soft top silk light ribbon
        val topRibbon = Path().apply {
            moveTo(w * 0.34f, h * 0.19f)
            cubicTo(w * 0.56f, h * 0.13f, w * 0.76f, h * 0.17f, w * 1.04f, h * 0.09f)
        }
        val topBrush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                Color(0xFF7AD2BC).copy(alpha = 0.14f),
                Color(0xFF9AD2EA).copy(alpha = 0.12f),
                Color.Transparent
            )
        )
        drawPath(topRibbon, brush = topBrush, style = Stroke(width = 22.dp.toPx(), cap = StrokeCap.Round))
        drawPath(
            topRibbon,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color(0xFF9CE3CF).copy(alpha = 0.24f),
                    Color(0xFFB4E1F4).copy(alpha = 0.20f),
                    Color.Transparent
                )
            ),
            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
        )

        // Whisper-soft lower silk wave
        val bottomRibbon = Path().apply {
            moveTo(-w * 0.05f, h * 0.93f)
            cubicTo(w * 0.25f, h * 0.86f, w * 0.62f, h * 0.95f, w * 1.06f, h * 0.83f)
        }
        drawPath(
            bottomRibbon,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color(0xFF69C3B0).copy(alpha = 0.11f),
                    Color(0xFF8CCAE2).copy(alpha = 0.10f),
                    Color.Transparent
                )
            ),
            style = Stroke(width = 24.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun calmTopAppBarColors(): TopAppBarColors = TopAppBarDefaults.topAppBarColors(
    containerColor = Color.Transparent,
    scrolledContainerColor = CleanSpaceTheme.extended.bgTop.copy(alpha = 0.92f),
    titleContentColor = MaterialTheme.colorScheme.onBackground,
    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
    actionIconContentColor = MaterialTheme.colorScheme.onBackground
)

@Composable
fun calmFilterChipColors(): SelectableChipColors {
    val ext = CleanSpaceTheme.extended
    return FilterChipDefaults.filterChipColors(
        containerColor = ext.panelMid.copy(alpha = 0.78f),
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContainerColor = ext.successContainer,
        selectedLabelColor = ext.success,
        selectedLeadingIconColor = ext.success
    )
}

@Composable
fun calmFilterChipBorder(selected: Boolean): BorderStroke {
    val ext = CleanSpaceTheme.extended
    return FilterChipDefaults.filterChipBorder(
        enabled = true,
        selected = selected,
        borderColor = ext.glassBorder,
        selectedBorderColor = ext.success.copy(alpha = 0.55f),
        borderWidth = 1.dp,
        selectedBorderWidth = 1.dp
    )
}

@Composable
fun LuminousPanel(
    modifier: Modifier = Modifier,
    cornerRadiusDp: Int = 26,
    borderColor: Color = CleanSpaceTheme.extended.glassBorderBright,
    content: @Composable () -> Unit
) {
    val ext = CleanSpaceTheme.extended
    val shape = RoundedCornerShape(cornerRadiusDp.dp)
    Box(
        modifier = modifier
            .shadow(elevation = 10.dp, shape = shape, ambientColor = Color(0xFF040A0C), spotColor = Color(0xFF040A0C))
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(ext.panelTop, ext.panelMid, ext.panelBottom),
                    start = Offset(0f, 0f),
                    end = Offset(800f, 900f)
                )
            )
            .border(1.dp, borderColor, shape)
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            content()
        }
    }
}

@Composable
fun GradientActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    showTrailingArrow: Boolean = true
) {
    val ext = CleanSpaceTheme.extended
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.97f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.7f),
        label = "ctaPressScale"
    )
    val shape = RoundedCornerShape(18.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (enabled) 8.dp else 0.dp,
                shape = shape,
                ambientColor = Color(0xFF071A19),
                spotColor = Color(0xFF071A19)
            )
            .clip(shape)
            .background(
                if (enabled) {
                    Brush.horizontalGradient(
                        colors = listOf(ext.actionStart, ext.actionMid, ext.actionEnd)
                    )
                } else {
                    Brush.horizontalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    )
                }
            )
            .border(
                width = 1.dp,
                color = if (enabled) Color.White.copy(alpha = 0.22f) else ext.glassBorder,
                shape = shape
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
    ) {
        if (enabled) {
            // Soft glossy top sheen
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.20f),
                            0.52f to Color.Transparent
                        )
                    )
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (enabled) Color(0xFFF3FCFA) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontSize = 15.sp,
                color = if (enabled) Color(0xFFF3FCFA) else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (showTrailingArrow && enabled) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = Color(0xFFF3FCFA),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Circular storage gauge inspired by language-app's SessionRing.
 */
@Composable
fun StorageRing(
    usedFraction: Float,
    reclaimableFraction: Float,
    centerValue: String,
    centerCaption: String,
    modifier: Modifier = Modifier,
    sizeDp: Int = 82
) {
    val ext = CleanSpaceTheme.extended
    val animUsed by animateFloatAsState(
        targetValue = usedFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "storageRingUsed"
    )
    val ringColor = when {
        usedFraction > 0.90f -> ext.danger
        usedFraction > 0.78f -> ext.warning
        else -> ext.blue
    }

    Box(
        modifier = modifier.size(sizeDp.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 7.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)

            // Soft inner backdrop
            drawCircle(
                color = Color(0xFF0E1C21).copy(alpha = 0.65f),
                radius = (size.minDimension / 2f) - stroke
            )

            // Track
            drawArc(
                color = Color(0xFF28424A),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )

            // Used arc
            if (animUsed > 0.01f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * animUsed,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }

            // Reclaimable sage highlight segment at end of used arc
            val recSweep = (360f * reclaimableFraction.coerceIn(0f, animUsed)).coerceAtLeast(
                if (reclaimableFraction > 0.005f) 10f else 0f
            )
            if (recSweep > 0f) {
                drawArc(
                    color = ext.success,
                    startAngle = -90f + (360f * animUsed) - recSweep,
                    sweepAngle = recSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerValue,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = centerCaption,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun FrostedIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val ext = CleanSpaceTheme.extended
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = ext.glassSurface,
        border = BorderStroke(1.dp, ext.glassBorder),
        modifier = modifier.size(42.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Floating frosted sea-glass pill tab bar inspired by language-app's TabGlass.
 */
@Composable
fun FloatingGlassNavBar(
    items: List<NavTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = CleanSpaceTheme.extended
    val shape = RoundedCornerShape(28.dp)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .height(66.dp)
            .shadow(
                elevation = 14.dp,
                shape = shape,
                ambientColor = Color(0xFF030A0C),
                spotColor = Color(0xFF030A0C)
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xF51F373E),
                        Color(0xF5132429),
                        Color(0xF51A2F36)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(700f, 220f)
                )
            )
            .border(1.dp, ext.glassBorderBright, shape)
            // Consume stray pointer taps on the floating bar so they never leak to cards underneath
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        val tabWidth = maxWidth / items.size.coerceAtLeast(1)
        val indicatorOffset by animateDpAsState(
            targetValue = tabWidth * selectedIndex.coerceIn(0, items.lastIndex.coerceAtLeast(0)),
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            label = "navTabSlide"
        )

        // Sliding calm sage radial glow + luminous bottom pill indicator
        if (selectedIndex in items.indices) {
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(tabWidth)
                    .fillMaxHeight(),
                contentAlignment = Alignment.BottomCenter
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ext.success.copy(alpha = 0.28f),
                                ext.teal.copy(alpha = 0.10f),
                                Color.Transparent
                            ),
                            center = Offset(size.width / 2f, size.height * 0.72f),
                            radius = size.width * 0.56f
                        ),
                        radius = size.width * 0.56f,
                        center = Offset(size.width / 2f, size.height * 0.72f)
                    )
                }
                Box(
                    modifier = Modifier
                        .padding(bottom = 3.dp)
                        .width(30.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(ext.success)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val haptic = LocalHapticFeedback.current
            items.forEachIndexed { index, item ->
                val isSelected = index == selectedIndex
                val tint = if (isSelected) Color(0xFFF3FCFA) else Color(0xFFA8C1C3)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(index)
                            }
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (item.badgeCount > 0) {
                        BadgedBox(
                            badge = {
                                Badge(
                                    containerColor = Color(0xFFB3535F),
                                    contentColor = Color(0xFFFFF5F6)
                                ) {
                                    Text("${item.badgeCount}")
                                }
                            }
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label,
                                tint = tint,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                    } else {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = tint,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = tint,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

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
    containerColor: Color = CleanSpaceTheme.extended.glassSurface,
    borderColor: Color = CleanSpaceTheme.extended.cardBorder,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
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
    sizeDp: Int = 46
) {
    val visual = categoryVisualFor(card)
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(visual.container)
            .border(1.dp, visual.accent.copy(alpha = 0.25f), RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = visual.icon,
            contentDescription = null,
            tint = visual.accent,
            modifier = Modifier.size((sizeDp * 0.50f).dp)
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
        border = BorderStroke(1.dp, fg.copy(alpha = 0.3f))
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
        borderColor = ext.success.copy(alpha = 0.35f)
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
                    trackColor = Color(0xFF213C37),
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
                    trackColor = Color(0xFF213C37),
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
                .background(ext.panelTop)
                .border(1.dp, ext.glassBorderBright, CircleShape),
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
        "mp3", "m4a", "wav", "ogg", "flac", "aac" -> Triple(Icons.Outlined.AudioFile, extColors.purple, extColors.purpleContainer)
        "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub" ->
            Triple(Icons.Outlined.Description, extColors.blue, extColors.blueContainer)
        else -> Triple(Icons.Outlined.InsertDriveFile, extColors.slate, extColors.slateContainer)
    }
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(container)
            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(14.dp)),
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
        containerColor = ext.panelTop.copy(alpha = 0.9f),
        borderColor = ext.success.copy(alpha = 0.4f),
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
    completedCount: Int,
    totalReductionText: String,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = CleanSpaceTheme.extended
    val isActive = activeName != null || queuedCount > 0

    CleanCard(
        containerColor = if (isActive) ext.purpleContainer.copy(alpha = 0.78f) else ext.successContainer.copy(alpha = 0.55f),
        borderColor = if (isActive) ext.purple.copy(alpha = 0.45f) else ext.success.copy(alpha = 0.35f),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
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
                        .background(if (isActive) ext.purpleContainer else ext.successContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Compress,
                        contentDescription = null,
                        tint = if (isActive) ext.purple else ext.success,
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
                            "$completedCount video${if (completedCount == 1) "" else "s"} compressed · $totalReductionText smaller"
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
                                append("Tap to inspect & play compressed videos")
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
                    containerColor = if (isActive) ext.purpleContainer else ext.successContainer,
                    contentColor = if (isActive) ext.purple else ext.success
                )
            }
            if (activeName != null) {
                LinearProgressIndicator(
                    progress = { activeProgress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = ext.purple,
                    trackColor = Color(0xFF282D47),
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}
