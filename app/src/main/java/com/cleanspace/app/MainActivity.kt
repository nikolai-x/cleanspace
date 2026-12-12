package com.cleanspace.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.cleanspace.app.ui.AppScreen
import com.cleanspace.app.ui.CleanSpaceViewModel
import com.cleanspace.app.ui.Formatters
import com.cleanspace.app.ui.UiEvent
import com.cleanspace.app.ui.components.CalmBackdrop
import com.cleanspace.app.ui.screens.ApplyConfirmationSheet
import com.cleanspace.app.ui.screens.BiggestAppsScreen
import com.cleanspace.app.ui.screens.BrowseMediaScreen
import com.cleanspace.app.ui.screens.CardListScreen
import com.cleanspace.app.ui.screens.CompareScreen
import com.cleanspace.app.ui.screens.CompressionsScreen
import com.cleanspace.app.ui.screens.CrashLogScreen
import com.cleanspace.app.ui.screens.HistoryScreen
import com.cleanspace.app.ui.screens.HomeScreen
import com.cleanspace.app.ui.screens.MonthViewScreen
import com.cleanspace.app.ui.screens.PreventClutterScreen
import com.cleanspace.app.ui.screens.SetReviewScreen
import com.cleanspace.app.ui.screens.SettingsScreen
import com.cleanspace.app.ui.screens.SetupScreen
import com.cleanspace.app.ui.screens.TrashScreen
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.ItemGroup
import com.cleanspace.core.model.MediaItem
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: CleanSpaceViewModel by viewModels()

    private var pendingTrashQueue: MutableList<android.content.IntentSender> = mutableListOf()
    private var pendingTrashItems: List<MediaItem> = emptyList()
    private var pendingTrashCard: CleanupCard? = null
    private var pendingTrashLabel: String = ""
    private var pendingIsPermanentDelete: Boolean = false
    private var pendingDeleteEntryIds: List<String> = emptyList()

    private val mediaPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.quickScan(forceFull = true)
    }

    private val intentSenderLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            if (pendingTrashQueue.isNotEmpty()) {
                val next = pendingTrashQueue.removeAt(0)
                launchNextIntentSender(next)
            } else {
                if (pendingIsPermanentDelete) {
                    viewModel.onPermanentDeleteConfirmedByUser(pendingDeleteEntryIds)
                } else {
                    viewModel.onMediaTrashConfirmedByUser(pendingTrashItems, pendingTrashCard, pendingTrashLabel)
                }
            }
        } else {
            pendingTrashQueue.clear()
        }
    }

    private val exportJsonLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            lifecycleScope.launch {
                val json = viewModel.exportDecisionsJson()
                runCatching {
                    contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                }
            }
        }
    }

    private val importJsonLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            lifecycleScope.launch {
                val text = runCatching {
                    contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (text != null) viewModel.importDecisionsJson(text)
            }
        }
    }

    private fun launchNextIntentSender(sender: android.content.IntentSender) {
        runCatching {
            intentSenderLauncher.launch(IntentSenderRequest.Builder(sender).build())
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResumed()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            CleanSpaceTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }
                var adHocMomentGroup by remember { mutableStateOf<ItemGroup?>(null) }

                LaunchedEffect(Unit) {
                    viewModel.events.collect { event ->
                        when (event) {
                            is UiEvent.Snackbar -> {
                                // Never block event collection while a snackbar is visible!
                                launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    val res = snackbarHostState.showSnackbar(
                                        message = event.message,
                                        actionLabel = if (event.undoBatchId != null) "Undo" else null,
                                        duration = if (event.undoBatchId != null) SnackbarDuration.Long else SnackbarDuration.Short
                                    )
                                    if (res == SnackbarResult.ActionPerformed && event.undoBatchId != null) {
                                        viewModel.undoBatch(event.undoBatchId)
                                    }
                                }
                            }
                            is UiEvent.LaunchIntentSenders -> {
                                if (event.senders.isNotEmpty()) {
                                    pendingTrashItems = event.pendingItems
                                    pendingTrashCard = event.card
                                    pendingTrashLabel = event.label
                                    pendingIsPermanentDelete = event.isPermanentDelete
                                    pendingDeleteEntryIds = event.entryIdsForDelete
                                    pendingTrashQueue = event.senders.drop(1).toMutableList()
                                    launchNextIntentSender(event.senders.first())
                                }
                            }
                        }
                    }
                }

                BackHandler(enabled = state.screen != AppScreen.Home && state.screen != AppScreen.Setup) {
                    adHocMomentGroup = null
                    viewModel.navigateBack()
                }

                val showSelectionBar = state.selectedForRemoval.isNotEmpty() &&
                    state.screen !is AppScreen.Setup &&
                    state.screen !is AppScreen.Trash &&
                    state.screen !is AppScreen.Compare &&
                    state.screen !is AppScreen.Compressions

                Box(modifier = Modifier.fillMaxSize()) {
                    CalmBackdrop()
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        snackbarHost = {
                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = if (state.screen == AppScreen.Home && !showSelectionBar) {
                                    Modifier.padding(bottom = 86.dp)
                                } else {
                                    Modifier
                                }
                            )
                        },
                        bottomBar = {
                            if (showSelectionBar) {
                                Surface(
                                    color = CleanSpaceTheme.extended.panelMid.copy(alpha = 0.96f),
                                    border = BorderStroke(1.dp, CleanSpaceTheme.extended.glassBorderBright),
                                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                                    shadowElevation = 12.dp
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .navigationBarsPadding()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { viewModel.openApplySheet() },
                                            shape = RoundedCornerShape(16.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFFA94D58),
                                                contentColor = Color(0xFFFFF5F6)
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(50.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.DeleteOutline,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                "Trash ${state.selectedForRemoval.size} (${Formatters.formatBytes(state.selectedBytes)})"
                                            )
                                        }
                                        IconButton(onClick = viewModel::clearSelection) {
                                            Icon(Icons.Default.Close, contentDescription = "Clear selection", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    ) { outerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(outerPadding)
                    ) {
                        when (val screen = state.screen) {
                            AppScreen.Setup -> SetupScreen(
                                state = state,
                                onRequestMediaPermissions = ::requestMediaPermissions,
                                onRequestAllFilesAccess = ::openAllFilesSettings,
                                onRequestManageMedia = ::openManageMediaSettings,
                                onAnswerBackup = viewModel::setBackupAnswer,
                                onStartCloudTest = viewModel::startCloudTest,
                                onOpenCloudApp = ::openAppByPackage,
                                onFinishCloudTest = viewModel::finishCloudTest,
                                onFinishSetup = viewModel::completeSetup
                            )

                            AppScreen.Home -> HomeScreen(
                                state = state,
                                hasSelectionBar = showSelectionBar,
                                onSelectTab = viewModel::setHomeTab,
                                onFullRescan = { viewModel.quickScan(forceFull = true) },
                                onContinueGuided = viewModel::continueGuidedPath,
                                onOpenCard = viewModel::openCard,
                                onOpenMonth = { key -> viewModel.navigateTo(AppScreen.MonthDetail(key)) },
                                onToggleMonthSort = viewModel::toggleMonthSort,
                                onToggleNewOnly = viewModel::toggleNewSinceLastCleanup,
                                onRequestMediaPermissions = ::requestMediaPermissions,
                                onRequestAllFilesAccess = ::openAllFilesSettings,
                                onNavigate = viewModel::navigateTo
                            )

                            is AppScreen.CardList -> CardListScreen(
                                card = screen.card,
                                showSkippedOnly = screen.showSkippedOnly,
                                state = state,
                                analyzer = viewModel.analyzer,
                                onBack = { viewModel.navigateBack() },
                                onNextGuidedStep = viewModel::advanceGuidedStep,
                                onRequestAllFilesAccess = ::openAllFilesSettings,
                                onToggleSelect = viewModel::toggleSelection,
                                onSelectAll = viewModel::selectAll,
                                onDeselectAll = viewModel::deselectAll,
                                onSetDecision = viewModel::setDecision,
                                onClearDecision = viewModel::clearDecision,
                                onShrinkVideo = viewModel::shrinkVideo,
                                onShrinkVideosBatch = viewModel::shrinkVideosBatch,
                                onOpenCompressions = { viewModel.navigateTo(AppScreen.Compressions) },
                                onOpenSetGroup = { c, gid -> viewModel.navigateTo(AppScreen.SetReview(c, gid)) }
                            )

                            is AppScreen.SetReview -> {
                                val groups = viewModel.findGroupsForCard(screen.card)
                                val group = adHocMomentGroup?.takeIf { it.id == screen.groupId }
                                    ?: groups.firstOrNull { it.id == screen.groupId }
                                val idx = groups.indexOfFirst { it.id == screen.groupId }
                                SetReviewScreen(
                                    card = screen.card,
                                    group = group,
                                    groupIndex = idx,
                                    totalGroups = groups.size,
                                    state = state,
                                    onBack = {
                                        adHocMomentGroup = null
                                        viewModel.navigateBack()
                                    },
                                    onSkipSet = {
                                        adHocMomentGroup = null
                                        val next = groups.getOrNull(idx + 1)
                                        if (next != null) {
                                            viewModel.replaceSetReview(screen.card, next.id)
                                        } else {
                                            viewModel.navigateBack()
                                        }
                                    },
                                    onNextGuidedStep = {
                                        adHocMomentGroup = null
                                        viewModel.advanceGuidedStep()
                                    },
                                    onJumpToCard = { targetCard ->
                                        adHocMomentGroup = null
                                        viewModel.jumpToCardFromCurrent(targetCard)
                                    },
                                    onOpenCompare = { c, gid -> viewModel.navigateTo(AppScreen.Compare(c, gid)) },
                                    onConfirmSet = { g, rem ->
                                        adHocMomentGroup = null
                                        viewModel.confirmSetDecisions(g, rem)
                                    }
                                )
                            }

                            is AppScreen.Compare -> {
                                val group = adHocMomentGroup?.takeIf { it.id == screen.groupId }
                                    ?: viewModel.findGroupsForCard(screen.card).firstOrNull { it.id == screen.groupId }
                                CompareScreen(
                                    group = group,
                                    state = state,
                                    onBack = { viewModel.navigateBack() },
                                    onFinishCompare = { g, rem ->
                                        viewModel.confirmSetDecisions(g, rem)
                                        viewModel.navigateBack()
                                    }
                                )
                            }

                            is AppScreen.MonthDetail -> MonthViewScreen(
                                monthKey = screen.monthKey,
                                state = state,
                                onBack = { viewModel.navigateBack() },
                                onToggleSelect = viewModel::toggleSelection,
                                onSelectAll = viewModel::selectAll,
                                onKeepAllMoment = viewModel::keepAllInMoment,
                                onOpenMomentAsSet = { momentGroup ->
                                    adHocMomentGroup = momentGroup
                                    viewModel.navigateTo(AppScreen.SetReview(CleanupCard.SIMILAR_SETS, momentGroup.id))
                                },
                                onMarkMonthDone = viewModel::markMonthDone
                            )

                            is AppScreen.BrowseMedia -> BrowseMediaScreen(
                                initialType = screen.initialType,
                                state = state,
                                onBack = { viewModel.navigateBack() },
                                onToggleSelect = viewModel::toggleSelection,
                                onSelectAll = viewModel::selectAll,
                                onDeselectAll = viewModel::deselectAll,
                                onSetDecision = viewModel::setDecision,
                                onShrinkVideo = viewModel::shrinkVideo,
                                onShrinkVideosBatch = viewModel::shrinkVideosBatch,
                                onOpenCompressions = { viewModel.navigateTo(AppScreen.Compressions) }
                            )

                            AppScreen.Compressions -> CompressionsScreen(
                                state = state,
                                onBack = { viewModel.navigateBack() },
                                onCancelJob = viewModel::cancelCompressionJob,
                                onCancelAllQueued = viewModel::cancelAllQueuedCompressions,
                                onDismissFailed = viewModel::dismissFailedCompression,
                                onClearHistory = viewModel::clearCompressionHistory,
                                onOpenLargeVideos = { viewModel.openCard(CleanupCard.LARGE_VIDEOS) }
                            )

                            AppScreen.Trash -> TrashScreen(
                                state = state,
                                onBack = { viewModel.navigateBack() },
                                onRestoreEntries = viewModel::restoreTrashEntries,
                                onEmptyEntries = viewModel::emptyTrashEntries
                            )

                            AppScreen.History -> HistoryScreen(
                                state = state,
                                onBack = { viewModel.navigateBack() },
                                onUndoBatch = viewModel::undoBatch
                            )

                            AppScreen.BiggestApps -> BiggestAppsScreen(
                                state = state,
                                onBack = { viewModel.navigateBack() },
                                onRefresh = viewModel::refreshAppStats,
                                onRequestUsageAccess = ::openUsageAccessSettings,
                                onOpenOwnAppInfo = { openAppInfoSettings(packageName) },
                                onOpenAppStorage = ::openAppInfoSettings,
                                onOpenApp = ::openAppByPackage,
                                onUninstallApp = ::uninstallApp
                            )

                            AppScreen.PreventClutter -> PreventClutterScreen(
                                state = state,
                                onBack = { viewModel.navigateBack() },
                                onToggleItem = viewModel::togglePreventClutter,
                                onOpenSettingsTarget = ::openClutterTarget
                            )

                            AppScreen.Settings -> SettingsScreen(
                                state = state,
                                onBack = { viewModel.navigateBack() },
                                onSetSensitivity = viewModel::setSensitivity,
                                onSetHiddenFolders = viewModel::setIncludeHiddenFolders,
                                onSetMonthlyReminder = viewModel::setMonthlyReminder,
                                onExportDecisions = { exportJsonLauncher.launch("cleanspace-decisions.json") },
                                onImportDecisions = { importJsonLauncher.launch(arrayOf("application/json")) },
                                onOpenCrashLog = { viewModel.navigateTo(AppScreen.CrashLog) },
                                onOpenSetup = { viewModel.navigateTo(AppScreen.Setup) }
                            )

                            AppScreen.CrashLog -> CrashLogScreen(
                                crashLog = state.lastCrashLog,
                                onBack = { viewModel.navigateBack() },
                                onClear = viewModel::clearCrashLog
                            )
                        }

                        if (state.showApplySheet) {
                            ApplyConfirmationSheet(
                                state = state,
                                onDismiss = viewModel::closeApplySheet,
                                onConfirmMoveToTrash = viewModel::applySelectedToTrash
                            )
                        }
                    }
                }
                }
            }
        }
    }

    private fun requestMediaPermissions() {
        val perms = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_IMAGES)
                add(Manifest.permission.READ_MEDIA_VIDEO)
                add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
        mediaPermissionsLauncher.launch(perms.toTypedArray())
    }

    private fun openAllFilesSettings() {
        runCatching {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }.onFailure {
            startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        }
    }

    private fun openManageMediaSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                startActivity(
                    Intent(
                        Settings.ACTION_REQUEST_MANAGE_MEDIA,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        }
    }

    private fun openUsageAccessSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
    }

    private fun openAppInfoSettings(pkg: String) {
        runCatching {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
            )
        }
    }

    private fun uninstallApp(pkg: String) {
        runCatching {
            startActivity(
                Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg"))
            )
        }.onFailure {
            openAppInfoSettings(pkg)
        }
    }

    private fun openAppByPackage(pkg: String) {
        val intent = packageManager.getLaunchIntentForPackage(pkg)
            ?: Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
        runCatching { startActivity(intent) }
    }

    private fun openClutterTarget(targetAction: String) {
        val intent = when (targetAction) {
            "APP_WHATSAPP" -> packageManager.getLaunchIntentForPackage("com.whatsapp")
            "APP_TELEGRAM" -> packageManager.getLaunchIntentForPackage("org.telegram.messenger")
            "APP_PLAY_STORE" -> packageManager.getLaunchIntentForPackage("com.android.vending")
            "APP_PHOTOS" -> packageManager.getLaunchIntentForPackage("com.google.android.apps.photos")
            "STORAGE_SETTINGS" -> Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
            else -> Intent(Settings.ACTION_SETTINGS)
        } ?: Intent(Settings.ACTION_SETTINGS)
        runCatching { startActivity(intent) }
    }
}
