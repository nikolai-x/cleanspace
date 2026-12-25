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
import java.io.File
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

typealias CompressionJobStatus = com.cleanspace.platform.compressor.CompressionJobStatus
typealias CompressionJob = com.cleanspace.platform.compressor.CompressionJobRecord
typealias CompressedVideoRecord = com.cleanspace.platform.compressor.CompressedVideoRecord

/** Marks trash batches made by "Keep smaller copy", so their undo can also remove the copy. Stored in the database. */
private const val KEPT_COPY_LABEL = "Shrunk video original"

sealed interface AppScreen {
    data object Setup : AppScreen
    data object Home : AppScreen
    data class CardList(val card: CleanupCard, val showSkippedOnly: Boolean = false) : AppScreen
    data class SetReview(val card: CleanupCard, val groupId: String) : AppScreen
    data class Compare(val card: CleanupCard, val groupId: String) : AppScreen
    data class MonthDetail(val monthKey: String) : AppScreen
    data class BrowseMedia(
        val initialType: MediaType? = null,
        val initialSizeTier: String? = null,
        val initialFolderPath: String? = null,
        val initialSource: String? = null
    ) : AppScreen
    /** The folder view; null is the start with all folders. */
    data class Folders(val path: String? = null) : AppScreen
    data object Compressions : AppScreen
    data object Trash : AppScreen
    data object History : AppScreen
    data object BiggestApps : AppScreen
    data object PreventClutter : AppScreen
    data object Settings : AppScreen
    data object CrashLog : AppScreen
}

class CleanSpaceViewModel(application: Application) : AndroidViewModel(application) {
    val db = CleanSpaceDatabase.getInstance(application)
    val settingsStore = SettingsStore(application)
    val mediaLibrary = AndroidMediaLibrary(application)
    val analyzer = AndroidAnalyzer(application)
    val trash = AndroidTrash(application, db)
    val compressor = AndroidCompressor(application)
    val compressionStore = CompressionQueueStore.getInstance(application)
    val appStats = AndroidAppStats(application)
    val backupManager = DecisionBackupManager(db, settingsStore)
    private val analysisCache = AnalysisCache(java.io.File(application.filesDir, "analysis-cache.json"))
    private val analysisToCache = MutableStateFlow<AnalysisState?>(null)

    private val _navScreen = MutableStateFlow<AppScreen>(AppScreen.Home)
    private val _homeTab = MutableStateFlow(0)
    private val _isScanning = MutableStateFlow(false)
    private val _selectedIds = MutableStateFlow<Set<String>>(emptySet())
    private val _showApplySheet = MutableStateFlow(false)
    private val _newOnly = MutableStateFlow(false)
    private val _cloudTestPhoto = MutableStateFlow<MediaItem?>(null)
    private val _cloudTestBatchId = MutableStateFlow<String?>(null)
    private val _appUsage = MutableStateFlow<List<com.cleanspace.core.model.AppUsageInfo>>(emptyList())
    private val _keptAppPackages = MutableStateFlow(loadKeptApps(application))
    private val _isLoadingApps = MutableStateFlow(false)
    private val _guidedQueue = MutableStateFlow<List<CleanupCard>>(emptyList())
    private val _guidedIndex = MutableStateFlow(-1)
    private val _monthSort = MutableStateFlow(com.cleanspace.core.rules.MediaSort.NEWEST)
    private val _permissions = MutableStateFlow(readPermissionSnapshot())
    private val _lastScanError = MutableStateFlow<String?>(null)
    private val _lastCrashLog = MutableStateFlow(CrashLogStore.readLastCrash(application))
    private val scanRequests = Channel<Unit>(Channel.CONFLATED)
    private val pendingFullScan = AtomicBoolean(false)
    private val _compressionReview = MutableStateFlow<String?>(null)
    val compressionReview = _compressionReview.asStateFlow()

    private val safeCoroutineHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable is CancellationException) return@CoroutineExceptionHandler
        CrashLogStore.recordProblem("Background task", throwable)
        _lastCrashLog.value = CrashLogStore.readLastCrash(getApplication())
        _events.tryEmit(
            UiEvent.Snackbar("Something went wrong: ${throwable.localizedMessage ?: throwable.javaClass.simpleName}")
        )
    }

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 16)
    val events = _events.asSharedFlow()

    private val libraryFlow = combine(
        db.mediaItemDao().observeAll().conflate().map { rows -> rows.map { it.toCore() } },
        db.decisionDao().observeAll().map { rows -> rows.associate { it.itemId to it.toCore() } },
        db.progressDao().observeMonthStatus().map { rows ->
            rows.filter { it.isDone }.map { it.monthKey }.toSet()
        }.distinctUntilChanged()
    ) { items, decisions, doneMonths -> LibraryBundle(items, decisions, doneMonths) }.conflate()

    private val cleanupHistoryFlow = combine(
        db.trashEntryDao().observeActive().map { rows -> rows.map { it.toCore() } },
        db.batchDao().observeAll().map { rows -> rows.map { it.toCore() } },
        db.trashEntryDao().observePermanentlyFreedBytes()
    ) { trash, batches, freedBytes -> CleanupHistory(trash, batches, freedBytes) }
        .flowOn(Dispatchers.Default)

    private data class LibraryBundle(
        val items: List<MediaItem>,
        val decisions: Map<String, Decision>,
        val doneMonths: Set<String>
    )

    private data class CleanupHistory(
        val activeTrash: List<TrashEntry>,
        val batches: List<Batch>,
        val freedBytes: Long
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
        val includeCrossFolderDuplicates: Boolean,
        val lastCleanupCompletedMillis: Long?
    )

    private data class AnalysisState(
        val loaded: Boolean = false,
        val bundle: LibraryBundle = LibraryBundle(emptyList(), emptyMap(), emptySet()),
        val itemsById: Map<String, MediaItem> = emptyMap(),
        val snapshot: AnalysisSnapshot? = null,
        /** True while the start screen shows the saved result from the last session. */
        val fromCache: Boolean = false
    )

    @Volatile
    private var lastGoodSnapshot: AnalysisSnapshot? = null
    @Volatile
    private var lastAnalysisFinishedAtMs: Long = 0L

    // Hot, eagerly shared analysis StateFlow so tab switches, navigation, and clicks NEVER wait
    // for Room queries or DetectionEngine.analyzeLibrary(), even after returning from background.
    // Includes cooldown throttling during background analysis bursts + never overwrites a valid
    // snapshot with null (eliminates "everything drops to 0" flicker and reduces heap churn).
    private val freshAnalysis = combine(
        libraryFlow,
        settingsStore.settings.map {
            AnalysisKey(
                it.sensitivity,
                it.includeHiddenFolders,
                it.includeCrossFolderDuplicates,
                it.lastCleanupCompletedMillis
            )
        }.distinctUntilChanged(),
        _appUsage,
        _newOnly
    ) { bundle, key, apps, newOnly ->
        val elapsedSinceLast = android.os.SystemClock.elapsedRealtime() - lastAnalysisFinishedAtMs
        // During rapid background DB writes, coalesce bursts to avoid continuous GC/OOM churn
        if (lastGoodSnapshot != null && elapsedSinceLast in 0L..2_200L && bundle.items.size > 500) {
            delay((2_200L - elapsedSinceLast).coerceIn(150L, 2_200L))
        }

        android.os.Trace.beginSection("CleanSpace analyze library")
        val computed = try {
            DetectionEngine.analyzeLibrary(
                allItems = bundle.items,
                decisions = bundle.decisions,
                doneMonths = bundle.doneMonths,
                appUsage = apps,
                sensitivity = key.sensitivity,
                isFullFlavor = BuildConfig.IS_FULL_FLAVOR,
                includeHiddenFolders = key.includeHiddenFolders,
                includeCrossFolderDuplicates = key.includeCrossFolderDuplicates,
                nowMillis = System.currentTimeMillis(),
                onlyNewSinceMillis = if (newOnly) key.lastCleanupCompletedMillis else null
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (error: Exception) {
            CrashLogStore.recordProblem("Analyze library", error)
            null
        } finally {
            android.os.Trace.endSection()
        }

        val safeSnap = if (computed != null) {
            lastGoodSnapshot = computed
            computed
        } else {
            lastGoodSnapshot
        }
        lastAnalysisFinishedAtMs = android.os.SystemClock.elapsedRealtime()

        AnalysisState(
            loaded = true,
            bundle = bundle,
            itemsById = bundle.items.associateBy { it.id },
            snapshot = safeSnap
        ).also { if (computed != null) analysisToCache.value = it }
    }

    private val analysisState: StateFlow<AnalysisState> = flow {
        // Show the last result at once; the fresh analysis below replaces it when it is ready.
        analysisCache.read()?.let { cached ->
            lastGoodSnapshot = cached.snapshot
            // Keep the app list too, so the first fresh analysis does not briefly show no apps.
            if (_appUsage.value.isEmpty()) _appUsage.value = cached.snapshot.appUsageItems
            emit(
                AnalysisState(
                    loaded = true,
                    bundle = LibraryBundle(cached.items, cached.decisions.associateBy { it.itemId }, cached.doneMonths),
                    itemsById = cached.items.associateBy { it.id },
                    snapshot = cached.snapshot,
                    fromCache = true
                )
            )
        }
        emitAll(freshAnalysis)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, AnalysisState())

    private val settingsState: StateFlow<Pair<CleanSpaceSettings, Boolean>> = settingsStore.settings
        .map { it to true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, CleanSpaceSettings() to false)

    private val extraBundleFlow = combine(
        _newOnly,
        combine(compressionStore.queue, compressionStore.history) { queue, history -> queue to history },
        _monthSort,
        cleanupHistoryFlow,
        combine(
            db.mediaItemDao().observePendingAnalysisCount(),
            db.mediaItemDao().observeTotalMediaCount(),
            _permissions,
            _lastScanError,
            _isLoadingApps
        ) { pending, total, perms, scanErr, loadingApps ->
            StatusMeta(pending, total, perms, scanErr, loadingApps)
        }
    ) { newOnly, (queue, history), newest, cleanupHistory, status ->
        ExtraBundle(newOnly, queue, history, newest, cleanupHistory, status)
    }

    val uiState: StateFlow<CleanSpaceUiState> = combine(
        analysisState,
        settingsState,
        uiControlsFlow,
        extraBundleFlow,
        combine(
            _cloudTestPhoto,
            _cloudTestBatchId,
            _guidedQueue,
            _guidedIndex,
            combine(_lastCrashLog, _keptAppPackages) { crash, kept -> crash to kept }
        ) { p, b, gq, gi, (crash, kept) ->
            CloudAndGuided(p, b, gq, gi, crash, kept)
        }
    ) { analysis, (settings, loaded), controls, extra, cg ->
        val bundle = analysis.bundle
        val itemsById = analysis.itemsById
        val snap = analysis.snapshot
        val resolvedScreen = if (loaded && !settings.setupCompleted && controls.screen == AppScreen.Home) {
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
            ShrinkProgressState(it.item.id, "${it.item.displayName} (${it.targetLabel})", it.progress)
        }
        val perms = extra.status.perms
        CleanSpaceUiState(
            screen = resolvedScreen,
            settingsLoaded = loaded,
            isLibraryLoaded = analysis.loaded,
            homeTab = controls.homeTab,
            isScanning = controls.isScanning,
            settings = settings,
            allItemsById = itemsById,
            decisions = bundle.decisions,
            snapshot = snap,
            selectedForRemoval = controls.selected.filterTo(LinkedHashSet()) { it in itemsById },
            activeTrash = extra.cleanupHistory.activeTrash,
            batches = extra.cleanupHistory.batches,
            permanentlyFreedBytes = extra.cleanupHistory.freedBytes,
            showApplySheet = controls.showApplySheet,
            newSinceLastCleanupOnly = extra.newOnly,
            shrinkProgress = activeProgress,
            compressionQueue = extra.compressionQueue,
            compressedHistory = extra.compressedHistory,
            keptAppPackages = cg.keptAppPackages,
            cloudTestPhoto = cg.cloudPhoto,
            cloudTestTrashedBatchId = cg.cloudBatch,
            lastCrashLog = cg.lastCrashLog,
            monthSort = extra.monthSort,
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
        val lastCrashLog: String?,
        val keptAppPackages: Set<String>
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
        val monthSort: com.cleanspace.core.rules.MediaSort,
        val cleanupHistory: CleanupHistory,
        val status: StatusMeta
    )

    init {
        // Save the latest analysis a moment after it settles, for an instant start next time.
        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            analysisToCache.collectLatest { state ->
                val snapshot = state?.snapshot ?: return@collectLatest
                delay(3_000L)
                analysisCache.write(
                    CachedAnalysis(
                        savedAtMillis = System.currentTimeMillis(),
                        snapshot = snapshot,
                        items = AnalysisCache.referencedItems(snapshot, state.itemsById),
                        decisions = state.bundle.decisions.values.toList(),
                        doneMonths = state.bundle.doneMonths
                    )
                )
            }
        }
        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            if (CrashLogStore.recordSystemExits(application)) {
                _lastCrashLog.value = CrashLogStore.readLastCrash(application)
            }
        }
        val perms = readPermissionSnapshot()
        _permissions.value = perms
        if (perms.hasAnyScanPermission) {
            quickScan(forceFull = false)
        }
        if (BuildConfig.IS_FULL_FLAVOR) {
            refreshAppStats()
        }
        // Automatically resume any queued video compressions persisted across app/process restarts
        if (compressionStore.nextQueuedJob() != null) {
            CleanSpaceWorkScheduler.enqueueVideoCompression(application)
        }
        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            for (request in scanRequests) {
                runScan(pendingFullScan.getAndSet(false))
            }
        }
        viewModelScope.launch(safeCoroutineHandler) {
            var knownIds = compressionStore.history.value.mapTo(HashSet()) { it.id }
            compressionStore.history.collect { history ->
                val latest = history.firstOrNull()
                if (latest != null && latest.id !in knownIds) {
                    _events.tryEmit(UiEvent.Snackbar("Smaller copy ready", reviewCompressionId = latest.id))
                }
                knownIds = history.mapTo(HashSet()) { it.id }
            }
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

        viewModelScope.launch(safeCoroutineHandler) { trash.runMaintenance() }
        _lastCrashLog.value = CrashLogStore.readLastCrash(getApplication())

        val gainedScanAccess = (!prev.hasMediaPermission && next.hasMediaPermission) ||
            (!prev.hasPartialMediaOnly && next.hasPartialMediaOnly) ||
            (!prev.hasAllFilesPermission && next.hasAllFilesPermission)

        if (gainedScanAccess) {
            quickScan(forceFull = true)
        } else if (next.hasAnyScanPermission && analysisState.value.loaded && analysisState.value.itemsById.isEmpty() && !_isScanning.value) {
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
        if (forceFull) pendingFullScan.set(true)
        scanRequests.trySend(Unit)
    }

    private suspend fun runScan(forceFull: Boolean) {
        _isScanning.value = true
        _lastScanError.value = null
        android.os.Trace.beginAsyncSection("CleanSpace scan", 1)

        try {
            val perms = readPermissionSnapshot()
            _permissions.value = perms
            if (!perms.hasAnyScanPermission) return
            val settings = settingsStore.settings.first()
            val dao = db.mediaItemDao()
            val doFullScan = forceFull || settings.lastScanEpochSeconds <= 0L || !dao.hasItems()
            val existing = if (doFullScan) dao.getAll() else emptyList()
            val sinceSec = if (doFullScan) 0L else settings.lastScanEpochSeconds
            val scanStartedSec = System.currentTimeMillis() / 1000L
            val earlyIds = mutableSetOf<String>()
            val showEarlyResults = existing.isEmpty() && doFullScan
            val scanned = mediaLibrary.scanIncremental(
                sinceEpochSeconds = sinceSec,
                includeAllFiles = BuildConfig.IS_FULL_FLAVOR,
                includeHiddenFolders = settings.includeHiddenFolders
            ) { batch ->
                if (showEarlyResults) {
                    batch.chunked(500).forEach { dao.upsertAll(it.map { item -> item.toEntity() }) }
                    earlyIds += batch.map { it.id }
                }
            }
            _lastScanError.value = mediaLibrary.lastScanError
            mediaLibrary.lastScanError?.let { CrashLogStore.recordProblem("Scan", message = it) }

            // An incremental walk can see an indexed path whose MediaStore row was unchanged.
            val alreadyIndexedPaths = if (doFullScan) emptySet() else scanned.asSequence()
                .filter { !it.isMediaStoreIndexed && it.path.isNotBlank() }
                .map { it.path }.toList().chunked(400)
                .flatMap { dao.getIndexedPaths(it) }.toSet()
            val current = scanned.filter { it.isMediaStoreIndexed || it.path !in alreadyIndexedPaths }
            val fresh = current.filterNot { it.id in earlyIds }

            val previousById = if (doFullScan) existing.associateBy { it.id } else fresh.map { it.id }
                .chunked(400).flatMap { dao.getByIds(it) }.associateBy { it.id }
            val merged = fresh.mapNotNull { item ->
                val old = previousById[item.id]
                val updated = if (old != null && old.sizeBytes == item.sizeBytes && old.dateModifiedMillis == item.dateModifiedMillis) {
                    item.copy(
                        cameraMake = old.cameraMake,
                        cameraModel = old.cameraModel,
                        partialHash = old.partialHash,
                        fullSha256 = old.fullSha256,
                        dHash = old.dHash,
                        videoMidDHash = old.videoMidDHash,
                        videoEndDHash = old.videoEndDHash,
                        sharpness = old.sharpness,
                        meanBrightness = old.meanBrightness,
                        brightPixelRatio = old.brightPixelRatio,
                        edgeDensity = old.edgeDensity,
                        videoDarkOrBlurryFrames = old.videoDarkOrBlurryFrames,
                        videoFrameDiffMean = old.videoFrameDiffMean,
                        videoIsShaky = old.videoIsShaky,
                        analysisFailed = old.analysisFailed
                    )
                } else mediaLibrary.addCameraMetadata(item)
                updated.toEntity().takeUnless { it == old }
            }

            val app = getApplication<Application>()
            val canReadImages = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
                app, Manifest.permission.READ_MEDIA_IMAGES
            ) == PackageManager.PERMISSION_GRANTED
            val canReadVideos = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
                app, Manifest.permission.READ_MEDIA_VIDEO
            ) == PackageManager.PERMISSION_GRANTED
            db.withTransaction {
                merged.chunked(500).forEach { dao.upsertAll(it) }
                if (doFullScan && current.isNotEmpty() && mediaLibrary.lastScanError == null) {
                    val scannedIds = current.mapTo(HashSet(current.size)) { it.id }
                    existing.asSequence()
                        .filter { !it.isTrashed && it.id !in scannedIds }
                        .filter {
                            when {
                                !it.isMediaStoreIndexed -> perms.hasAllFilesPermission
                                it.type == MediaType.PHOTO.name -> canReadImages
                                else -> canReadVideos
                            }
                        }
                        .map { it.id }.toList().chunked(400)
                        .forEach { dao.deleteByIds(it) }
                }
            }
            if (mediaLibrary.lastScanError == null) settingsStore.setLastScanEpochSeconds(scanStartedSec)
            if (current.isNotEmpty() || existing.isNotEmpty()) {
                CleanSpaceWorkScheduler.scheduleChargingAnalysis(getApplication(), requireCharging = false)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            CrashLogStore.recordProblem("Scan", error)
            _lastScanError.value = error.message ?: error.javaClass.simpleName
        } finally {
            android.os.Trace.endAsyncSection("CleanSpace scan", 1)
            _isScanning.value = false
            runCatching { readPermissionSnapshot() }.onSuccess { _permissions.value = it }
        }
    }

    fun openCompressionReview(recordId: String) {
        _compressionReview.value = recordId
        navigateTo(AppScreen.Compressions)
    }

    fun clearCompressionReview() {
        _compressionReview.value = null
    }

    fun clearSelection() {
        _selectedIds.value = emptySet()
    }

    fun onNavRouteChanged(screen: AppScreen) {
        _navScreen.value = screen
        if (screen == AppScreen.Home) {
            _guidedQueue.value = emptyList()
            _guidedIndex.value = -1
        }
        if (screen == AppScreen.BiggestApps) {
            refreshAppStats()
        }
    }

    fun navigateTo(screen: AppScreen) {
        if (_navScreen.value != screen) {
            _events.tryEmit(UiEvent.Navigate(screen))
            viewModelScope.launch(safeCoroutineHandler) {
                runCatching { settingsStore.setLastSessionRoute(screen.toString()) }
            }
            if (screen == AppScreen.BiggestApps) {
                refreshAppStats()
            }
        }
    }

    fun navigateBack(): Boolean {
        _events.tryEmit(UiEvent.NavigateBack)
        return true
    }

    fun replaceSetReview(card: CleanupCard, groupId: String) {
        _events.tryEmit(UiEvent.Navigate(AppScreen.SetReview(card, groupId), replaceCurrent = true))
    }

    fun setHomeTab(tab: Int) {
        _homeTab.value = tab
    }

    fun setMonthSort(sort: com.cleanspace.core.rules.MediaSort) {
        _monthSort.value = sort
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
            openCardReplacingCurrent(orderedCards.first(), popToHomeFirst = true)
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
            openCardReplacingCurrent(queue[nextIdx], popToHomeFirst = true)
        } else {
            _guidedQueue.value = emptyList()
            _guidedIndex.value = -1
            _events.tryEmit(UiEvent.Navigate(AppScreen.Home, popToHomeFirst = true))
            _events.tryEmit(UiEvent.Snackbar("Guided cleanup pass complete!"))
        }
    }

    private fun openCardReplacingCurrent(card: CleanupCard, popToHomeFirst: Boolean = true) {
        val target = when (card.reviewViewType()) {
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
        _events.tryEmit(UiEvent.Navigate(target, replaceCurrent = !popToHomeFirst, popToHomeFirst = popToHomeFirst))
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
        openCardReplacingCurrent(card, popToHomeFirst = true)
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

    fun confirmSetDecisions(
        group: ItemGroup,
        removedIds: Set<String>,
        autoNavigate: Boolean = false
    ) {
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
            if (autoNavigate) {
                val groups = findGroupsForCard(group.card)
                val idx = groups.indexOfFirst { it.id == group.id }
                val next = groups.getOrNull(idx + 1)
                if (next != null) {
                    replaceSetReview(group.card, next.id)
                } else {
                    navigateBack()
                }
            }
        }
    }

    fun openApplySheet() {
        _showApplySheet.value = true
    }

    fun closeApplySheet() {
        _showApplySheet.value = false
    }

    /** Moves the selected files to the trash, or only [only] when a single file is trashed from its preview. */
    fun applySelectedToTrash(only: Set<String>? = null) {
        _showApplySheet.value = false
        viewModelScope.launch(safeCoroutineHandler) {
            val state = uiState.value
            val requestedIds = only ?: state.selectedForRemoval
            val requested = requestedIds.mapNotNull { state.allItemsById[it] }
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
                .filter { g -> g.members.any { it.itemId in requestedIds } }
                .flatMap { g -> g.members.map { it.itemId } }
                .toSet()
            val toVerify = (requestedIds + groupMateIds).mapNotNull { state.allItemsById[it] }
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
            // Undoing "Keep smaller copy" also has to take the copy out of the gallery again.
            if (trash.batchLabel(batchId) == KEPT_COPY_LABEL) {
                val originals = trash.listActiveTrash().filter { it.batchId == batchId }
                val record = compressionStore.history.value.firstOrNull { !it.isPrivateCopy && originals.any(it::isOriginalIn) }
                if (record != null) {
                    undoKeepCompressedCopy(record.id)
                    return@launch
                }
            }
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
            // Skip anything that was restored or deleted in the gallery since it was listed here.
            trash.reconcileMediaTrash()
            val requested = entryIds.toHashSet()
            val entries = trash.listActiveTrash().filter { it.id in requested }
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
            trash.emptyEntries(entryIds)
            // Returning from Android's dialog may already have cleared these entries.
            val freed = trash.permanentlyDeletedBytes(entryIds)
            _events.tryEmit(UiEvent.Snackbar("Freed ${Formatters.formatBytes(freed)} permanently"))
        }
    }

    fun shrinkVideo(item: MediaItem, target: ShrinkTarget = ShrinkTarget.P1080) {
        val wasBusy = compressionStore.queue.value.any {
            it.status == CompressionJobStatus.RUNNING || it.status == CompressionJobStatus.QUEUED
        }
        val added = compressionStore.enqueue(item, target)
        if (added == null) {
            _events.tryEmit(UiEvent.Snackbar("${item.displayName} is already in the compression queue"))
            return
        }
        val activeCount = compressionStore.queue.value.count {
            it.status == CompressionJobStatus.QUEUED || it.status == CompressionJobStatus.RUNNING
        }
        if (wasBusy) {
            _events.tryEmit(UiEvent.Snackbar("Queued ${item.displayName} ($activeCount in compression queue)"))
        } else {
            _events.tryEmit(UiEvent.Snackbar("Compressing ${item.displayName} in background…"))
        }
        CleanSpaceWorkScheduler.enqueueVideoCompression(getApplication())
    }

    fun trimVideo(
        item: MediaItem,
        startMs: Long,
        endMs: Long,
        target: ShrinkTarget = ShrinkTarget.ORIGINAL
    ) {
        val wasBusy = compressionStore.queue.value.any {
            it.status == CompressionJobStatus.RUNNING || it.status == CompressionJobStatus.QUEUED
        }
        val added = compressionStore.enqueueTrim(item, startMs, endMs, target)
        if (added == null) {
            _events.tryEmit(UiEvent.Snackbar("${item.displayName} is already in the video queue"))
            return
        }
        if (wasBusy) {
            _events.tryEmit(UiEvent.Snackbar("Queued trim for ${item.displayName}"))
        } else {
            _events.tryEmit(UiEvent.Snackbar("Trimming ${item.displayName} in background…"))
        }
        CleanSpaceWorkScheduler.enqueueVideoCompression(getApplication())
    }

    fun shrinkVideosBatch(items: List<MediaItem>, target: ShrinkTarget? = null) {
        val videos = items.filter { it.type == MediaType.VIDEO }
        if (videos.isEmpty()) return
        val newJobs = compressionStore.enqueueBatch(videos, target)
        if (newJobs.isEmpty()) {
            _events.tryEmit(UiEvent.Snackbar("Selected videos are already in the compression queue"))
            return
        }
        _events.tryEmit(
            UiEvent.Snackbar("Queued ${newJobs.size} video${if (newJobs.size == 1) "" else "s"} for background compression")
        )
        CleanSpaceWorkScheduler.enqueueVideoCompression(getApplication())
    }

    fun cancelCompressionJob(jobId: String) {
        val cancelled = compressionStore.cancelJob(jobId) ?: return
        val msg = when (cancelled.status) {
            CompressionJobStatus.QUEUED -> "Removed ${cancelled.item.displayName} from queue"
            CompressionJobStatus.RUNNING -> "Cancelled ${cancelled.item.displayName}"
            else -> "Dismissed ${cancelled.item.displayName}"
        }
        _events.tryEmit(UiEvent.Snackbar(msg))
    }

    fun cancelAllQueuedCompressions() {
        compressionStore.clearQueued()
        _events.tryEmit(UiEvent.Snackbar("Cleared waiting compression queue"))
    }

    fun dismissFailedCompression(jobId: String) {
        compressionStore.removeJob(jobId)
    }

    fun clearCompressionHistory() {
        val undecided = compressionStore.clearHistory()
        _events.tryEmit(
            UiEvent.Snackbar(
                if (undecided == 0) "Cleared compressed videos history"
                else "History cleared. Still listed: $undecided not in your gallery yet."
            )
        )
    }

    private val comparisonActionMutex = Mutex()

    fun keepCompressedCopy(recordId: String) = trashComparedCopy(recordId, discardOutput = false)

    /** Keeps several smaller copies; each runs the same checks as a single keep, one after another. */
    fun keepAllCompressedCopies(recordIds: List<String>) = recordIds.forEach { keepCompressedCopy(it) }

    fun discardCompressedCopy(recordId: String) = trashComparedCopy(recordId, discardOutput = true)

    /** Adds a private copy to the gallery and leaves the original, if there is one, as it is. */
    fun saveCompressedCopyToGallery(recordId: String) {
        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            comparisonActionMutex.withLock {
                val record = compressionStore.history.value.firstOrNull { it.id == recordId } ?: return@launch
                val original = record.originalItem ?: return@launch
                val copy = record.outputItem?.takeIf { record.privateCopyExists() } ?: return@launch
                if (placeReviewedCopy(record, original, copy)) {
                    _events.tryEmit(UiEvent.Snackbar("Smaller copy saved to your gallery"))
                }
            }
        }
    }

    /**
     * Reverses "Keep smaller copy": first brings the original back and checks it, and only then moves the
     * smaller copy to trash. Also continues here after Android's own restore confirmation.
     */
    fun undoKeepCompressedCopy(recordId: String) {
        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            comparisonActionMutex.withLock { undoKeep(recordId) }
        }
    }

    private suspend fun undoKeep(recordId: String) {
        val record = compressionStore.history.value.firstOrNull { it.id == recordId } ?: return
        val original = record.originalItem ?: return
        // Picks up anything the user or Android restored or deleted outside the app.
        trash.reconcileMediaTrash()
        val entry = trash.listActiveTrash().firstOrNull(record::isOriginalIn)
        if (record.replacedInPlace) {
            val restored = entry != null && trash.restoreEntries(listOf(entry.id)) == 1
            _events.tryEmit(
                UiEvent.Snackbar(
                    if (restored) "Original restored to its place in the gallery"
                    else "Could not restore the original right now. It is still in the trash."
                )
            )
            return
        }
        if (entry != null && trash.restoreEntries(listOf(entry.id)) == 0) {
            val senders = if (entry.isMediaStoreTrash) {
                trash.createMediaTrashIntentSenders(listOf(Uri.parse(entry.uri)), toTrash = false)
            } else emptyList()
            _events.tryEmit(
                if (senders.isEmpty()) UiEvent.Snackbar("Could not restore the original. Nothing was changed.")
                else UiEvent.LaunchIntentSenders(
                    senders = senders,
                    pendingItems = emptyList(),
                    card = null,
                    label = "",
                    undoKeepRecordId = record.id
                )
            )
            return
        }

        val restored = mediaLibrary.verifyItems(listOf(original))[original.id]
        if (restored?.existsAndReadable != true || restored.currentSizeBytes != original.sizeBytes) {
            _events.tryEmit(UiEvent.Snackbar("The original is no longer available, so the smaller copy was kept."))
            return
        }

        val current = mediaLibrary.readPublishedVideo(Uri.parse(record.outputUri))?.takeUnless { it.isTrashed }
        if (current == null) {
            _events.tryEmit(UiEvent.Snackbar("Original restored"))
            return
        }
        val copy = (record.outputItem ?: current).copy(isFavorite = current.isFavorite)
        val plan = SafetyEngine.verifyBeforeTrash(
            requestedRemovals = listOf(copy),
            decisions = uiState.value.decisions,
            groups = emptyList(),
            verifications = mediaLibrary.verifyItems(listOf(copy))
        )
        if (plan.approvedToTrash.isEmpty()) {
            val reason = plan.skipped.firstOrNull()?.reason ?: "Safety check failed"
            _events.tryEmit(UiEvent.Snackbar("Original restored. Smaller copy kept too: $reason"))
            return
        }
        val label = "Smaller video copy"
        val result = trash.moveToTrash(plan.approvedToTrash, CleanupCard.LARGE_VIDEOS, label)
        if (result.trashedCount > 0) {
            deselectAll(listOf(copy.id))
            _events.tryEmit(UiEvent.Snackbar("Original restored. Smaller copy moved to 30-day trash."))
            return
        }
        val senders = trash.createMediaTrashIntentSenders(
            result.requiresUserConfirmationUris.map(Uri::parse), toTrash = true
        )
        _events.tryEmit(
            if (senders.isEmpty()) UiEvent.Snackbar("Original restored. The smaller copy could not be moved to trash.")
            else UiEvent.LaunchIntentSenders(senders, plan.approvedToTrash, CleanupCard.LARGE_VIDEOS, label)
        )
    }

    private fun trashComparedCopy(recordId: String, discardOutput: Boolean) {
        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            comparisonActionMutex.withLock {
                val record = compressionStore.history.value.firstOrNull { it.id == recordId } ?: return@launch
                val original = record.originalItem ?: return@launch
                val state = uiState.value
                val currentOriginal = state.allItemsById[original.id]
                val uri = Uri.parse(record.outputUri)
                val output = mediaLibrary.readPublishedVideo(uri)
                    ?: record.outputItem
                    ?: state.allItemsById.values.firstOrNull { record.outputPath.isNotBlank() && it.path == record.outputPath }
                val isSeparate = uri != Uri.parse(original.uri) &&
                    (record.outputPath.isBlank() || record.outputPath != original.path) &&
                    (output == null || output.id != original.id)
                val keeper = if (discardOutput) original else record.outputItem
                val otherIsReadable = if (keeper != null) {
                    val verification = mediaLibrary.verifyItems(listOf(keeper))[keeper.id]
                    verification?.existsAndReadable == true &&
                        verification.currentSizeBytes == keeper.sizeBytes &&
                        verification.currentModifiedMillis == keeper.dateModifiedMillis
                } else runCatching {
                    getApplication<Application>().contentResolver.openFileDescriptor(uri, "r")?.use {
                        it.statSize == record.shrunkBytes && it.statSize > 0
                    } == true
                }.getOrDefault(false)

                val candidate = if (discardOutput) {
                    val snapshot = record.outputItem ?: output
                    snapshot?.takeIf { it.sizeBytes == record.shrunkBytes && output != null }
                        ?.copy(isFavorite = output?.isFavorite == true)
                } else currentOriginal?.takeUnless { it.isTrashed }?.let { original.copy(isFavorite = it.isFavorite) }

                if (!isSeparate || !otherIsReadable || candidate == null) {
                    _events.tryEmit(UiEvent.Snackbar("Both copies must be available and unchanged to move one to trash."))
                    return@launch
                }

                val plan = SafetyEngine.verifyBeforeTrash(
                    requestedRemovals = listOf(candidate),
                    decisions = state.decisions,
                    groups = emptyList(),
                    verifications = mediaLibrary.verifyItems(listOf(candidate))
                )
                if (plan.approvedToTrash.isEmpty()) {
                    val reason = plan.skipped.firstOrNull()?.reason ?: "Safety check failed"
                    _events.tryEmit(UiEvent.Snackbar("Copy kept. $reason"))
                    return@launch
                }

                if (!discardOutput) {
                    if (output == null || output.isTrashed || output.sizeBytes != record.shrunkBytes) {
                        _events.tryEmit(UiEvent.Snackbar("Could not verify the smaller copy. Original kept."))
                        return@launch
                    }
                    if (trash.canReplaceOriginal(original) && File(output.path).isFile) {
                        replaceInPlace(record, candidate, output)
                        return@launch
                    }
                    if (!placeReviewedCopy(record, original, output)) return@launch
                    val fresh = if (original.isMediaStoreIndexed) {
                        mediaLibrary.readPublishedVideo(Uri.parse(original.uri))
                    } else candidate
                    val stillApproved = fresh?.let {
                        SafetyEngine.verifyBeforeTrash(
                            requestedRemovals = listOf(original.copy(isFavorite = it.isFavorite)),
                            decisions = uiState.value.decisions,
                            groups = emptyList(),
                            verifications = mediaLibrary.verifyItems(listOf(original))
                        ).approvedToTrash.isNotEmpty()
                    } == true
                    if (!stillApproved) {
                        _events.tryEmit(UiEvent.Snackbar("Smaller copy moved. The original changed and was kept."))
                        return@launch
                    }
                }

                val label = if (discardOutput) "Smaller video copy" else KEPT_COPY_LABEL
                val card = CleanupCard.LARGE_VIDEOS
                val result = trash.moveToTrash(plan.approvedToTrash, card, label)
                if (result.trashedCount > 0) {
                    deselectAll(listOf(candidate.id))
                    val message = if (discardOutput) "Smaller copy moved to 30-day trash"
                        else "Smaller copy kept as a new file, so your gallery may show it first. Original moved to 30-day trash."
                    _events.tryEmit(UiEvent.Snackbar(message, result.batchId))
                } else if (result.requiresUserConfirmationUris.isNotEmpty()) {
                    val senders = trash.createMediaTrashIntentSenders(result.requiresUserConfirmationUris.map(Uri::parse), toTrash = true)
                    if (senders.isNotEmpty()) {
                        _events.tryEmit(UiEvent.LaunchIntentSenders(senders, listOf(candidate), card, label))
                    } else {
                        _events.tryEmit(UiEvent.Snackbar("Could not request Android's confirmation. Both copies kept."))
                    }
                } else {
                    _events.tryEmit(UiEvent.Snackbar("Could not move copy to trash"))
                }
            }
        }
    }

    /** Keeps the smaller copy inside the original's own gallery entry, so it cannot move in any gallery. */
    private suspend fun replaceInPlace(record: CompressedVideoRecord, original: MediaItem, copy: MediaItem) {
        val originalUri = Uri.parse(original.uri)
        val addedBefore = mediaLibrary.dateAddedSeconds(originalUri)
        val replacement = try {
            trash.replaceOriginal(record, original, copy, CleanupCard.LARGE_VIDEOS, KEPT_COPY_LABEL)
        } catch (error: Exception) {
            CrashLogStore.recordProblem("Replace original", error)
            _events.tryEmit(UiEvent.Snackbar("Could not replace the original. It was kept."))
            return
        }
        db.mediaItemDao().upsertAll(listOf(replacement.item.toEntity()))
        deselectAll(listOf(original.id, copy.id))
        val addedAfter = mediaLibrary.dateAddedSeconds(originalUri)
        if (addedAfter != addedBefore) {
            CrashLogStore.recordProblem("Gallery position", message = "date added is $addedAfter instead of $addedBefore after replacing")
        }
        // The same bytes are now in the original's entry, so the separate copy is no longer needed.
        if (record.isPrivateCopy) {
            File(copy.path).delete()
        } else if (!copy.isFavorite && uiState.value.decisions[copy.id]?.state != DecisionState.PROTECTED &&
            runCatching { getApplication<Application>().contentResolver.delete(Uri.parse(copy.uri), null, null) == 1 }.getOrDefault(false)
        ) {
            db.mediaItemDao().deleteByIds(listOf(copy.id))
        }
        CleanSpaceWorkScheduler.scheduleChargingAnalysis(getApplication(), requireCharging = false)
        _events.tryEmit(UiEvent.Snackbar("Smaller copy kept in the same place. Original moved to 30-day trash.", replacement.batchId))
    }

    private suspend fun placeReviewedCopy(
        record: CompressedVideoRecord,
        original: MediaItem,
        staged: MediaItem
    ): Boolean {
        val resolver = getApplication<Application>().contentResolver
        val placement = try {
            mediaLibrary.placeVideoBesideOriginal(original, staged, record.originalDateAddedSeconds)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            CrashLogStore.recordProblem("Move smaller copy", error)
            _events.tryEmit(UiEvent.Snackbar("Could not move the smaller copy to the original folder. Original kept."))
            return false
        }

        val moved = placement.item
        if (!compressionStore.recordOutputPlacement(record.id, moved)) {
            if (placement.copiedAcrossFolders) runCatching { resolver.delete(Uri.parse(moved.uri), null, null) }
            _events.tryEmit(UiEvent.Snackbar("Could not save the comparison update. Original kept."))
            return false
        }
        db.mediaItemDao().upsertAll(listOf(moved.toEntity()))
        CleanSpaceWorkScheduler.scheduleChargingAnalysis(getApplication(), requireCharging = false)

        if (record.isPrivateCopy) {
            // Nothing refers to the private file any more; if this fails, the next compression cleans it up.
            File(staged.path).delete()
        } else if (placement.copiedAcrossFolders) {
            val current = mediaLibrary.readPublishedVideo(Uri.parse(staged.uri))
            val protected = current?.isFavorite == true ||
                uiState.value.decisions[staged.id]?.state == DecisionState.PROTECTED
            val removed = current == null || (!protected &&
                current.sizeBytes == staged.sizeBytes &&
                current.dateModifiedMillis == staged.dateModifiedMillis &&
                runCatching { resolver.delete(Uri.parse(staged.uri), null, null) == 1 }.getOrDefault(false))
            if (!removed) {
                _events.tryEmit(UiEvent.Snackbar("The smaller copy is in the original folder. The original and the staging copy were kept."))
                return false
            }
            db.mediaItemDao().deleteByIds(listOf(staged.id))
            deselectAll(listOf(staged.id))
        }

        val verification = mediaLibrary.verifyItems(listOf(moved))[moved.id]
        val ready = verification?.existsAndReadable == true && verification.currentSizeBytes == record.shrunkBytes
        if (!ready) {
            _events.tryEmit(UiEvent.Snackbar("Could not verify the smaller copy in the original folder. Original kept."))
            return false
        }
        deselectAll(listOf(moved.id))
        return true
    }

    // Setup & Cloud Test
    fun setBackupAnswer(answer: BackupAnswer) {
        viewModelScope.launch(safeCoroutineHandler) { settingsStore.setBackupAnswer(answer) }
    }

    fun startCloudTest() {
        viewModelScope.launch(safeCoroutineHandler) {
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
        viewModelScope.launch(safeCoroutineHandler) {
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
        viewModelScope.launch(safeCoroutineHandler) {
            settingsStore.setSetupCompleted(true)
            _navScreen.value = AppScreen.Home
            quickScan(forceFull = true)
        }
    }

    // Settings & Utilities
    fun setSensitivity(sensitivity: Sensitivity) {
        viewModelScope.launch(safeCoroutineHandler) { settingsStore.setSensitivity(sensitivity) }
    }

    fun setIncludeHiddenFolders(include: Boolean) {
        viewModelScope.launch(safeCoroutineHandler) {
            settingsStore.setIncludeHiddenFolders(include)
            quickScan(forceFull = true)
        }
    }

    fun setIncludeCrossFolderDuplicates(include: Boolean) {
        viewModelScope.launch(safeCoroutineHandler) {
            settingsStore.setIncludeCrossFolderDuplicates(include)
        }
    }

    fun setMonthlyReminder(enabled: Boolean) {
        viewModelScope.launch(safeCoroutineHandler) {
            settingsStore.setMonthlyReminder(enabled)
            CleanSpaceWorkScheduler.updateMonthlyReminder(getApplication(), enabled)
        }
    }

    fun togglePreventClutter(id: String) {
        viewModelScope.launch(safeCoroutineHandler) { settingsStore.toggleClutterItem(id) }
    }

    fun refreshAppStats() {
        if (_isLoadingApps.value) return
        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            _isLoadingApps.value = true
            try {
                _permissions.value = readPermissionSnapshot()
                runCatching {
                    _appUsage.value = appStats.listAppUsage(System.currentTimeMillis())
                }
            } finally {
                _isLoadingApps.value = false
            }
        }
    }

    fun clearCrashLog() {
        CrashLogStore.clear(getApplication())
        _lastCrashLog.value = null
        _events.tryEmit(UiEvent.Snackbar("Problem log cleared"))
    }

    fun toggleKeepApp(packageName: String, appName: String) {
        val next = _keptAppPackages.value.toMutableSet()
        val nowKept = if (packageName in next) {
            next.remove(packageName)
            false
        } else {
            next.add(packageName)
            true
        }
        _keptAppPackages.value = next
        saveKeptApps(getApplication(), next)
        _events.tryEmit(
            UiEvent.Snackbar(if (nowKept) "Marked $appName as kept" else "Moved $appName back to review")
        )
    }

    private fun loadKeptApps(app: Application): Set<String> = runCatching {
        val file = java.io.File(app.filesDir, "kept_apps.txt")
        if (!file.exists()) emptySet()
        else file.readLines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }.getOrDefault(emptySet())

    private fun saveKeptApps(app: Application, packages: Set<String>) {
        runCatching {
            val file = java.io.File(app.filesDir, "kept_apps.txt")
            file.writeText(packages.sorted().joinToString("\n"))
        }
    }

    suspend fun exportDecisionsJson(): String = backupManager.exportJson()

    fun importDecisionsJson(raw: String) {
        viewModelScope.launch(safeCoroutineHandler) {
            runCatching { backupManager.importJson(raw) }
                .onSuccess { count -> _events.tryEmit(UiEvent.Snackbar("Imported $count saved decisions")) }
                .onFailure { _events.tryEmit(UiEvent.Snackbar("Import failed: invalid file")) }
        }
    }
}
