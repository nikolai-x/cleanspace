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
import kotlinx.coroutines.flow.first
import com.cleanspace.app.BuildConfig
import com.cleanspace.core.model.BackupAnswer
import com.cleanspace.core.model.Batch
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.CloudTestOutcome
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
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
import java.util.UUID

sealed interface AppScreen {
    data object Setup : AppScreen
    data object Home : AppScreen
    data class CardList(val card: CleanupCard, val showSkippedOnly: Boolean = false) : AppScreen
    data class SetReview(val card: CleanupCard, val groupId: String) : AppScreen
    data class Compare(val card: CleanupCard, val groupId: String) : AppScreen
    data class MonthDetail(val monthKey: String) : AppScreen
    data class BrowseMedia(val initialType: MediaType? = null) : AppScreen
    data object Compressions : AppScreen
    data object Trash : AppScreen
    data object History : AppScreen
    data object BiggestApps : AppScreen
    data object PreventClutter : AppScreen
    data object Settings : AppScreen
    data object CrashLog : AppScreen
}

sealed interface UiEvent {
    data class Snackbar(val message: String, val undoBatchId: String? = null) : UiEvent
    data class LaunchIntentSenders(
        val senders: List<IntentSender>,
        val pendingItems: List<MediaItem>,
        val card: CleanupCard?,
        val label: String,
        val isPermanentDelete: Boolean = false,
        val entryIdsForDelete: List<String> = emptyList()
    ) : UiEvent
}

data class ShrinkProgressState(
    val itemId: String,
    val displayName: String,
    val progress: Float
)

enum class CompressionJobStatus {
    QUEUED,
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class CompressionJob(
    val id: String,
    val item: MediaItem,
    val target: ShrinkTarget,
    val estimatedSavedBytes: Long,
    val status: CompressionJobStatus = CompressionJobStatus.QUEUED,
    val progress: Float = 0f,
    val originalBytes: Long = item.sizeBytes,
    val shrunkBytes: Long? = null,
    val savedBytes: Long = 0L,
    val outputUri: String? = null,
    val outputPath: String? = null,
    val errorMessage: String? = null,
    val queuedAtMillis: Long = System.currentTimeMillis(),
    val completedAtMillis: Long? = null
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
    val cloudTestPhoto: MediaItem? = null,
    val cloudTestTrashedBatchId: String? = null,
    val lastCrashLog: String? = null,
    val monthSortNewestFirst: Boolean = false,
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

    val isAnalyzing: Boolean
        get() = totalMediaCount > 0 && pendingAnalysisCount > 0

    val activeCompressionJob: CompressionJob?
        get() = compressionQueue.firstOrNull { it.status == CompressionJobStatus.RUNNING }

    val queuedCompressionJobs: List<CompressionJob>
        get() = compressionQueue.filter { it.status == CompressionJobStatus.QUEUED }

    val failedCompressionJobs: List<CompressionJob>
        get() = compressionQueue.filter { it.status == CompressionJobStatus.FAILED }

    val totalCompressionSavedBytes: Long
        get() = compressedHistory.sumOf { it.savedBytes }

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

class CleanSpaceViewModel(application: Application) : AndroidViewModel(application) {
    val db = CleanSpaceDatabase.getInstance(application)
    val settingsStore = SettingsStore(application)
    val mediaLibrary = AndroidMediaLibrary(application)
    val analyzer = AndroidAnalyzer(application)
    val trash = AndroidTrash(application, db)
    val compressor = AndroidCompressor(application)
    val appStats = AndroidAppStats(application)
    val backupManager = DecisionBackupManager(db, settingsStore)

    private val _navScreen = MutableStateFlow<AppScreen>(AppScreen.Home)
    private val _homeTab = MutableStateFlow(0)
    private val _isScanning = MutableStateFlow(false)
    private val _selectedIds = MutableStateFlow<Set<String>>(emptySet())
    private val _showApplySheet = MutableStateFlow(false)
    private val _newOnly = MutableStateFlow(false)
    private val _compressionQueue = MutableStateFlow<List<CompressionJob>>(emptyList())
    private val _compressedHistory = MutableStateFlow(CompressionHistoryStore.load(application))
    private val _cloudTestPhoto = MutableStateFlow<MediaItem?>(null)
    private val _cloudTestBatchId = MutableStateFlow<String?>(null)
    private val _appUsage = MutableStateFlow<List<com.cleanspace.core.model.AppUsageInfo>>(emptyList())
    private val _isLoadingApps = MutableStateFlow(false)
    private val _guidedQueue = MutableStateFlow<List<CleanupCard>>(emptyList())
    private val _guidedIndex = MutableStateFlow(-1)
    private val _monthSortNewest = MutableStateFlow(false)
    private val _permissions = MutableStateFlow(readPermissionSnapshot())
    private val _lastScanError = MutableStateFlow<String?>(null)
    private val _lastCrashLog = MutableStateFlow(CrashLogStore.readLastCrash(application))
    private val backStackLock = Any()
    private val _backStack = ArrayDeque<AppScreen>()
    private var preSelectionSeeded = false
    private var scanPendingFullRescan = false
    private var compressionLoopJob: Job? = null
    private var activeCompressWork: Job? = null

    private val safeCoroutineHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable is CancellationException) return@CoroutineExceptionHandler
        _events.tryEmit(
            UiEvent.Snackbar("Something went wrong: ${throwable.localizedMessage ?: throwable.javaClass.simpleName}")
        )
    }

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 16)
    val events = _events.asSharedFlow()

    private val dbFlow = combine(
        db.mediaItemDao().observeAll().conflate(),
        db.decisionDao().observeAll(),
        db.progressDao().observeMonthStatus(),
        db.trashEntryDao().observeActive(),
        db.batchDao().observeAll()
    ) { items, decisions, months, trashEntries, batches ->
        DbBundle(
            items = items.map { it.toCore() },
            decisions = decisions.associate { it.itemId to it.toCore() },
            doneMonths = months.filter { it.isDone }.map { it.monthKey }.toSet(),
            activeTrash = trashEntries.map { it.toCore() },
            batches = batches.map { it.toCore() }
        )
    }.conflate()

    private data class DbBundle(
        val items: List<MediaItem>,
        val decisions: Map<String, Decision>,
        val doneMonths: Set<String>,
        val activeTrash: List<TrashEntry>,
        val batches: List<Batch>
    )

    private val uiControlsFlow = combine(
        _navScreen,
        _homeTab,
        _isScanning,
        _selectedIds,
        _showApplySheet
    ) { screen, tab, scanning, selected, applySheet ->
        UiControls(screen, tab, scanning, selected, applySheet)
    }

    private data class UiControls(
        val screen: AppScreen,
        val homeTab: Int,
        val isScanning: Boolean,
        val selected: Set<String>,
        val showApplySheet: Boolean
    )

    private data class AnalysisKey(
        val sensitivity: Sensitivity,
        val includeHiddenFolders: Boolean,
        val lastCleanupCompletedMillis: Long?
    )

    private data class AnalysisState(
        val bundle: DbBundle = DbBundle(emptyList(), emptyMap(), emptySet(), emptyList(), emptyList()),
        val itemsById: Map<String, MediaItem> = emptyMap(),
        val snapshot: AnalysisSnapshot? = null
    )

    // Hot, eagerly shared analysis StateFlow so tab switches, navigation, and clicks NEVER wait
    // for Room queries or DetectionEngine.analyzeLibrary(), even after returning from background.
    private val analysisState: StateFlow<AnalysisState> = combine(
        dbFlow,
        settingsStore.settings.map {
            AnalysisKey(it.sensitivity, it.includeHiddenFolders, it.lastCleanupCompletedMillis)
        }.distinctUntilChanged(),
        _appUsage,
        _newOnly
    ) { bundle, key, apps, newOnly ->
        val snap = runCatching {
            DetectionEngine.analyzeLibrary(
                allItems = bundle.items,
                decisions = bundle.decisions,
                doneMonths = bundle.doneMonths,
                appUsage = apps,
                sensitivity = key.sensitivity,
                isFullFlavor = BuildConfig.IS_FULL_FLAVOR,
                includeHiddenFolders = key.includeHiddenFolders,
                nowMillis = System.currentTimeMillis(),
                onlyNewSinceMillis = if (newOnly) key.lastCleanupCompletedMillis else null
            )
        }.getOrNull()

        // Seed pre-selections ONCE from the only 2 allowed categories:
        // Exact duplicates extras & near-identical similar sets extras
        if (!preSelectionSeeded && snap != null && bundle.items.isNotEmpty()) {
            val initialPreSelected = buildSet {
                snap.exactDuplicateGroups.forEach { g ->
                    g.members.filter { it.preSelectedRemove }.forEach { add(it.itemId) }
                }
                snap.similarSetGroups.forEach { g ->
                    g.members.filter { it.preSelectedRemove }.forEach { add(it.itemId) }
                }
            }
            if (initialPreSelected.isNotEmpty()) {
                preSelectionSeeded = true
                _selectedIds.update { it + initialPreSelected }
            }
        }

        AnalysisState(bundle, bundle.items.associateBy { it.id }, snap)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, AnalysisState())

    private val extraBundleFlow = combine(
        _newOnly,
        combine(_compressionQueue, _compressedHistory) { q, h -> q to h },
        _monthSortNewest,
        db.trashEntryDao().observePermanentlyFreedBytes(),
        combine(
            db.mediaItemDao().observePendingAnalysisCount(),
            db.mediaItemDao().observeTotalMediaCount(),
            _permissions,
            _lastScanError,
            _isLoadingApps
        ) { pending, total, perms, scanErr, loadingApps ->
            StatusMeta(pending, total, perms, scanErr, loadingApps)
        }
    ) { newOnly, (queue, history), newest, freed, status ->
        ExtraBundle(newOnly, queue, history, newest, freed, status)
    }

    val uiState: StateFlow<CleanSpaceUiState> = combine(
        analysisState,
        settingsStore.settings,
        uiControlsFlow,
        extraBundleFlow,
        combine(_cloudTestPhoto, _cloudTestBatchId, _guidedQueue, _guidedIndex, _lastCrashLog) { p, b, gq, gi, crash ->
            CloudAndGuided(p, b, gq, gi, crash)
        }
    ) { analysis, settings, controls, extra, cg ->
        val bundle = analysis.bundle
        val itemsById = analysis.itemsById
        val snap = analysis.snapshot
        val resolvedScreen = if (!settings.setupCompleted && controls.screen == AppScreen.Home) {
            AppScreen.Setup
        } else controls.screen

        val guidedProgress = if (cg.guidedQueue.isNotEmpty() && cg.guidedIndex in cg.guidedQueue.indices) {
            val cur = cg.guidedQueue[cg.guidedIndex]
            val nextCard = cg.guidedQueue.getOrNull(cg.guidedIndex + 1)
            val nextBytes = nextCard?.let { nc ->
                snap?.cardSummaries?.firstOrNull { it.card == nc }?.reclaimableBytes ?: 0L
            } ?: 0L
            GuidedProgress(
                stepIndex = cg.guidedIndex,
                totalSteps = cg.guidedQueue.size,
                currentCard = cur,
                nextCard = nextCard,
                nextCardBytes = nextBytes
            )
        } else null

        val activeJob = extra.compressionQueue.firstOrNull { it.status == CompressionJobStatus.RUNNING }
        val activeProgress = activeJob?.let {
            ShrinkProgressState(it.item.id, "${it.item.displayName} (${it.target.label})", it.progress)
        }
        val perms = extra.status.perms
        CleanSpaceUiState(
            screen = resolvedScreen,
            homeTab = controls.homeTab,
            isScanning = controls.isScanning,
            settings = settings,
            allItemsById = itemsById,
            decisions = bundle.decisions,
            snapshot = snap,
            selectedForRemoval = controls.selected.filterTo(LinkedHashSet()) { it in itemsById },
            activeTrash = bundle.activeTrash,
            batches = bundle.batches,
            permanentlyFreedBytes = extra.freedBytes,
            showApplySheet = controls.showApplySheet,
            newSinceLastCleanupOnly = extra.newOnly,
            shrinkProgress = activeProgress,
            compressionQueue = extra.compressionQueue,
            compressedHistory = extra.compressedHistory,
            cloudTestPhoto = cg.cloudPhoto,
            cloudTestTrashedBatchId = cg.cloudBatch,
            lastCrashLog = cg.lastCrashLog,
            monthSortNewestFirst = extra.monthSortNewest,
            hasUsagePermission = perms.hasUsagePermission,
            hasMediaPermission = perms.hasMediaPermission,
            hasPartialMediaOnly = perms.hasPartialMediaOnly,
            hasAllFilesPermission = perms.hasAllFilesPermission,
            hasManageMediaPermission = perms.hasManageMediaPermission,
            deviceTotalBytes = perms.deviceTotalBytes,
            deviceFreeBytes = perms.deviceFreeBytes,
            pendingAnalysisCount = extra.status.pendingAnalysisCount,
            totalMediaCount = extra.status.totalMediaCount,
            isLoadingApps = extra.status.isLoadingApps,
            guidedProgress = guidedProgress,
            lastScanError = extra.status.lastScanError
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, CleanSpaceUiState())

    private data class CloudAndGuided(
        val cloudPhoto: MediaItem?,
        val cloudBatch: String?,
        val guidedQueue: List<CleanupCard>,
        val guidedIndex: Int,
        val lastCrashLog: String?
    )

    private data class StatusMeta(
        val pendingAnalysisCount: Int,
        val totalMediaCount: Int,
        val perms: PermissionSnapshot,
        val lastScanError: String?,
        val isLoadingApps: Boolean
    )

    private data class ExtraBundle(
        val newOnly: Boolean,
        val compressionQueue: List<CompressionJob>,
        val compressedHistory: List<CompressedVideoRecord>,
        val monthSortNewest: Boolean,
        val freedBytes: Long,
        val status: StatusMeta
    )

    init {
        val perms = readPermissionSnapshot()
        _permissions.value = perms
        if (perms.hasAnyScanPermission) {
            quickScan(forceFull = false)
        }
        if (BuildConfig.IS_FULL_FLAVOR) {
            refreshAppStats()
        }
    }

    private fun readPermissionSnapshot(): PermissionSnapshot {
        val app = getApplication<Application>()
        val hasFullMedia = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val img = ContextCompat.checkSelfPermission(app, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
            val vid = ContextCompat.checkSelfPermission(app, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
            img || vid
        } else {
            ContextCompat.checkSelfPermission(app, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
        val hasPartialOnly = !hasFullMedia &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED
        val hasAllFiles = Environment.isExternalStorageManager()
        val hasManageMedia = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && MediaStore.canManageMedia(app)
        val hasUsage = appStats.hasUsagePermission()
        val (totalBytes, freeBytes) = mediaLibrary.getDeviceStorageStats()
        return PermissionSnapshot(
            hasMediaPermission = hasFullMedia,
            hasPartialMediaOnly = hasPartialOnly,
            hasAllFilesPermission = hasAllFiles,
            hasManageMediaPermission = hasManageMedia,
            hasUsagePermission = hasUsage,
            deviceTotalBytes = totalBytes,
            deviceFreeBytes = freeBytes
        )
    }

    fun onAppResumed() {
        val prev = _permissions.value
        val next = readPermissionSnapshot()
        _permissions.value = next

        val gainedScanAccess = (!prev.hasMediaPermission && next.hasMediaPermission) ||
            (!prev.hasPartialMediaOnly && next.hasPartialMediaOnly) ||
            (!prev.hasAllFilesPermission && next.hasAllFilesPermission)

        if (gainedScanAccess) {
            quickScan(forceFull = true)
        } else if (next.hasAnyScanPermission && uiState.value.allItemsById.isEmpty() && !_isScanning.value) {
            quickScan(forceFull = true)
        }

        if (_navScreen.value == AppScreen.BiggestApps ||
            (next.hasUsagePermission && !prev.hasUsagePermission) ||
            (BuildConfig.IS_FULL_FLAVOR && _appUsage.value.isEmpty())
        ) {
            refreshAppStats()
        }
    }

    fun quickScan(forceFull: Boolean = false) {
        if (_isScanning.value) {
            if (forceFull) scanPendingFullRescan = true
            return
        }
        viewModelScope.launch {
            val perms = readPermissionSnapshot()
            _permissions.value = perms
            if (!perms.hasAnyScanPermission) {
                return@launch
            }

            _isScanning.value = true
            _lastScanError.value = null
            runCatching {
                val settings = settingsStore.settings.first()
                val existing = db.mediaItemDao().getAll().associateBy { it.id }
                val doFullScan = forceFull || existing.isEmpty() || settings.lastScanEpochSeconds <= 0L
                val sinceSec = if (doFullScan) 0L else settings.lastScanEpochSeconds
                val scanStartedSec = System.currentTimeMillis() / 1000L

                val scanned = mediaLibrary.scanIncremental(
                    sinceEpochSeconds = sinceSec,
                    includeAllFiles = BuildConfig.IS_FULL_FLAVOR,
                    includeHiddenFolders = settings.includeHiddenFolders
                )
                _lastScanError.value = mediaLibrary.lastScanError

                if (scanned.isNotEmpty()) {
                    // Preserve existing computed hashes/metrics when upserting metadata updates
                    val merged = scanned.map { item ->
                        val prev = existing[item.id]
                        if (prev != null && prev.sizeBytes == item.sizeBytes && prev.dateModifiedMillis == item.dateModifiedMillis) {
                            item.copy(
                                partialHash = prev.partialHash,
                                fullSha256 = prev.fullSha256,
                                dHash = prev.dHash,
                                sharpness = prev.sharpness,
                                meanBrightness = prev.meanBrightness,
                                brightPixelRatio = prev.brightPixelRatio,
                                edgeDensity = prev.edgeDensity,
                                videoDarkOrBlurryFrames = prev.videoDarkOrBlurryFrames,
                                videoFrameDiffMean = prev.videoFrameDiffMean,
                                videoIsShaky = prev.videoIsShaky,
                                analysisFailed = prev.analysisFailed
                            )
                        } else item
                    }
                    // Upsert in chunks for safety on huge libraries
                    merged.chunked(500).forEach { chunk ->
                        db.mediaItemDao().upsertAll(chunk.map { it.toEntity() })
                    }

                    // On full scan, prune non-trashed DB rows that no longer exist on disk
                    if (doFullScan) {
                        val scannedIds = scanned.mapTo(HashSet(scanned.size)) { it.id }
                        val staleIds = existing.values
                            .filter { !it.isTrashed && it.id !in scannedIds }
                            .map { it.id }
                        staleIds.chunked(500).forEach { chunk ->
                            db.mediaItemDao().deleteByIds(chunk)
                        }
                    }

                    settingsStore.setLastScanEpochSeconds(scanStartedSec)
                    CleanSpaceWorkScheduler.scheduleChargingAnalysis(getApplication(), requireCharging = false)
                } else if (existing.isNotEmpty()) {
                    settingsStore.setLastScanEpochSeconds(scanStartedSec)
                    CleanSpaceWorkScheduler.scheduleChargingAnalysis(getApplication(), requireCharging = false)
                }
            }.onFailure { err ->
                _lastScanError.value = err.message ?: err.javaClass.simpleName
            }
            _permissions.value = readPermissionSnapshot()
            _isScanning.value = false

            if (scanPendingFullRescan) {
                scanPendingFullRescan = false
                quickScan(forceFull = true)
            }
        }
    }

    fun clearSelection() {
        _selectedIds.value = emptySet()
    }

    fun navigateTo(screen: AppScreen) {
        val current = _navScreen.value
        if (current != screen) {
            synchronized(backStackLock) {
                if (_backStack.lastOrNull() != current) {
                    _backStack.addLast(current)
                }
                while (_backStack.size > 32) {
                    _backStack.removeFirst()
                }
            }
            _navScreen.value = screen
            viewModelScope.launch(safeCoroutineHandler) {
                runCatching { settingsStore.setLastSessionRoute(screen.toString()) }
            }
            if (screen == AppScreen.BiggestApps) {
                refreshAppStats()
            }
        }
    }

    fun navigateBack(): Boolean {
        val next = synchronized(backStackLock) {
            if (_backStack.isNotEmpty()) {
                _backStack.removeLast()
            } else if (_navScreen.value != AppScreen.Home) {
                AppScreen.Home
            } else null
        } ?: return false

        _navScreen.value = next
        if (next == AppScreen.Home) {
            _guidedQueue.value = emptyList()
            _guidedIndex.value = -1
        }
        return true
    }

    fun replaceSetReview(card: CleanupCard, groupId: String) {
        _navScreen.value = AppScreen.SetReview(card, groupId)
    }

    fun setHomeTab(tab: Int) {
        _homeTab.value = tab
    }

    fun toggleMonthSort() {
        _monthSortNewest.update { !it }
    }

    fun openCard(card: CleanupCard) {
        when (card.reviewViewType()) {
            ReviewViewType.APP_LIST -> navigateTo(AppScreen.BiggestApps)
            ReviewViewType.SET_VIEW -> {
                val group = findGroupsForCard(card).firstOrNull()
                if (group != null) navigateTo(AppScreen.SetReview(card, group.id))
                else navigateTo(AppScreen.CardList(card))
            }
            else -> navigateTo(AppScreen.CardList(card))
        }
    }

    fun continueGuidedPath() {
        val state = uiState.value
        val orderedCards = state.snapshot?.cardSummaries.orEmpty()
            .filter { !it.isDone && !it.card.isReadOnly && it.unreviewedItems > 0 }
            .sortedWith(
                compareByDescending<com.cleanspace.core.model.CardSummary> { it.reclaimableBytes >= 1024L * 1024L }
                    .thenByDescending { it.reclaimableBytes }
            )
            .map { it.card }

        if (orderedCards.isNotEmpty()) {
            _guidedQueue.value = orderedCards
            _guidedIndex.value = 0
            synchronized(backStackLock) {
                _backStack.clear()
                _backStack.addLast(AppScreen.Home)
            }
            openCardReplacingCurrent(orderedCards.first())
        } else {
            val nextMonth = state.snapshot?.monthSummaries
                ?.filter { !it.isDone }
                ?.maxByOrNull { it.unreviewedBytes }
            if (nextMonth != null) navigateTo(AppScreen.MonthDetail(nextMonth.key))
            else navigateTo(AppScreen.PreventClutter)
        }
    }

    fun advanceGuidedStep() {
        val queue = _guidedQueue.value
        val nextIdx = _guidedIndex.value + 1
        if (nextIdx in queue.indices) {
            _guidedIndex.value = nextIdx
            openCardReplacingCurrent(queue[nextIdx])
        } else {
            _guidedQueue.value = emptyList()
            _guidedIndex.value = -1
            synchronized(backStackLock) { _backStack.clear() }
            _navScreen.value = AppScreen.Home
            _events.tryEmit(UiEvent.Snackbar("Guided cleanup pass complete!"))
        }
    }

    private fun openCardReplacingCurrent(card: CleanupCard) {
        _navScreen.value = when (card.reviewViewType()) {
            ReviewViewType.APP_LIST -> {
                refreshAppStats()
                AppScreen.BiggestApps
            }
            ReviewViewType.SET_VIEW -> {
                val group = findGroupsForCard(card).firstOrNull()
                if (group != null) AppScreen.SetReview(card, group.id)
                else AppScreen.CardList(card)
            }
            else -> AppScreen.CardList(card)
        }
    }

    fun jumpToCardFromCurrent(card: CleanupCard) {
        val queue = _guidedQueue.value
        val idxInQueue = queue.indexOf(card)
        if (idxInQueue >= 0) {
            _guidedIndex.value = idxInQueue
        } else {
            _guidedQueue.value = emptyList()
            _guidedIndex.value = -1
        }
        synchronized(backStackLock) {
            _backStack.clear()
            _backStack.addLast(AppScreen.Home)
        }
        openCardReplacingCurrent(card)
    }

    fun toggleNewSinceLastCleanup(enabled: Boolean) {
        _newOnly.value = enabled
    }

    fun findGroupsForCard(card: CleanupCard): List<ItemGroup> {
        val snap = uiState.value.snapshot ?: return emptyList()
        return when (card) {
            CleanupCard.EXACT_DUPLICATES -> snap.exactDuplicateGroups
            CleanupCard.SIMILAR_SETS -> snap.similarSetGroups
            CleanupCard.LARGE_VIDEOS -> snap.videoTakeGroups
            CleanupCard.PROBABLY_NOT_KEEPERS -> snap.bigSeriesGroups
            else -> emptyList()
        }
    }

    fun toggleSelection(itemId: String) {
        _selectedIds.update { set ->
            if (itemId in set) set - itemId else set + itemId
        }
    }

    fun selectAll(itemIds: Collection<String>) {
        _selectedIds.update { it + itemIds }
    }

    fun deselectAll(itemIds: Collection<String>) {
        _selectedIds.update { it - itemIds.toSet() }
    }

    fun setDecision(item: MediaItem, state: DecisionState) {
        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            val decision = Decision(
                itemId = item.id,
                state = state,
                decidedAtMillis = System.currentTimeMillis(),
                sizeBytesAtDecision = item.sizeBytes,
                modifiedMillisAtDecision = item.dateModifiedMillis
            )
            db.decisionDao().upsert(decision.toEntity())
            if (state == DecisionState.KEEP || state == DecisionState.PROTECTED || state == DecisionState.SKIPPED) {
                _selectedIds.update { it - item.id }
            }
        }
    }

    fun clearDecision(itemId: String) {
        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            db.decisionDao().delete(itemId)
        }
    }

    fun keepAllInMoment(itemIds: List<String>) {
        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            val now = System.currentTimeMillis()
            val map = uiState.value.allItemsById
            val entities = itemIds.mapNotNull { id ->
                val item = map[id] ?: return@mapNotNull null
                Decision(id, DecisionState.KEEP, now, item.sizeBytes, item.dateModifiedMillis).toEntity()
            }
            db.decisionDao().upsertAll(entities)
            _selectedIds.update { it - itemIds.toSet() }
            _events.tryEmit(UiEvent.Snackbar("Kept ${entities.size} items"))
        }
    }

    fun markMonthDone(monthKey: String) {
        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            db.progressDao().upsertMonthStatus(
                MonthStatusEntity(monthKey, true, System.currentTimeMillis())
            )
            _events.tryEmit(UiEvent.Snackbar("Marked month as done"))
        }
    }

    fun confirmSetDecisions(group: ItemGroup, removedIds: Set<String>) {
        if (!SafetyEngine.canConfirmSet(group, removedIds)) {
            _events.tryEmit(UiEvent.Snackbar("Safety rule: keep at least one item in this set"))
            return
        }
        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            val now = System.currentTimeMillis()
            val itemsById = uiState.value.allItemsById
            val keptDecisions = group.members
                .map { it.itemId }
                .filter { it !in removedIds }
                .mapNotNull { id ->
                    val item = itemsById[id] ?: return@mapNotNull null
                    Decision(id, DecisionState.KEEP, now, item.sizeBytes, item.dateModifiedMillis).toEntity()
                }
            if (keptDecisions.isNotEmpty()) {
                keptDecisions.chunked(400).forEach { chunk ->
                    db.decisionDao().upsertAll(chunk)
                }
            }
            _selectedIds.update { current ->
                (current - group.members.map { it.itemId }.toSet()) + removedIds
            }
            // Advance to next group in this card if available
            val groups = findGroupsForCard(group.card)
            val idx = groups.indexOfFirst { it.id == group.id }
            val next = groups.getOrNull(idx + 1)
            if (next != null) {
                _navScreen.value = AppScreen.SetReview(group.card, next.id)
            } else {
                navigateBack()
            }
        }
    }

    fun openApplySheet() {
        _showApplySheet.value = true
    }

    fun closeApplySheet() {
        _showApplySheet.value = false
    }

    fun applySelectedToTrash() {
        _showApplySheet.value = false
        viewModelScope.launch(safeCoroutineHandler) {
            val state = uiState.value
            val requested = state.selectedForRemoval.mapNotNull { state.allItemsById[it] }
            if (requested.isEmpty()) return@launch

            val allGroups = buildList {
                state.snapshot?.let {
                    addAll(it.exactDuplicateGroups)
                    addAll(it.similarSetGroups)
                    addAll(it.videoTakeGroups)
                }
            }
            // Collect all items needing disk verification (requested + their group mates)
            val groupMateIds = allGroups
                .filter { g -> g.members.any { it.itemId in state.selectedForRemoval } }
                .flatMap { g -> g.members.map { it.itemId } }
                .toSet()
            val toVerify = (state.selectedForRemoval + groupMateIds).mapNotNull { state.allItemsById[it] }
            val verifications = mediaLibrary.verifyItems(toVerify)

            // Safety Rules 2, 3, 4 enforced right before acting!
            val plan = SafetyEngine.verifyBeforeTrash(
                requestedRemovals = requested,
                decisions = state.decisions,
                groups = allGroups,
                verifications = verifications
            )

            if (plan.approvedToTrash.isEmpty()) {
                val reason = plan.skipped.firstOrNull()?.reason ?: "No items passed safety re-check"
                _events.tryEmit(UiEvent.Snackbar("Skipped: $reason"))
                return@launch
            }

            if (!state.settings.cloudTestWarningShown && state.settings.cloudTestOutcome != CloudTestOutcome.NOT_TESTED) {
                runCatching { settingsStore.markCloudWarningShown() }
            }

            val label = "Cleanup (${plan.approvedToTrash.size} items)"
            val result = trash.moveToTrash(plan.approvedToTrash, card = null, label = label)

            if (result.requiresUserConfirmationUris.isNotEmpty()) {
                val confirmItems = plan.approvedToTrash.filter { it.uri in result.requiresUserConfirmationUris }
                val senders = trash.createMediaTrashIntentSenders(
                    uris = confirmItems.mapNotNull { runCatching { Uri.parse(it.uri) }.getOrNull() },
                    toTrash = true
                )
                if (senders.isNotEmpty()) {
                    _events.tryEmit(
                        UiEvent.LaunchIntentSenders(
                            senders = senders,
                            pendingItems = confirmItems,
                            card = null,
                            label = label
                        )
                    )
                }
            }

            if (result.trashedCount > 0) {
                _selectedIds.update { it - plan.approvedToTrash.map { item -> item.id }.toSet() }
                val skipNote = if (plan.skipped.isNotEmpty()) " (${plan.skipped.size} skipped by safety check)" else ""
                _events.tryEmit(
                    UiEvent.Snackbar(
                        message = "Moved ${result.trashedCount} items (${Formatters.formatBytes(result.trashedBytes)}) to trash$skipNote",
                        undoBatchId = result.batchId
                    )
                )
            }
        }
    }

    fun onMediaTrashConfirmedByUser(items: List<MediaItem>, card: CleanupCard?, label: String) {
        viewModelScope.launch(safeCoroutineHandler) {
            val result = trash.recordUserConfirmedMediaTrash(items, card, label)
            _selectedIds.update { it - items.map { item -> item.id }.toSet() }
            _events.tryEmit(
                UiEvent.Snackbar(
                    message = "Moved ${result.trashedCount} items (${Formatters.formatBytes(result.trashedBytes)}) to trash",
                    undoBatchId = result.batchId
                )
            )
        }
    }

    fun undoBatch(batchId: String) {
        viewModelScope.launch(safeCoroutineHandler) {
            val restored = trash.restoreBatch(batchId)
            _events.tryEmit(UiEvent.Snackbar("Restored $restored items"))
        }
    }

    fun restoreTrashEntries(entryIds: List<String>) {
        viewModelScope.launch(safeCoroutineHandler) {
            val restored = trash.restoreEntries(entryIds)
            _events.tryEmit(UiEvent.Snackbar("Restored $restored items"))
        }
    }

    fun emptyTrashEntries(entryIds: List<String>) {
        viewModelScope.launch(safeCoroutineHandler) {
            val entries = uiState.value.activeTrash.filter { it.id in entryIds }
            val mediaNeedConfirm = entries.filter { it.isMediaStoreTrash && !trash.hasManageMediaPermission() }
            val directEntries = entries.filter { !it.isMediaStoreTrash || trash.hasManageMediaPermission() }

            if (directEntries.isNotEmpty()) {
                val freed = trash.emptyEntries(directEntries.map { it.id })
                _events.tryEmit(UiEvent.Snackbar("Freed ${Formatters.formatBytes(freed)} permanently"))
            }
            if (mediaNeedConfirm.isNotEmpty()) {
                val senders = trash.createPermanentDeleteIntentSenders(
                    mediaNeedConfirm.mapNotNull { runCatching { Uri.parse(it.uri) }.getOrNull() }
                )
                if (senders.isNotEmpty()) {
                    _events.tryEmit(
                        UiEvent.LaunchIntentSenders(
                            senders = senders,
                            pendingItems = emptyList(),
                            card = null,
                            label = "Empty trash",
                            isPermanentDelete = true,
                            entryIdsForDelete = mediaNeedConfirm.map { it.id }
                        )
                    )
                }
            }
        }
    }

    fun onPermanentDeleteConfirmedByUser(entryIds: List<String>) {
        viewModelScope.launch(safeCoroutineHandler) {
            val freed = trash.emptyEntries(entryIds)
            _events.tryEmit(UiEvent.Snackbar("Freed ${Formatters.formatBytes(freed)} permanently"))
        }
    }

    fun shrinkVideo(item: MediaItem, target: ShrinkTarget = ShrinkTarget.P1080) {
        val existing = _compressionQueue.value.firstOrNull {
            it.item.id == item.id &&
                (it.status == CompressionJobStatus.QUEUED || it.status == CompressionJobStatus.RUNNING)
        }
        if (existing != null) {
            _events.tryEmit(UiEvent.Snackbar("${item.displayName} is already in the compression queue"))
            return
        }
        val est = VideoCompressionEstimator.estimate(item, target)
        val wasBusy = _compressionQueue.value.any {
            it.status == CompressionJobStatus.RUNNING || it.status == CompressionJobStatus.QUEUED
        }
        val job = CompressionJob(
            id = "cmp_${UUID.randomUUID().toString().take(8)}",
            item = item,
            target = target,
            estimatedSavedBytes = est.estimatedSavedBytes
        )
        _compressionQueue.update { it + job }
        val activeCount = _compressionQueue.value.count {
            it.status == CompressionJobStatus.QUEUED || it.status == CompressionJobStatus.RUNNING
        }
        if (wasBusy) {
            _events.tryEmit(UiEvent.Snackbar("Queued ${item.displayName} ($activeCount in compression queue)"))
        } else {
            _events.tryEmit(UiEvent.Snackbar("Compressing ${item.displayName} to ${target.label}…"))
        }
        ensureCompressionLoopRunning()
    }

    fun shrinkVideosBatch(items: List<MediaItem>, target: ShrinkTarget? = null) {
        val videos = items.filter { it.type == MediaType.VIDEO }
        if (videos.isEmpty()) return
        val activeIds = _compressionQueue.value
            .filter { it.status == CompressionJobStatus.QUEUED || it.status == CompressionJobStatus.RUNNING }
            .map { it.item.id }
            .toSet()
        val newJobs = videos
            .filter { it.id !in activeIds }
            .map { video ->
                val chosenTarget = target ?: VideoCompressionEstimator.recommendedTarget(video)
                val est = VideoCompressionEstimator.estimate(video, chosenTarget)
                CompressionJob(
                    id = "cmp_${UUID.randomUUID().toString().take(8)}",
                    item = video,
                    target = chosenTarget,
                    estimatedSavedBytes = est.estimatedSavedBytes
                )
            }
        if (newJobs.isEmpty()) {
            _events.tryEmit(UiEvent.Snackbar("Selected videos are already in the compression queue"))
            return
        }
        _compressionQueue.update { it + newJobs }
        _events.tryEmit(
            UiEvent.Snackbar("Added ${newJobs.size} video${if (newJobs.size == 1) "" else "s"} to compression queue")
        )
        ensureCompressionLoopRunning()
    }

    fun cancelCompressionJob(jobId: String) {
        val target = _compressionQueue.value.firstOrNull { it.id == jobId } ?: return
        when (target.status) {
            CompressionJobStatus.QUEUED -> {
                _compressionQueue.update { list -> list.filterNot { it.id == jobId } }
                _events.tryEmit(UiEvent.Snackbar("Removed ${target.item.displayName} from queue"))
            }
            CompressionJobStatus.RUNNING -> {
                _compressionQueue.update { list ->
                    list.map { if (it.id == jobId) it.copy(status = CompressionJobStatus.CANCELLED) else it }
                }
                activeCompressWork?.cancel()
                _events.tryEmit(UiEvent.Snackbar("Cancelled ${target.item.displayName}"))
            }
            else -> {
                _compressionQueue.update { list -> list.filterNot { it.id == jobId } }
            }
        }
    }

    fun cancelAllQueuedCompressions() {
        _compressionQueue.update { list -> list.filterNot { it.status == CompressionJobStatus.QUEUED } }
        _events.tryEmit(UiEvent.Snackbar("Cleared waiting compression queue"))
    }

    fun dismissFailedCompression(jobId: String) {
        _compressionQueue.update { list -> list.filterNot { it.id == jobId } }
    }

    fun clearCompressionHistory() {
        CompressionHistoryStore.clear(getApplication())
        _compressedHistory.value = emptyList()
        _events.tryEmit(UiEvent.Snackbar("Cleared compressed videos history"))
    }

    private fun ensureCompressionLoopRunning() {
        if (compressionLoopJob?.isActive == true) return
        compressionLoopJob = viewModelScope.launch(safeCoroutineHandler) {
            var completedAny = false
            while (true) {
                val next = _compressionQueue.value.firstOrNull { it.status == CompressionJobStatus.QUEUED }
                    ?: break

                _compressionQueue.update { list ->
                    list.map {
                        if (it.id == next.id) it.copy(status = CompressionJobStatus.RUNNING, progress = 0f) else it
                    }
                }

                val work = async {
                    try {
                        compressor.shrinkVideo(next.item, next.target) { progress ->
                            _compressionQueue.update { list ->
                                list.map {
                                    if (it.id == next.id && it.status == CompressionJobStatus.RUNNING) {
                                        it.copy(progress = progress.coerceIn(0f, 1f))
                                    } else it
                                }
                            }
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        com.cleanspace.core.ports.ShrinkResult(
                            success = false,
                            originalBytes = next.item.sizeBytes,
                            errorMessage = t.localizedMessage ?: "Compression failed unexpectedly"
                        )
                    }
                }
                activeCompressWork = work

                val result = try {
                    work.await()
                } catch (ce: CancellationException) {
                    val wasUserCancelled = _compressionQueue.value.firstOrNull { it.id == next.id }?.status ==
                        CompressionJobStatus.CANCELLED
                    if (wasUserCancelled) {
                        _compressionQueue.update { list -> list.filterNot { it.id == next.id } }
                        continue
                    } else {
                        throw ce
                    }
                } finally {
                    activeCompressWork = null
                }

                if (result.success) {
                    completedAny = true
                    val saved = (result.originalBytes - result.shrunkBytes).coerceAtLeast(0L)
                    val now = System.currentTimeMillis()
                    val record = CompressedVideoRecord(
                        id = next.id,
                        originalItemId = next.item.id,
                        displayName = next.item.displayName,
                        targetLabel = next.target.label,
                        originalBytes = result.originalBytes,
                        shrunkBytes = result.shrunkBytes,
                        savedBytes = saved,
                        outputUri = result.outputUri.orEmpty(),
                        outputPath = result.outputPath.orEmpty(),
                        completedAtMillis = now,
                        isHdrToneMapped = result.isHdrToneMapped
                    )
                    _compressedHistory.value = CompressionHistoryStore.append(getApplication(), record)
                    _compressionQueue.update { list -> list.filterNot { it.id == next.id } }

                    // Only after playback + size verification succeeds, move original to 30-day trash
                    runCatching {
                        val trashRes = trash.moveToTrash(listOf(next.item), CleanupCard.LARGE_VIDEOS, "Shrunk video original")
                        if (trashRes.requiresUserConfirmationUris.isNotEmpty()) {
                            val senders = trash.createMediaTrashIntentSenders(
                                listOfNotNull(runCatching { Uri.parse(next.item.uri) }.getOrNull()),
                                true
                            )
                            if (senders.isNotEmpty()) {
                                _events.tryEmit(
                                    UiEvent.LaunchIntentSenders(senders, listOf(next.item), CleanupCard.LARGE_VIDEOS, "Shrunk video original")
                                )
                            }
                        }
                    }
                    val remaining = _compressionQueue.value.count { it.status == CompressionJobStatus.QUEUED }
                    val remSuffix = if (remaining > 0) " · $remaining more queued" else ""
                    _events.tryEmit(
                        UiEvent.Snackbar("Compressed ${next.item.displayName} (saved ${Formatters.formatBytes(saved)})$remSuffix")
                    )
                } else {
                    _compressionQueue.update { list ->
                        list.map {
                            if (it.id == next.id) {
                                it.copy(
                                    status = CompressionJobStatus.FAILED,
                                    errorMessage = result.errorMessage ?: "Compression failed",
                                    completedAtMillis = System.currentTimeMillis()
                                )
                            } else it
                        }
                    }
                    _events.tryEmit(
                        UiEvent.Snackbar("${next.item.displayName}: ${result.errorMessage ?: "Video shrink failed"}")
                    )
                }
            }
            if (completedAny) {
                quickScan()
            }
        }
    }

    // Setup & Cloud Test
    fun setBackupAnswer(answer: BackupAnswer) {
        viewModelScope.launch { settingsStore.setBackupAnswer(answer) }
    }

    fun startCloudTest() {
        viewModelScope.launch {
            // Pick the NEWEST eligible non-favorite photo so it sits right at the top of Google Photos / OneDrive
            val sample = uiState.value.allItemsById.values
                .filter {
                    it.type == com.cleanspace.core.model.MediaType.PHOTO &&
                        !it.isFavorite &&
                        !it.isTrashed &&
                        it.isMediaStoreIndexed
                }
                .maxByOrNull { DateAndSourceRules.effectiveDateMillis(it) }
            if (sample == null) {
                _events.tryEmit(UiEvent.Snackbar("No eligible photo found yet. Grant media permission first."))
                return@launch
            }
            _cloudTestPhoto.value = sample
            val res = trash.moveToTrash(listOf(sample), null, "Cloud sync test")
            if (res.trashedCount > 0) {
                _cloudTestBatchId.value = res.batchId
                _events.tryEmit(UiEvent.Snackbar("Moved your newest photo to trash. Tap Open Google Photos or OneDrive to check!"))
            } else if (res.requiresUserConfirmationUris.isNotEmpty()) {
                val senders = trash.createMediaTrashIntentSenders(listOf(Uri.parse(sample.uri)), true)
                _events.tryEmit(UiEvent.LaunchIntentSenders(senders, listOf(sample), null, "Cloud sync test"))
            }
        }
    }

    fun finishCloudTest(outcome: CloudTestOutcome) {
        viewModelScope.launch {
            settingsStore.setCloudTestOutcome(outcome)
            val batchId = _cloudTestBatchId.value
            if (batchId != null) {
                trash.restoreBatch(batchId)
                _cloudTestBatchId.value = null
            }
            _cloudTestPhoto.value = null
            _events.tryEmit(UiEvent.Snackbar("Test photo restored. Cloud behavior recorded."))
        }
    }

    fun completeSetup() {
        viewModelScope.launch {
            settingsStore.setSetupCompleted(true)
            _navScreen.value = AppScreen.Home
            quickScan(forceFull = true)
        }
    }

    // Settings & Utilities
    fun setSensitivity(sensitivity: Sensitivity) {
        viewModelScope.launch { settingsStore.setSensitivity(sensitivity) }
    }

    fun setIncludeHiddenFolders(include: Boolean) {
        viewModelScope.launch {
            settingsStore.setIncludeHiddenFolders(include)
            quickScan(forceFull = true)
        }
    }

    fun setMonthlyReminder(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setMonthlyReminder(enabled)
            CleanSpaceWorkScheduler.updateMonthlyReminder(getApplication(), enabled)
        }
    }

    fun togglePreventClutter(id: String) {
        viewModelScope.launch { settingsStore.toggleClutterItem(id) }
    }

    fun refreshAppStats() {
        if (_isLoadingApps.value) return
        viewModelScope.launch {
            _isLoadingApps.value = true
            _permissions.value = readPermissionSnapshot()
            runCatching {
                _appUsage.value = appStats.listAppUsage(System.currentTimeMillis())
            }
            _isLoadingApps.value = false
        }
    }

    fun clearCrashLog() {
        CrashLogStore.clear(getApplication())
        _lastCrashLog.value = null
        _events.tryEmit(UiEvent.Snackbar("Crash log cleared"))
    }

    suspend fun exportDecisionsJson(): String = backupManager.exportJson()

    fun importDecisionsJson(raw: String) {
        viewModelScope.launch {
            runCatching { backupManager.importJson(raw) }
                .onSuccess { count -> _events.tryEmit(UiEvent.Snackbar("Imported $count saved decisions")) }
                .onFailure { _events.tryEmit(UiEvent.Snackbar("Import failed: invalid file")) }
        }
    }
}
