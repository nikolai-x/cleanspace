package com.personal.storagecleaner.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.personal.storagecleaner.ui.CleanerUiState
import com.personal.storagecleaner.ui.Formatters
import com.personal.storagecleaner.ui.components.SegmentedStorageBar
import com.personal.storagecleaner.ui.theme.CleanSpaceColors
import java.io.File
import kotlin.math.ceil

enum class HomeOpportunityTarget {
    QUICK_WINS,
    SHRINK_VIDEOS,
    REPEATED_MOMENTS,
    TEMPORARY_CONTENT
}

/**
 * Tab 1 — Home (Linear × Nothing OS × Apple Photos):
 * Calm, spacious obsidian layout with a single media-first hero recommendation card,
 * segmented storage bar, and quiet reassurance footer.
 */
@Composable
fun HomeScreen(
    state: CleanerUiState,
    onRescan: () -> Unit,
    onOpenOpportunity: (HomeOpportunityTarget) -> Unit,
    onStartSmartCleanup: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val (heroValue, heroUnit) = Formatters.splitBytesValueAndUnit(state.totalPotentialRecoverableBytes)
    val recoverableFraction = if (state.deviceStorage.totalBytes > 0L) {
        (state.totalPotentialRecoverableBytes.toFloat() / state.deviceStorage.totalBytes.toFloat())
            .coerceIn(0f, state.deviceStorage.usedFraction)
    } else 0f

    // Pick highest-impact "Recommended Next" hero opportunity
    val recommendVideos = state.projectedVideoShrinkSavingsBytes >= state.verifiedQuickWinsBytes &&
        state.videoShrinkCandidates.isNotEmpty()
    val heroTarget = if (recommendVideos) HomeOpportunityTarget.SHRINK_VIDEOS else HomeOpportunityTarget.QUICK_WINS
    val heroBytes = if (recommendVideos) state.projectedVideoShrinkSavingsBytes else state.verifiedQuickWinsBytes
    val (recVal, recUnit) = Formatters.splitBytesValueAndUnit(heroBytes)
    val heroSubtitle = if (recommendVideos) {
        "${state.videoShrinkCandidates.size} videos you can shrink"
    } else {
        val count = state.exactDuplicates.sumOf { it.duplicates.size } + state.whatsAppSentMatches.size
        "$count verified redundant copies"
    }
    val heroCta = if (recommendVideos) "Review videos" else "Review quick wins"
    val heroEstMin = if (recommendVideos) {
        ceil(state.videoShrinkCandidates.size * 0.4).toInt().coerceAtLeast(1)
    } else 2

    val coverPath = state.videoShrinkCandidates.firstOrNull()?.file?.absolutePath
        ?: state.quests.firstOrNull()?.coverImagePath

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CleanSpaceColors.ObsidianBg),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // 1. Hero Storage Number + Segmented Bar
        item(key = "hero_storage") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Space you could recover",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CleanSpaceColors.TextSecondary
                )
                Text(
                    text = buildAnnotatedString {
                        withStyle(
                            SpanStyle(
                                color = CleanSpaceColors.Mint,
                                fontSize = 54.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-1.5).sp
                            )
                        ) {
                            append(heroValue)
                        }
                        append(" ")
                        withStyle(
                            SpanStyle(
                                color = CleanSpaceColors.TextPrimary,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Normal
                            )
                        ) {
                            append(heroUnit)
                        }
                    }
                )
                Text(
                    text = "More room for what matters.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CleanSpaceColors.TextSecondary
                )

                Spacer(modifier = Modifier.height(10.dp))

                if (state.isScanning) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(99.dp)),
                        color = CleanSpaceColors.Mint,
                        trackColor = CleanSpaceColors.BarTrack
                    )
                } else {
                    SegmentedStorageBar(
                        usedFraction = state.deviceStorage.usedFraction,
                        recoverableFraction = recoverableFraction
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${Formatters.formatBytes(state.deviceStorage.usedBytes)} used",
                        style = MaterialTheme.typography.bodySmall,
                        color = CleanSpaceColors.TextSecondary
                    )
                    Text(
                        text = "${Formatters.formatBytes(state.deviceStorage.totalBytes)} total",
                        style = MaterialTheme.typography.bodySmall,
                        color = CleanSpaceColors.TextSecondary
                    )
                }
            }
        }

        // 2. Single Focal Media-First Hero Card ("RECOMMENDED NEXT")
        item(key = "recommended_next_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(276.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(CleanSpaceColors.SurfaceCard)
                    .border(1.dp, CleanSpaceColors.Hairline, RoundedCornerShape(24.dp))
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenOpportunity(heroTarget)
                    }
            ) {
                // Full-bleed gallery photo/video backdrop on the right
                if (!coverPath.isNullOrBlank()) {
                    AsyncImage(
                        model = File(coverPath),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(0.68f)
                            .align(Alignment.CenterEnd)
                    )
                }

                // Smooth obsidian-to-transparent horizontal scrim so text is razor sharp
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                0.0f to CleanSpaceColors.SurfaceCard,
                                0.44f to CleanSpaceColors.SurfaceCard.copy(alpha = 0.94f),
                                0.72f to CleanSpaceColors.SurfaceCard.copy(alpha = 0.35f),
                                1.0f to Color.Transparent
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(22.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "RECOMMENDED NEXT",
                            style = MaterialTheme.typography.labelMedium,
                            color = CleanSpaceColors.Mint
                        )
                        Text(
                            text = "Make space\nfor more",
                            style = MaterialTheme.typography.headlineLarge,
                            color = CleanSpaceColors.TextPrimary,
                            lineHeight = 36.sp
                        )
                        Text(
                            text = heroSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CleanSpaceColors.TextSecondary
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(
                                    SpanStyle(
                                        color = CleanSpaceColors.Mint,
                                        fontSize = 36.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = (-0.8).sp
                                    )
                                ) {
                                    append(recVal)
                                }
                                append(" ")
                                withStyle(
                                    SpanStyle(
                                        color = CleanSpaceColors.TextPrimary,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Normal
                                    )
                                ) {
                                    append(recUnit)
                                }
                            }
                        )

                        Button(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenOpportunity(heroTarget)
                            },
                            shape = RoundedCornerShape(99.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CleanSpaceColors.Mint,
                                contentColor = CleanSpaceColors.OnMint
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                        ) {
                            Text(heroCta, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        Text(
                            text = "About $heroEstMin minute${if (heroEstMin == 1) "" else "s"} to review",
                            style = MaterialTheme.typography.bodySmall,
                            color = CleanSpaceColors.TextSecondary
                        )
                    }
                }
            }
        }

        // 3. Quiet Secondary Accounting Strip (In Trash / Actually Freed / Rescan)
        item(key = "quiet_accounting") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CleanSpaceColors.SurfaceCard)
                    .border(1.dp, CleanSpaceColors.Hairline, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                QuietMetric("In Trash", Formatters.formatBytes(state.totalTrashBytes))
                QuietMetric("Actually Freed", Formatters.formatBytes(state.settings.actuallyFreedBytes))
                Text(
                    text = if (state.isScanning) "Scanning…" else "Rescan",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = CleanSpaceColors.Mint,
                    modifier = Modifier.clickable(enabled = !state.isScanning) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRescan()
                    }
                )
            }
        }

        // 4. Quiet Trust Reassurance Line
        item(key = "trust_footer") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.VerifiedUser,
                    contentDescription = null,
                    tint = CleanSpaceColors.Mint,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Nothing removed without your approval.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CleanSpaceColors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun QuietMetric(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = CleanSpaceColors.TextSecondary)
        Text(value, style = MaterialTheme.typography.titleSmall, color = CleanSpaceColors.TextPrimary)
    }
}
