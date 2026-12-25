package com.cleanspace.app.ui

import android.Manifest
import android.app.Application
import android.content.IntentSender
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.collectLatest
import com.cleanspace.platform.settings.AnalysisCache
import com.cleanspace.platform.settings.CachedAnalysis
import com.cleanspace.app.BuildConfig
import com.cleanspace.core.model.BackupAnswer
import com.cleanspace.core.model.Batch
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.CloudTestOutcome
import com.cleanspace.core.rules.MediaSort
import com.cleanspace.core.model.Decision
import com.cleanspace.core.model.DecisionState
import com.cleanspace.core.model.ItemGroup
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.model.MonthSummary
import com.cleanspace.core.model.Sensitivity
import com.cleanspace.core.model.TrashEntry
import com.cleanspace.core.model.reviewViewType
import com.cleanspace.core.model.ReviewViewType
import com.cleanspace.core.ports.ShrinkTarget
import com.cleanspace.core.rules.AnalysisSnapshot
import com.cleanspace.core.rules.DateAndSourceRules
import com.cleanspace.core.rules.DetectionEngine
import com.cleanspace.core.rules.VideoCompressionEstimator
import com.cleanspace.core.safety.SafetyEngine
import com.cleanspace.platform.analyzer.AndroidAnalyzer
import com.cleanspace.platform.apps.AndroidAppStats
import com.cleanspace.platform.compressor.AndroidCompressor
import com.cleanspace.platform.compressor.CompressionQueueStore
import com.cleanspace.platform.crash.CrashLogStore
import com.cleanspace.platform.db.CleanSpaceDatabase
import com.cleanspace.platform.db.MonthStatusEntity
import com.cleanspace.platform.db.toCore
import com.cleanspace.platform.db.toEntity
import com.cleanspace.platform.media.AndroidMediaLibrary
import com.cleanspace.platform.settings.CleanSpaceSettings
import com.cleanspace.platform.settings.DecisionBackupManager
import com.cleanspace.platform.settings.SettingsStore
import com.cleanspace.platform.trash.AndroidTrash
import com.cleanspace.platform.work.CleanSpaceWorkScheduler
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface UiEvent {
    data class Snackbar(
        val message: String,
        val undoBatchId: String? = null,
        val reviewCompressionId: String? = null
    ) : UiEvent
    data class Navigate(
        val screen: AppScreen,
        val replaceCurrent: Boolean = false,
        val popToHomeFirst: Boolean = false
    ) : UiEvent
    data object NavigateBack : UiEvent
    data class LaunchIntentSenders(
        val senders: List<IntentSender>,
        val pendingItems: List<MediaItem>,
        val card: CleanupCard?,
        val label: String,
        val isPermanentDelete: Boolean = false,
        val entryIdsForDelete: List<String> = emptyList(),
        /** Set when Android is asked to restore an original, so the rest of the undo can follow. */
        val undoKeepRecordId: String? = null
    ) : UiEvent
}

data class ShrinkProgressState(
    val itemId: String,
    val displayName: String,
    val progress: Float
)

data class PermissionSnapshot(
    val hasMediaPermission: Boolean = false,
    val hasPartialMediaOnly: Boolean = false,
    val hasAllFilesPermission: Boolean = false,
    val hasManageMediaPermission: Boolean = false,
    val hasUsagePermission: Boolean = false,
    val deviceTotalBytes: Long = 0L,
    val deviceFreeBytes: Long = 0L
) {
    val hasAnyScanPermission: Boolean
        get() = hasMediaPermission || hasPartialMediaOnly || hasAllFilesPermission
}

data class GuidedProgress(
    val stepIndex: Int,
    val totalSteps: Int,
    val currentCard: CleanupCard,
    val nextCard: CleanupCard?,
    val nextCardBytes: Long
)

data class CleanSpaceUiState(
    val screen: AppScreen = AppScreen.Home,
    val settingsLoaded: Boolean = false,
    val isLibraryLoaded: Boolean = false,
    val homeTab: Int = 0, // 0 = By type, 1 = By month
    val isScanning: Boolean = false,
    val settings: CleanSpaceSettings = CleanSpaceSettings(),
    val allItemsById: Map<String, MediaItem> = emptyMap(),
    val decisions: Map<String, Decision> = emptyMap(),
    val snapshot: AnalysisSnapshot? = null,
    val selectedForRemoval: Set<String> = emptySet(),
    val activeTrash: List<TrashEntry> = emptyList(),
    val batches: List<Batch> = emptyList(),
    val permanentlyFreedBytes: Long = 0L,
    val showApplySheet: Boolean = false,
    val newSinceLastCleanupOnly: Boolean = false,
    val shrinkProgress: ShrinkProgressState? = null,
    val compressionQueue: List<CompressionJob> = emptyList(),
    val compressedHistory: List<CompressedVideoRecord> = emptyList(),
    val keptAppPackages: Set<String> = emptySet(),
    val cloudTestPhoto: MediaItem? = null,
    val cloudTestTrashedBatchId: String? = null,
    val lastCrashLog: String? = null,
    val monthSort: MediaSort = MediaSort.NEWEST,
    val hasUsagePermission: Boolean = false,
    val hasMediaPermission: Boolean = false,
    val hasPartialMediaOnly: Boolean = false,
    val hasAllFilesPermission: Boolean = false,
    val hasManageMediaPermission: Boolean = false,
    val deviceTotalBytes: Long = 0L,
    val deviceFreeBytes: Long = 0L,
    val pendingAnalysisCount: Int = 0,
    val totalMediaCount: Int = 0,
    val isLoadingApps: Boolean = false,
    val guidedProgress: GuidedProgress? = null,
    val lastScanError: String? = null
) {
    val hasAnyScanPermission: Boolean
        get() = hasMediaPermission || hasPartialMediaOnly || hasAllFilesPermission

    /** Shown once, before the first delete after the cloud test. */
    val cloudTrashNotice: String?
        get() = if (settings.cloudTestWarningShown) null else when (settings.cloudTestOutcome) {
            CloudTestOutcome.DELETES_CLOUD_TOO -> "Cloud reminder: deleting on this phone also removes cloud copies."
            CloudTestOutcome.PHONE_ONLY -> "Cloud reminder: deleting on this phone keeps cloud copies."
            else -> null
        }

    val isAnalyzing: Boolean
        get() = totalMediaCount > 0 && pendingAnalysisCount > 0

    val activeCompressionJob: CompressionJob?
        get() = compressionQueue.firstOrNull { it.status == CompressionJobStatus.RUNNING }

    val queuedCompressionJobs: List<CompressionJob>
        get() = compressionQueue.filter { it.status == CompressionJobStatus.QUEUED }

    val failedCompressionJobs: List<CompressionJob>
        get() = compressionQueue.filter { it.status == CompressionJobStatus.FAILED }

    val totalCompressionReductionBytes: Long
        get() = compressedHistory.sumOf { it.savedBytes }

    /** Compressed copies the user has not yet chosen to keep or drop. */
    val compressionsToCheck: Int
        get() = compressedHistory.count { record ->
            record.isPrivateCopy && activeTrash.none { it.itemId == record.outputItem?.id }
        }

    val isCompressingOrQueued: Boolean
        get() = activeCompressionJob != null || queuedCompressionJobs.isNotEmpty()

    fun compressionJobForItem(itemId: String): CompressionJob? =
        compressionQueue.firstOrNull {
            it.item.id == itemId &&
                (it.status == CompressionJobStatus.RUNNING || it.status == CompressionJobStatus.QUEUED)
        }

    val analyzedMediaCount: Int
        get() = (totalMediaCount - pendingAnalysisCount).coerceAtLeast(0)

    val inTrashBytes: Long get() = activeTrash.sumOf { it.sizeBytes }
    val selectedBytes: Long get() = selectedForRemoval.sumOf { allItemsById[it]?.sizeBytes ?: 0L }

    val totalReclaimableBytes: Long
        get() = snapshot?.cardSummaries.orEmpty()
            .filter { !it.card.isReadOnly }
            .sumOf { it.reclaimableBytes }

    val totalSuggestedCount: Int
        get() = snapshot?.cardSummaries.orEmpty()
            .filter { !it.card.isReadOnly }
            .sumOf { it.unreviewedItems }

    /**
     * Picks the highest-impact unreviewed cleanup category first (biggest reclaimable bytes),
     * preferring categories with meaningful savings (>= 1 MB) before tiny KB leftovers.
     */
    val nextGuidedSummary: com.cleanspace.core.model.CardSummary?
        get() {
            val actionable = snapshot?.cardSummaries.orEmpty()
                .filter { !it.isDone && !it.card.isReadOnly && it.unreviewedItems > 0 }
            if (actionable.isEmpty()) return null
            val meaningful = actionable.filter { it.reclaimableBytes >= 1024L * 1024L }
            val pool = meaningful.ifEmpty { actionable }
            return pool.maxByOrNull { it.reclaimableBytes }
        }

    fun nextBiggestOtherCard(excluding: CleanupCard): com.cleanspace.core.model.CardSummary? {
        return snapshot?.cardSummaries.orEmpty()
            .filter {
                it.card != excluding &&
                    !it.isDone &&
                    !it.card.isReadOnly &&
                    it.reclaimableBytes >= 1024L * 1024L
            }
            .maxByOrNull { it.reclaimableBytes }
    }

    val overallProgressPercent: Int
        get() {
            if (allItemsById.isEmpty()) return 0
            val cards = snapshot?.cardSummaries.orEmpty().filter { !it.card.isReadOnly }
            if (cards.isEmpty()) return 0
            val done = cards.count { it.isDone }
            return (done * 100) / cards.size
        }

    val allStepsDone: Boolean
        get() {
            if (allItemsById.isEmpty() || isAnalyzing) return false
            val cards = snapshot?.cardSummaries.orEmpty().filter { !it.card.isReadOnly }
            return cards.isNotEmpty() && cards.all { it.isDone }
        }
}
