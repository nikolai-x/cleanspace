package com.personal.storagecleaner.ui

import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.personal.storagecleaner.AppContainer
import com.personal.storagecleaner.data.db.CrossAlbumExemptionEntity
import com.personal.storagecleaner.data.db.FileCategory
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.data.db.ProtectedPathEntity
import com.personal.storagecleaner.data.db.ReviewedState
import com.personal.storagecleaner.data.db.TrashedHoldingEntity
import com.personal.storagecleaner.data.scanner.DeviceStorageInspector
import com.personal.storagecleaner.data.scanner.DeviceStorageStats
import com.personal.storagecleaner.data.scanner.FastScanSummary
import com.personal.storagecleaner.data.settings.CleanerSettings
import com.personal.storagecleaner.data.trash.MediaStoreTrashedItem
import com.personal.storagecleaner.domain.DuplicateGroup
import com.personal.storagecleaner.domain.PersonalPreferenceLearner
import com.personal.storagecleaner.domain.PriorityRanker
import com.personal.storagecleaner.domain.WhatsAppSentMatch
import com.personal.storagecleaner.domain.phase3.QuestDetailAnalysis
import com.personal.storagecleaner.domain.phase3.QuestGrouper
import com.personal.storagecleaner.domain.phase3.SmartBucket
import com.personal.storagecleaner.domain.phase3.SmartCleanupItem
import com.personal.storagecleaner.domain.phase3.SpaceSortedQuest
import com.personal.storagecleaner.domain.phase3.TimelineSortOrder
import com.personal.storagecleaner.video.VideoProjectionCalculator
import com.personal.storagecleaner.video.VideoShrinkCandidate
import com.personal.storagecleaner.video.VideoShrinkForegroundService
import com.personal.storagecleaner.video.VideoShrinkJobState
import com.personal.storagecleaner.video.VideoShrinkProgressBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PendingMediaStoreAction {
    MOVE_TO_TRASH,
    RESTORE_FROM_TRASH,
    PERMANENT_DELETE
}

data class PendingMediaStoreRequest(
    val intentSender: IntentSender,
    val action: PendingMediaStoreAction,
    val fileKeys: List<String> = emptyList(),
    val permanentDeleteBytes: Long = 0L
)

data class CleanerUiState(
    val isScanning: Boolean = false,
    val scanSummary: FastScanSummary? = null,
    val deviceStorage: DeviceStorageStats = DeviceStorageStats(),
    val exactDuplicates: List<DuplicateGroup> = emptyList(),
    val crossAlbumCopies: List<DuplicateGroup> = emptyList(),
    val whatsAppSentMatches: List<WhatsAppSentMatch> = emptyList(),
    val s23SmartItems: List<SmartCleanupItem> = emptyList(),
    val largeVideos: List<FileRecordEntity> = emptyList(),
    val videoShrinkCandidates: List<VideoShrinkCandidate> = emptyList(),
    val videoShrinkJobState: VideoShrinkJobState = VideoShrinkJobState.Idle,
    val timelineSortOrder: TimelineSortOrder = TimelineSortOrder.HIGHEST_IMPACT,
    val quests: List<SpaceSortedQuest> = emptyList(),
    val openedQuest: SpaceSortedQuest? = null,
    val openedQuestAnalysis: QuestDetailAnalysis? = null,
    val isAnalyzingQuest: Boolean = false,
    val oldScreenshots: List<FileRecordEntity> = emptyList(),
    val downloads: List<FileRecordEntity> = emptyList(),
    val stagedFiles: List<FileRecordEntity> = emptyList(),
    val mediaStoreTrash: List<MediaStoreTrashedItem> = emptyList(),
    val holdingTrash: List<TrashedHoldingEntity> = emptyList(),
    val settings: CleanerSettings = CleanerSettings(),
    val protectedPaths: List<ProtectedPathEntity> = emptyList(),
    val pendingMediaStoreRequest: PendingMediaStoreRequest? = null,
    val snackbarMessage: String? = null
) {
    val stagedFileKeys: Set<String>
        get() = stagedFiles.mapTo(HashSet()) { it.fileKey }

    val stagedTotalBytes: Long
        get() = stagedFiles.sumOf { it.sizeBytes }

    val mediaStoreTrashBytes: Long
        get() = mediaStoreTrash.sumOf { it.sizeBytes }

    val holdingTrashBytes: Long
        get() = holdingTrash.sumOf { it.sizeBytes }

    val totalTrashBytes: Long
        get() = mediaStoreTrashBytes + holdingTrashBytes

    val completedMonthsCount: Int
        get() = quests.count { it.isCompleted }

    val verifiedQuickWinsBytes: Long
        get() = exactDuplicates.sumOf { it.reclaimableBytes } +
            whatsAppSentMatches.sumOf { it.sentFile.sizeBytes } +
            s23SmartItems.filter { it.preSelected }.sumOf { it.file.sizeBytes }

    val projectedVideoShrinkSavingsBytes: Long
        get() = videoShrinkCandidates.sumOf { it.projectedSavingsBytes }

    val repeatedMomentsBytes: Long
        get() = crossAlbumCopies.sumOf { it.reclaimableBytes } +
            s23SmartItems.filter {
                it.bucket == SmartBucket.RESIZED_PHOTO_COPY || it.bucket == SmartBucket.RAW_DNG_PAIR
            }.sumOf { it.file.sizeBytes }

    val temporaryContentBytes: Long
        get() = s23SmartItems.filter {
            it.bucket == SmartBucket.SCREEN_RECORDING ||
                it.bucket == SmartBucket.MESSAGING_CLUTTER ||
                (it.bucket == SmartBucket.OBSOLETE_DOWNLOAD && !it.preSelected)
        }.sumOf { it.file.sizeBytes } + oldScreenshots.sumOf { it.sizeBytes }

    val totalPotentialRecoverableBytes: Long
        get() = verifiedQuickWinsBytes +
            projectedVideoShrinkSavingsBytes +
            repeatedMomentsBytes +
            temporaryContentBytes
}

@UnstableApi
class CleanerViewModel(private val container: AppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(CleanerUiState())
    val uiState: StateFlow<CleanerUiState> = _uiState.asStateFlow()

    private val fileRecordDao = container.database.fileRecordDao()
    private val exemptionDao = container.database.crossAlbumExemptionDao()
    private val protectedPathDao = container.database.protectedPathDao()

    init {
        observeDatabaseAndServiceState()
    }

    private fun observeDatabaseAndServiceState() {
        viewModelScope.launch {
            combine(
                fileRecordDao.observeStagedFiles(),
                container.trashRestoreRepository.holdingTrashFlow,
                container.settingsRepository.settingsFlow,
                protectedPathDao.observeAll(),
                VideoShrinkProgressBus.state
            ) { staged, holding, settings, protectedPaths, videoJob ->
                Penta(staged, holding, settings, protectedPaths, videoJob)
            }.collect { (staged, holding, settings, protectedPaths, videoJob) ->
                _uiState.update { state ->
                    state.copy(
                        stagedFiles = staged,
                        holdingTrash = holding,
                        settings = settings,
                        protectedPaths = protectedPaths,
                        videoShrinkJobState = videoJob
                    )
                }
            }
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun selectTimelineSortOrder(order: TimelineSortOrder) {
        _uiState.update { state ->
            state.copy(
                timelineSortOrder = order,
                quests = QuestGrouper.sortQuests(state.quests, order)
            )
        }
    }

    fun runFastScanAndAnalyze() {
        if (_uiState.value.isScanning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true) }
            try {
                val settings = _uiState.value.settings
                val summary = container.fastMetadataScanner.runFastMetadataScan(
                    recentProtectionHours = settings.recentProtectionHours
                )
                recomputeAnalysis(summary)
                refreshMediaStoreTrash()
                com.personal.storagecleaner.work.GalleryIndexingWorker.scheduleChargingIndex(
                    container.application
                )
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(snackbarMessage = "Scan error: ${e.message ?: "Unknown error"}")
                }
            } finally {
                _uiState.update { it.copy(isScanning = false) }
            }
        }
    }

    private suspend fun recomputeAnalysis(summary: FastScanSummary? = _uiState.value.scanSummary) =
        withContext(Dispatchers.IO) {
            val settings = _uiState.value.settings
            val allFiles = fileRecordDao.getAll()
            val exemptedSha256s = exemptionDao.getAll().mapTo(HashSet()) { it.sha256 }
            val prefMultipliers = container.preferenceLearner.loadMultipliers()
            val storageStats = DeviceStorageInspector.readStats()

            // 1. Exact SHA-256 Duplicates + Cross-Album Copies
            val dupResult = container.duplicateDetector.detect(
                files = allFiles,
                exemptedSha256s = exemptedSha256s,
                minSizeBytes = settings.minDuplicateSizeKb * 1024L
            )
            dupResult.newlyComputedHashes.forEach { (key, sha) ->
                fileRecordDao.updateSha256(key, sha)
            }

            // 2. WhatsApp Sent Images (confirmed DCIM/Camera matches)
            val waResult = container.whatsAppSentDetector.detect(
                files = allFiles,
                maxHammingDistance = settings.whatsAppMatchMaxHamming
            )
            waResult.newlyComputedDHashes.forEach { (key, dHash) ->
                fileRecordDao.updateDHash(key, dHash)
            }

            // 3. Broad S23 Smart Coverage (WhatsApp Sent Videos, Resized Copies, Screen Recordings, RAW/DNG, Telegram/Viber, Old APKs/Archives)
            val now = System.currentTimeMillis()
            val s23SmartItems = container.s23SmartCoverageDetector.detectAll(allFiles, now)
                .sortedByDescending { item ->
                    val mult = prefMultipliers[
                        PersonalPreferenceLearner.keyFor(item.file.category, item.file.bucketName)
                    ] ?: 1.0
                    item.file.sizeBytes * mult
                }

            // 4. Video Shrinker projections
            val activeUnreviewed = allFiles.filter {
                it.reviewedState == ReviewedState.UNSEEN || it.reviewedState == ReviewedState.STAGED
            }
            val largeVideoMinBytes = settings.largeVideoThresholdMb * 1024L * 1024L
            val largeVideos = activeUnreviewed
                .filter { it.category == FileCategory.VIDEO && it.sizeBytes >= largeVideoMinBytes }
                .sortedByDescending { it.sizeBytes }
            val shrinkCandidates = largeVideos.map { VideoProjectionCalculator.buildCandidate(it) }

            // 5. Monthly Cleanup Timeline (shared progress across Discover & Timeline)
            val quests = QuestGrouper.buildQuests(
                files = allFiles,
                sortOrder = _uiState.value.timelineSortOrder
            )

            // 6. Screenshots & Downloads ranked with personal preference multipliers
            val oldScreenshots = activeUnreviewed
                .filter { it.category == FileCategory.SCREENSHOT }
                .sortedByDescending { record ->
                    val prob = PriorityRanker.ageAdjustedDeleteProbability(
                        category = FileCategory.SCREENSHOT,
                        fileTimestampMillis = record.dateTakenMillis,
                        nowMillis = now,
                        screenshotOldAgeDays = settings.screenshotOldAgeDays
                    )
                    val mult = prefMultipliers[
                        PersonalPreferenceLearner.keyFor(record.category, record.bucketName)
                    ] ?: 1.0
                    PriorityRanker.computePriority(record.sizeBytes, prob, 1.5) * mult
                }

            val downloads = activeUnreviewed
                .filter { it.category == FileCategory.DOWNLOAD }
                .sortedByDescending { it.sizeBytes }

            _uiState.update { state ->
                state.copy(
                    scanSummary = summary,
                    deviceStorage = storageStats,
                    exactDuplicates = dupResult.exactDuplicates,
                    crossAlbumCopies = dupResult.crossAlbumCopies,
                    whatsAppSentMatches = waResult.confirmedMatches,
                    s23SmartItems = s23SmartItems,
                    largeVideos = largeVideos,
                    videoShrinkCandidates = shrinkCandidates,
                    quests = quests,
                    oldScreenshots = oldScreenshots,
                    downloads = downloads
                )
            }
        }

    // --- Video Shrinker Controls ---

    fun startVideoShrink(fileKey: String, toneMapHdrToSdr: Boolean) {
        VideoShrinkForegroundService.startShrink(
            context = container.application,
            fileKey = fileKey,
            toneMapHdrToSdr = toneMapHdrToSdr
        )
    }

    fun cancelVideoShrink() {
        VideoShrinkForegroundService.cancelShrink(container.application)
    }

    fun dismissVideoShrinkResult() {
        VideoShrinkProgressBus.reset()
    }

    // --- Monthly Cleanup Timeline: 7-Step Structured Session ---

    fun openQuest(quest: SpaceSortedQuest) {
        _uiState.update {
            it.copy(
                openedQuest = quest,
                openedQuestAnalysis = null,
                isAnalyzingQuest = true
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val monthKeys = quest.files.mapTo(HashSet()) { it.fileKey }
            val photos = quest.files.filter { it.category == FileCategory.PHOTO }
            val videos = quest.files.filter { it.category == FileCategory.VIDEO }
            val screenshots = quest.files.filter { it.category == FileCategory.SCREENSHOT }

            // Step 1: Exact duplicates (cross-month intelligence from gallery-wide duplicate list)
            val monthDuplicates = _uiState.value.exactDuplicates.filter { group ->
                group.duplicates.any { it.fileKey in monthKeys }
            }

            // Step 2: Oversized videos suitable for compression
            val largeVideoMinBytes = _uiState.value.settings.largeVideoThresholdMb * 1024L * 1024L
            val monthOversizedVideos = videos
                .filter { it.sizeBytes >= largeVideoMinBytes }
                .map { VideoProjectionCalculator.buildCandidate(it) }

            // Step 3: Accidental photos & accidental recordings
            val instantJunk = (photos + screenshots)
                .mapNotNull { container.instantJunkDetector.evaluate(it) }
                .sortedByDescending { it.file.sizeBytes }
            val accidentalVideos = videos
                .mapNotNull { container.accidentalVideoDetector.evaluate(it) }
                .sortedByDescending { it.file.sizeBytes }

            val junkKeys = instantJunk.mapTo(HashSet()) { it.file.fileKey }
            val accVideoKeys = accidentalVideos.mapTo(HashSet()) { it.file.fileKey }

            // Step 4: Near-identical photo bursts
            val burstGroups = container.burstGroupDetector.detectBursts(
                photos.filter { it.fileKey !in junkKeys }
            )
            val burstKeys = burstGroups.flatMap { it.allPhotos }.mapTo(HashSet()) { it.file.fileKey }

            // Step 5: Multiple takes of videos
            val multiTakeVideos = container.multiTakeVideoDetector.detect(
                videos.filter { it.fileKey !in accVideoKeys }
            )

            // Step 6: OCR-overlapping screenshots + temporary/obsolete utility
            val activeScreenshots = screenshots.filter { it.fileKey !in junkKeys }
            val redundantScreenshots = container.ocrScreenshotComparator.findRedundantScreenshots(activeScreenshots)
            val redundantShotKeys = redundantScreenshots.mapTo(HashSet()) { it.redundantFile.fileKey }

            val now = System.currentTimeMillis()
            val screenshotAge = _uiState.value.settings.screenshotOldAgeDays
            val utilities = activeScreenshots
                .filter { it.fileKey !in redundantShotKeys }
                .mapNotNull { shot ->
                    container.temporaryUtilityDetector.classify(
                        file = shot,
                        nowMillis = now,
                        screenshotOldAgeDays = screenshotAge
                    )
                }
                .sortedByDescending { it.deleteProbability }

            // Step 7: Similar memories requiring personal judgment (NEVER auto-selected)
            val similarEvents = container.s23SmartCoverageDetector.detectSimilarEventClusters(
                photos.filter { it.fileKey !in junkKeys && it.fileKey !in burstKeys }
            )

            val analysis = QuestDetailAnalysis(
                questId = quest.questId,
                exactDuplicates = monthDuplicates,
                oversizedVideos = monthOversizedVideos,
                instantJunk = instantJunk,
                accidentalVideos = accidentalVideos,
                burstGroups = burstGroups,
                multiTakeVideos = multiTakeVideos,
                redundantScreenshots = redundantScreenshots,
                temporaryUtilities = utilities,
                similarEventGroups = similarEvents
            )
            _uiState.update {
                it.copy(
                    openedQuestAnalysis = analysis,
                    isAnalyzingQuest = false
                )
            }
        }
    }

    fun closeQuest() {
        _uiState.update {
            it.copy(openedQuest = null, openedQuestAnalysis = null, isAnalyzingQuest = false)
        }
    }

    fun archiveReceiptForTaxes(fileKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            fileRecordDao.getByKey(fileKey)?.let {
                container.preferenceLearner.recordKept(it.category, it.bucketName)
            }
            fileRecordDao.updateReviewedState(listOf(fileKey), ReviewedState.PROTECTED)
            recomputeAnalysis()
            _uiState.update { it.copy(snackbarMessage = "Receipt archived / protected for taxes") }
        }
    }

    // --- Gate 1: Staging Only (Zero files modified while browsing) ---

    fun toggleStage(fileKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val currentlyStaged = fileKey in _uiState.value.stagedFileKeys
            val nextState = if (currentlyStaged) ReviewedState.UNSEEN else ReviewedState.STAGED
            fileRecordDao.updateReviewedState(listOf(fileKey), nextState)
        }
    }

    fun stageFiles(fileKeys: List<String>) {
        if (fileKeys.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            fileRecordDao.updateReviewedState(fileKeys, ReviewedState.STAGED)
        }
    }

    fun unstageFiles(fileKeys: List<String>) {
        if (fileKeys.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            fileRecordDao.updateReviewedState(fileKeys, ReviewedState.UNSEEN)
        }
    }

    fun clearStagingCart() {
        val keys = _uiState.value.stagedFiles.map { it.fileKey }
        unstageFiles(keys)
    }

    fun stageAllVerifiedQuickWins() {
        val state = _uiState.value
        val keys = buildList {
            state.exactDuplicates
                .filter { it.preSelected }
                .flatMap { it.duplicates }
                .forEach { add(it.fileKey) }
            state.whatsAppSentMatches
                .filter { it.preSelected }
                .forEach { add(it.sentFile.fileKey) }
            state.s23SmartItems
                .filter { it.preSelected }
                .forEach { add(it.file.fileKey) }
        }.distinct()
        if (keys.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "No verified redundant copies to stage") }
            return
        }
        stageFiles(keys)
        _uiState.update {
            it.copy(snackbarMessage = "Staged ${keys.size} verified copies (nothing changed yet)")
        }
    }

    fun protectForever(fileKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            fileRecordDao.getByKey(fileKey)?.let {
                container.preferenceLearner.recordKept(it.category, it.bucketName)
            }
            fileRecordDao.updateReviewedState(listOf(fileKey), ReviewedState.PROTECTED)
            recomputeAnalysis()
            _uiState.update { it.copy(snackbarMessage = "Protected forever") }
        }
    }

    /**
     * Marks items as KEEP (reviewed) so Timeline progress cleanly advances toward 100%
     * without permanently locking every kept item as PROTECTED.
     */
    fun markFilesKept(fileKeys: List<String>) {
        if (fileKeys.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val records = fileRecordDao.getByKeys(fileKeys)
            records.forEach { container.preferenceLearner.recordKept(it.category, it.bucketName) }
            fileRecordDao.updateReviewedState(fileKeys, ReviewedState.KEEP)
            recomputeAnalysis()
            _uiState.update {
                it.copy(snackbarMessage = "Marked ${fileKeys.size} item(s) as reviewed & kept")
            }
        }
    }

    fun keepCrossAlbumInBoth(group: DuplicateGroup) {
        viewModelScope.launch(Dispatchers.IO) {
            exemptionDao.insert(
                CrossAlbumExemptionEntity(
                    sha256 = group.sha256,
                    exemptedPaths = group.allFiles.joinToString("\n") { it.absolutePath }
                )
            )
            group.allFiles.forEach {
                container.preferenceLearner.recordKept(it.category, it.bucketName)
            }
            val stagedInGroup = group.allFiles
                .map { it.fileKey }
                .filter { it in _uiState.value.stagedFileKeys }
            if (stagedInGroup.isNotEmpty()) {
                fileRecordDao.updateReviewedState(stagedInGroup, ReviewedState.KEEP)
            }
            recomputeAnalysis()
            _uiState.update { it.copy(snackbarMessage = "Exempted: will keep in both albums") }
        }
    }

    // --- Gate 3: Execute Move to Reversible Trash ---

    fun executeMoveStagedToTrash() {
        val staged = _uiState.value.stagedFiles
        if (staged.isEmpty()) return
        viewModelScope.launch {
            staged.forEach { container.preferenceLearner.recordRemoved(it.category, it.bucketName) }
            val plan = container.trashRestoreRepository.executeMoveStagedToTrash(staged)
            val notes = buildList {
                if (plan.holdingMovedCount > 0) {
                    add(
                        "Moved ${plan.holdingMovedCount} non-indexed files " +
                            "(${Formatters.formatBytes(plan.holdingMovedBytes)}) to /.CleanerTrash/"
                    )
                }
                if (plan.holdingFailures.isNotEmpty()) {
                    add("${plan.holdingFailures.size} holding-trash moves failed")
                }
            }

            if (plan.mediaStoreTrashIntentSender != null) {
                _uiState.update {
                    it.copy(
                        pendingMediaStoreRequest = PendingMediaStoreRequest(
                            intentSender = plan.mediaStoreTrashIntentSender,
                            action = PendingMediaStoreAction.MOVE_TO_TRASH,
                            fileKeys = plan.mediaStorePendingKeys
                        ),
                        snackbarMessage = notes.takeIf { it.isNotEmpty() }?.joinToString(" • ")
                    )
                }
            } else {
                recomputeAnalysis()
                refreshMediaStoreTrash()
                _uiState.update {
                    it.copy(
                        snackbarMessage = notes.joinToString(" • ")
                            .ifBlank { "Move to Trash complete" }
                    )
                }
            }
        }
    }

    fun onMediaStoreIntentResult(approved: Boolean) {
        val pending = _uiState.value.pendingMediaStoreRequest ?: return
        _uiState.update { it.copy(pendingMediaStoreRequest = null) }

        viewModelScope.launch {
            if (approved) {
                when (pending.action) {
                    PendingMediaStoreAction.MOVE_TO_TRASH -> {
                        container.trashRestoreRepository.markMediaStoreItemsTrashed(pending.fileKeys)
                        _uiState.update {
                            it.copy(snackbarMessage = "Moved ${pending.fileKeys.size} Gallery items to MediaStore Trash")
                        }
                    }
                    PendingMediaStoreAction.RESTORE_FROM_TRASH -> {
                        _uiState.update { it.copy(snackbarMessage = "Restored Gallery items from Trash") }
                    }
                    PendingMediaStoreAction.PERMANENT_DELETE -> {
                        container.settingsRepository.recordActuallyFreedBytes(pending.permanentDeleteBytes)
                        _uiState.update { it.copy(snackbarMessage = "Permanently erased Gallery Trash items") }
                    }
                }
                recomputeAnalysis()
                refreshMediaStoreTrash()
            } else {
                _uiState.update { it.copy(snackbarMessage = "Cancelled at Android system confirmation") }
            }
        }
    }

    // --- Built-In Trash & Restore Actions ---

    fun refreshMediaStoreTrash() {
        viewModelScope.launch {
            val items = runCatching {
                container.trashRestoreRepository.loadMediaStoreTrash()
            }.getOrDefault(emptyList())
            _uiState.update { it.copy(mediaStoreTrash = items) }
        }
    }

    fun restoreHoldingItems(items: List<TrashedHoldingEntity>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val (restored, errors) = container.trashRestoreRepository.restoreHoldingItems(items)
            recomputeAnalysis()
            val msg = if (errors.isEmpty()) {
                "Restored $restored file(s) to original folder"
            } else {
                "Restored $restored, ${errors.size} failed"
            }
            _uiState.update { it.copy(snackbarMessage = msg) }
        }
    }

    fun requestRestoreMediaStoreItems(uris: List<Uri>) {
        val sender = container.trashRestoreRepository.createMediaStoreRestoreIntent(uris) ?: return
        _uiState.update {
            it.copy(
                pendingMediaStoreRequest = PendingMediaStoreRequest(
                    intentSender = sender,
                    action = PendingMediaStoreAction.RESTORE_FROM_TRASH
                )
            )
        }
    }

    fun permanentlyEraseHoldingItems(items: List<TrashedHoldingEntity>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val totalBytes = items.sumOf { it.sizeBytes }
            val (erased, errors) = container.trashRestoreRepository.permanentlyEraseHoldingItems(items)
            if (erased > 0) {
                container.settingsRepository.recordActuallyFreedBytes(totalBytes)
            }
            val msg = if (errors.isEmpty()) {
                "Permanently freed ${Formatters.formatBytes(totalBytes)} from /.CleanerTrash/"
            } else {
                "Erased $erased, ${errors.size} failed"
            }
            _uiState.update { it.copy(snackbarMessage = msg) }
        }
    }

    fun requestPermanentDeleteMediaStoreItems(uris: List<Uri>) {
        val uriSet = uris.toSet()
        val bytes = _uiState.value.mediaStoreTrash
            .filter { it.uri in uriSet }
            .sumOf { it.sizeBytes }
        val sender = container.trashRestoreRepository.createMediaStorePermanentDeleteIntent(uris) ?: return
        _uiState.update {
            it.copy(
                pendingMediaStoreRequest = PendingMediaStoreRequest(
                    intentSender = sender,
                    action = PendingMediaStoreAction.PERMANENT_DELETE,
                    permanentDeleteBytes = bytes
                )
            )
        }
    }

    // --- Settings & Protected Folders ---

    fun updateSettings(transform: (CleanerSettings) -> CleanerSettings) {
        viewModelScope.launch {
            container.settingsRepository.updateSettings(transform)
            recomputeAnalysis()
        }
    }

    fun addProtectedPath(pathPrefix: String, label: String) {
        if (pathPrefix.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            protectedPathDao.upsert(
                ProtectedPathEntity(
                    pathPrefix = pathPrefix.trim(),
                    label = label.ifBlank { pathPrefix.trim() },
                    isDefault = false
                )
            )
        }
    }

    fun removeProtectedPath(pathPrefix: String) {
        viewModelScope.launch(Dispatchers.IO) {
            protectedPathDao.delete(pathPrefix)
        }
    }

    private data class Penta<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CleanerViewModel(container) as T
        }
    }
}
