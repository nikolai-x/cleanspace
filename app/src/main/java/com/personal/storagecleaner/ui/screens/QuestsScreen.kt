package com.personal.storagecleaner.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VideoSettings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.domain.phase3.BurstGroup
import com.personal.storagecleaner.domain.phase3.QuestDetailAnalysis
import com.personal.storagecleaner.domain.phase3.SpaceSortedQuest
import com.personal.storagecleaner.domain.phase3.TimelineSortOrder
import com.personal.storagecleaner.ui.Formatters
import com.personal.storagecleaner.ui.components.FullScreenPhotoPreviewDialog
import com.personal.storagecleaner.ui.components.MediaThumbnail
import com.personal.storagecleaner.ui.components.SyncedZoomBurstCompareDialog
import com.personal.storagecleaner.ui.components.VideoKeyframeStripRow
import com.personal.storagecleaner.ui.theme.CleanSpaceColors

/**
 * Tab 3 — Your Timeline (Linear × Nothing OS × Apple Photos):
 * Clean editorial header, "X / Y months reviewed" progress bar, year-grouped media-first
 * month rows with real cover photos, and the 7-step cleanup session inside each month.
 */
@UnstableApi
@Composable
fun QuestsScreen(
    quests: List<SpaceSortedQuest>,
    completedMonthsCount: Int,
    recoveredSoFarBytes: Long,
    sortOrder: TimelineSortOrder,
    openedQuest: SpaceSortedQuest?,
    questAnalysis: QuestDetailAnalysis?,
    isAnalyzingQuest: Boolean,
    stagedKeys: Set<String>,
    onSelectSortOrder: (TimelineSortOrder) -> Unit,
    onOpenQuest: (SpaceSortedQuest) -> Unit,
    onCloseQuest: () -> Unit,
    onToggleStage: (String) -> Unit,
    onStageFiles: (List<String>) -> Unit,
    onMarkKept: (List<String>) -> Unit,
    onProtectForever: (String) -> Unit,
    onArchiveReceiptForTaxes: (String) -> Unit,
    onJumpToVideoShrinker: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var activeBurstCompare by remember { mutableStateOf<BurstGroup?>(null) }
    var previewFile by remember { mutableStateOf<FileRecordEntity?>(null) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    if (openedQuest == null) {
        val totalMonths = quests.size.coerceAtLeast(1)
        val overallPct = ((completedMonthsCount * 100) / totalMonths).coerceIn(0, 100)
        val groupedByYear = remember(quests) { quests.groupBy { it.year } }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(CleanSpaceColors.ObsidianBg),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Editorial Title + Progress Bar
            item(key = "timeline_header") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Your timeline",
                        style = MaterialTheme.typography.displaySmall,
                        color = CleanSpaceColors.TextPrimary
                    )
                    Text(
                        text = "Make space, month by month.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CleanSpaceColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "$completedMonthsCount / ${quests.size}",
                                fontSize = 28.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CleanSpaceColors.Mint
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "months reviewed",
                                style = MaterialTheme.typography.bodyMedium,
                                color = CleanSpaceColors.TextSecondary,
                                modifier = Modifier.padding(bottom = 3.dp)
                            )
                        }
                        Text(
                            text = "$overallPct%",
                            style = MaterialTheme.typography.titleMedium,
                            color = CleanSpaceColors.Mint
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { overallPct / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(99.dp)),
                        color = CleanSpaceColors.Mint,
                        trackColor = CleanSpaceColors.BarTrack
                    )
                    if (recoveredSoFarBytes > 0L) {
                        Text(
                            text = "${Formatters.formatBytes(recoveredSoFarBytes)} freed so far",
                            style = MaterialTheme.typography.bodySmall,
                            color = CleanSpaceColors.TextSecondary
                        )
                    }
                }
            }

            // Year-grouped Media-First Month Rows (with Sort dropdown on first year row)
            groupedByYear.entries.forEachIndexed { yearIdx, (year, yearQuests) ->
                item(key = "year_hdr_$year") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = year.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            color = CleanSpaceColors.TextPrimary
                        )
                        if (yearIdx == 0) {
                            Box {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { sortMenuExpanded = true }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = sortOrder.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CleanSpaceColors.TextSecondary
                                    )
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Sort",
                                        tint = CleanSpaceColors.TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = sortMenuExpanded,
                                    onDismissRequest = { sortMenuExpanded = false }
                                ) {
                                    TimelineSortOrder.entries.forEach { order ->
                                        DropdownMenuItem(
                                            text = { Text(order.label) },
                                            onClick = {
                                                sortMenuExpanded = false
                                                onSelectSortOrder(order)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                items(yearQuests, key = { it.questId }) { quest ->
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenQuest(quest)
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Apple Photos-inspired square rounded cover thumbnail
                            MediaThumbnail(
                                path = quest.coverImagePath,
                                mimeType = "image/jpeg",
                                size = 82.dp,
                                cornerRadius = 16.dp
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (quest.isQuarterMerged) "${quest.shortTitle} (Quarter)" else quest.shortTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = CleanSpaceColors.TextPrimary
                                )
                                when {
                                    quest.isCompleted -> {
                                        Text(
                                            text = "All candidates reviewed",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CleanSpaceColors.TextSecondary
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = CleanSpaceColors.Mint,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Completed",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = CleanSpaceColors.Mint,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                    quest.reviewedPercent > 0 -> {
                                        Text(
                                            text = "${quest.reviewedPercent}% reviewed",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CleanSpaceColors.TextSecondary
                                        )
                                        LinearProgressIndicator(
                                            progress = { quest.reviewedPercent / 100f },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(99.dp)),
                                            color = CleanSpaceColors.Mint,
                                            trackColor = CleanSpaceColors.BarTrack
                                        )
                                        Text(
                                            text = buildAnnotatedString {
                                                withStyle(SpanStyle(color = CleanSpaceColors.Mint, fontWeight = FontWeight.SemiBold)) {
                                                    append(Formatters.formatBytes(quest.estimatedReclaimableBytes))
                                                }
                                                withStyle(SpanStyle(color = CleanSpaceColors.TextSecondary)) {
                                                    append(" remaining")
                                                }
                                            },
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    else -> {
                                        Text(
                                            text = "${quest.totalFileCount} photos & videos",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CleanSpaceColors.TextSecondary
                                        )
                                        Text(
                                            text = buildAnnotatedString {
                                                withStyle(SpanStyle(color = CleanSpaceColors.Mint, fontWeight = FontWeight.SemiBold)) {
                                                    append(Formatters.formatBytes(quest.estimatedReclaimableBytes))
                                                }
                                                withStyle(SpanStyle(color = CleanSpaceColors.TextSecondary)) {
                                                    append(" potential savings")
                                                }
                                            },
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }

                            if (!quest.isCompleted) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = CleanSpaceColors.TextSecondary
                                )
                            }
                        }
                        HorizontalDivider(color = CleanSpaceColors.Hairline)
                    }
                }
            }
        }
        return
    }

    // Opened Month: 7-Step Structured Cleanup Session
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CleanSpaceColors.ObsidianBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onCloseQuest) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(openedQuest.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${openedQuest.files.size} remaining • ${openedQuest.statusLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = CleanSpaceColors.TextSecondary
                )
            }
            if (openedQuest.files.isNotEmpty()) {
                TextButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onMarkKept(openedQuest.files.map { it.fileKey })
                        onCloseQuest()
                    }
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Keep Rest")
                }
            }
        }

        if (isAnalyzingQuest || questAnalysis == null) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = CleanSpaceColors.Mint,
                trackColor = CleanSpaceColors.BarTrack
            )
            Text(
                text = "Preparing 7-step session…",
                style = MaterialTheme.typography.bodyMedium,
                color = CleanSpaceColors.TextSecondary,
                modifier = Modifier.padding(20.dp)
            )
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // STEP 1: Exact duplicates (cross-month)
            item(key = "m_step1") {
                QuestStepHeader(
                    "1 · Exact duplicates (${questAnalysis.exactDuplicates.size})",
                    "Cross-month SHA-256 verified • Every copy names its surviving counterpart"
                )
            }
            items(questAnalysis.exactDuplicates, key = { "m_dup_${it.sha256}" }) { group ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CleanSpaceColors.SurfaceCard)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MediaThumbnail(
                            path = group.keeper.absolutePath,
                            mimeType = group.keeper.mimeType,
                            onClick = { previewFile = group.keeper }
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Preserved by: ${group.keeper.displayName}",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            OutlinedButton(
                                onClick = { onStageFiles(group.duplicates.map { it.fileKey }) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Stage ${group.duplicates.size} Copy(s) • ${Formatters.formatBytes(group.reclaimableBytes)}")
                            }
                        }
                    }
                }
            }

            // STEP 2: Oversized videos to compress
            item(key = "m_step2") {
                QuestStepHeader(
                    "2 · Oversized videos (${questAnalysis.oversizedVideos.size})",
                    "Keep the memory, shrink 4K → 1080p HEVC"
                )
            }
            if (questAnalysis.oversizedVideos.isNotEmpty()) {
                item(key = "m_step2_btn") {
                    OutlinedButton(onClick = onJumpToVideoShrinker, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.VideoSettings, contentDescription = null)
                        val saveBytes = questAnalysis.oversizedVideos.sumOf { it.projectedSavingsBytes }
                        Text("  Shrink ${questAnalysis.oversizedVideos.size} Videos (Est. ${Formatters.formatBytes(saveBytes)})")
                    }
                }
            }

            // STEP 3: Accidental photos & recordings
            val totalAcc = questAnalysis.instantJunk.size + questAnalysis.accidentalVideos.size
            item(key = "m_step3") {
                QuestStepHeader(
                    "3 · Accidental photos & recordings ($totalAcc)",
                    "Pitch-black pocket shots, blank frames, blur, and dark/micro video clips"
                )
            }
            items(questAnalysis.instantJunk, key = { "m_junk_${it.file.fileKey}" }) { item ->
                MonthMediaRow(
                    file = item.file,
                    subtitle = "${item.reasonLabel} • ${Formatters.formatBytes(item.file.sizeBytes)}",
                    isStaged = item.file.fileKey in stagedKeys,
                    onPreview = { previewFile = item.file },
                    onToggleStage = { onToggleStage(item.file.fileKey) },
                    onKeep = { onMarkKept(listOf(item.file.fileKey)) },
                    onProtectForever = { onProtectForever(item.file.fileKey) }
                )
            }
            items(questAnalysis.accidentalVideos, key = { "m_accvid_${it.file.fileKey}" }) { item ->
                MonthMediaRow(
                    file = item.file,
                    subtitle = "${item.reasonLabel} • ${Formatters.formatBytes(item.file.sizeBytes)}",
                    isStaged = item.file.fileKey in stagedKeys,
                    onPreview = { previewFile = item.file },
                    onToggleStage = { onToggleStage(item.file.fileKey) },
                    onKeep = { onMarkKept(listOf(item.file.fileKey)) },
                    onProtectForever = { onProtectForever(item.file.fileKey) }
                )
            }

            // STEP 4: Near-identical photo bursts
            item(key = "m_step4") {
                QuestStepHeader(
                    "4 · Near-identical bursts (${questAnalysis.burstGroups.size})",
                    "Best shot pinned (sharpness + open eyes) • Pinch-zoom syncs across shots"
                )
            }
            items(questAnalysis.burstGroups, key = { it.groupId }) { burst ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CleanSpaceColors.SurfaceCard)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MediaThumbnail(
                                path = burst.bestShot.file.absolutePath,
                                mimeType = burst.bestShot.file.mimeType,
                                onClick = { activeBurstCompare = burst }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                AssistChip(onClick = {}, label = { Text(burst.bestShot.reasonLabel) })
                                Text(
                                    text = "Save ${Formatters.formatBytes(burst.reclaimableBytes)} • ${burst.allPhotos.size} shots",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CleanSpaceColors.Mint
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { activeBurstCompare = burst },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Compare, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(" Synced Zoom")
                            }
                            Button(
                                onClick = { onStageFiles(burst.rejects.map { it.file.fileKey }) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Stage ${burst.rejects.size} Rejects")
                            }
                        }
                    }
                }
            }

            // STEP 5: Multiple takes of videos
            item(key = "m_step5") {
                QuestStepHeader(
                    "5 · Multiple takes of videos (${questAnalysis.multiTakeVideos.size})",
                    "Unchecked by default • Compare keyframe strips without watching full clips"
                )
            }
            questAnalysis.multiTakeVideos.forEach { group ->
                items(group.takes, key = { "m_mt_${it.fileKey}" }) { take ->
                    VideoKeyframeStripRow(
                        video = take,
                        isStaged = take.fileKey in stagedKeys,
                        onToggleStage = { onToggleStage(take.fileKey) },
                        onProtectForever = { onProtectForever(take.fileKey) }
                    )
                }
            }

            // STEP 6: Temporary & OCR-overlapping screenshots
            val totalTemp = questAnalysis.redundantScreenshots.size + questAnalysis.temporaryUtilities.size
            item(key = "m_step6") {
                QuestStepHeader(
                    "6 · Temporary & overlapping info ($totalTemp)",
                    "OCR protects unique info • Receipts offer Keep for Taxes"
                )
            }
            items(questAnalysis.redundantScreenshots, key = { "m_ocr_${it.redundantFile.fileKey}" }) { match ->
                MonthMediaRow(
                    file = match.redundantFile,
                    subtitle = "${match.reasonLabel} • ${Formatters.formatBytes(match.redundantFile.sizeBytes)}",
                    isStaged = match.redundantFile.fileKey in stagedKeys,
                    onPreview = { previewFile = match.redundantFile },
                    onToggleStage = { onToggleStage(match.redundantFile.fileKey) },
                    onKeep = { onMarkKept(listOf(match.redundantFile.fileKey)) },
                    onProtectForever = { onProtectForever(match.redundantFile.fileKey) }
                )
            }
            items(questAnalysis.temporaryUtilities, key = { "m_util_${it.file.fileKey}" }) { util ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CleanSpaceColors.SurfaceCard)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = util.file.fileKey in stagedKeys,
                                onCheckedChange = { onToggleStage(util.file.fileKey) }
                            )
                            MediaThumbnail(
                                path = util.file.absolutePath,
                                mimeType = util.file.mimeType,
                                size = 48.dp,
                                onClick = { previewFile = util.file }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(util.file.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${util.reasonLabel} • ${Formatters.formatBytes(util.file.sizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CleanSpaceColors.TextSecondary
                                )
                            }
                            IconButton(onClick = { onProtectForever(util.file.fileKey) }) {
                                Icon(Icons.Default.Lock, contentDescription = "Protect Forever", modifier = Modifier.size(18.dp))
                            }
                        }
                        if (util.isReceipt) {
                            OutlinedButton(
                                onClick = { onArchiveReceiptForTaxes(util.file.fileKey) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("  Archive / Keep for Taxes")
                            }
                        }
                    }
                }
            }

            // STEP 7: Similar memories requiring personal judgment (NEVER auto-selected)
            item(key = "m_step7") {
                QuestStepHeader(
                    "7 · Similar memories (${questAnalysis.similarEventGroups.size} events)",
                    "Never auto-selected • Same event coverage for manual personal judgment"
                )
            }
            items(questAnalysis.similarEventGroups, key = { it.groupId }) { event ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CleanSpaceColors.SurfaceCard)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(event.summaryLabel, style = MaterialTheme.typography.titleSmall)
                        event.photos.take(6).forEach { photo ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Checkbox(
                                    checked = photo.fileKey in stagedKeys,
                                    onCheckedChange = { onToggleStage(photo.fileKey) }
                                )
                                MediaThumbnail(
                                    path = photo.absolutePath,
                                    mimeType = photo.mimeType,
                                    size = 44.dp,
                                    onClick = { previewFile = photo }
                                )
                                Text(
                                    text = "${photo.displayName} (${Formatters.formatBytes(photo.sizeBytes)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    activeBurstCompare?.let { burst ->
        SyncedZoomBurstCompareDialog(
            burst = burst,
            stagedKeys = stagedKeys,
            onToggleStage = onToggleStage,
            onStageAllRejects = {
                onStageFiles(burst.rejects.map { it.file.fileKey })
                activeBurstCompare = null
            },
            onProtectForever = onProtectForever,
            onDismiss = { activeBurstCompare = null }
        )
    }

    previewFile?.let { file ->
        FullScreenPhotoPreviewDialog(file = file, onDismiss = { previewFile = null })
    }
}

@Composable
private fun MonthMediaRow(
    file: FileRecordEntity,
    subtitle: String,
    isStaged: Boolean,
    onPreview: () -> Unit,
    onToggleStage: () -> Unit,
    onKeep: () -> Unit,
    onProtectForever: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CleanSpaceColors.SurfaceCard)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Checkbox(checked = isStaged, onCheckedChange = { onToggleStage() })
            MediaThumbnail(
                path = file.absolutePath,
                mimeType = file.mimeType,
                size = 48.dp,
                onClick = onPreview
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(file.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = CleanSpaceColors.TextSecondary)
            }
            IconButton(onClick = onKeep) {
                Icon(Icons.Default.Check, contentDescription = "Keep", modifier = Modifier.size(18.dp), tint = CleanSpaceColors.Mint)
            }
            IconButton(onClick = onProtectForever) {
                Icon(Icons.Default.Lock, contentDescription = "Protect Forever", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun QuestStepHeader(stepTitle: String, subtitle: String) {
    Column(modifier = Modifier.padding(top = 6.dp)) {
        Text(stepTitle, style = MaterialTheme.typography.titleMedium, color = CleanSpaceColors.TextPrimary)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = CleanSpaceColors.TextSecondary)
    }
}
