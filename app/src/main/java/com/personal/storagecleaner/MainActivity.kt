package com.personal.storagecleaner

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import com.personal.storagecleaner.ui.CleanerViewModel
import com.personal.storagecleaner.ui.components.CleanSpaceLeafMark
import com.personal.storagecleaner.ui.components.ExplicitConfirmTrashDialog
import com.personal.storagecleaner.ui.components.FinalManifestDialog
import com.personal.storagecleaner.ui.components.StagingCartBar
import com.personal.storagecleaner.ui.screens.DiscoverFilter
import com.personal.storagecleaner.ui.screens.DiscoverScreen
import com.personal.storagecleaner.ui.screens.HomeOpportunityTarget
import com.personal.storagecleaner.ui.screens.HomeScreen
import com.personal.storagecleaner.ui.screens.PermissionOnboardingScreen
import com.personal.storagecleaner.ui.screens.QuestsScreen
import com.personal.storagecleaner.ui.screens.SettingsScreen
import com.personal.storagecleaner.ui.screens.TrashRestoreScreen
import com.personal.storagecleaner.ui.theme.CleanSpaceColors
import com.personal.storagecleaner.ui.theme.StorageCleanerTheme

private enum class CleanerTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Outlined.Home),
    DISCOVER("Discover", Icons.Outlined.AutoAwesome),
    TIMELINE("Timeline", Icons.Outlined.CalendarToday),
    TRASH("Trash", Icons.Outlined.DeleteOutline)
}

@UnstableApi
class MainActivity : ComponentActivity() {

    private val viewModel: CleanerViewModel by viewModels {
        CleanerViewModel.Factory((application as StorageCleanerApp).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            StorageCleanerTheme {
                StorageCleanerRoot(
                    activity = this,
                    viewModel = viewModel
                )
            }
        }
    }
}

@UnstableApi
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StorageCleanerRoot(
    activity: ComponentActivity,
    viewModel: CleanerViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current

    var hasAllFilesAccess by remember { mutableStateOf(Environment.isExternalStorageManager()) }
    var hasMediaReadAccess by remember { mutableStateOf(checkMediaReadPermissions(activity)) }
    var hasTriggeredFirstScan by remember { mutableStateOf(false) }

    var selectedTab by remember { mutableStateOf(CleanerTab.HOME) }
    var discoverFilter by remember { mutableStateOf(DiscoverFilter.ALL) }
    var showSettings by remember { mutableStateOf(false) }
    var showGate2Manifest by remember { mutableStateOf(false) }
    var showGate3Confirm by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAllFilesAccess = Environment.isExternalStorageManager()
                hasMediaReadAccess = checkMediaReadPermissions(activity)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val mediaPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasMediaReadAccess = checkMediaReadPermissions(activity)
    }

    val mediaStoreIntentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onMediaStoreIntentResult(approved = result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(state.pendingMediaStoreRequest) {
        val req = state.pendingMediaStoreRequest ?: return@LaunchedEffect
        mediaStoreIntentLauncher.launch(IntentSenderRequest.Builder(req.intentSender).build())
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    LaunchedEffect(hasAllFilesAccess, hasMediaReadAccess) {
        if (hasAllFilesAccess && hasMediaReadAccess && !hasTriggeredFirstScan) {
            hasTriggeredFirstScan = true
            viewModel.runFastScanAndAnalyze()
        }
    }

    if (!hasAllFilesAccess || !hasMediaReadAccess) {
        PermissionOnboardingScreen(
            hasAllFilesAccess = hasAllFilesAccess,
            hasMediaReadAccess = hasMediaReadAccess,
            onRequestAllFilesAccess = {
                val intent = Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:${activity.packageName}")
                )
                activity.startActivity(intent)
            },
            onRequestMediaReadAccess = {
                mediaPermLauncher.launch(
                    arrayOf(
                        Manifest.permission.READ_MEDIA_IMAGES,
                        Manifest.permission.READ_MEDIA_VIDEO,
                        Manifest.permission.POST_NOTIFICATIONS
                    )
                )
            }
        )
        return
    }

    Scaffold(
        containerColor = CleanSpaceColors.ObsidianBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CleanSpaceColors.ObsidianBg,
                    titleContentColor = CleanSpaceColors.TextPrimary
                ),
                title = {
                    if (showSettings) {
                        Text("Settings", style = MaterialTheme.typography.titleLarge)
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CleanSpaceLeafMark(size = 24.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "CleanSpace",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                },
                navigationIcon = {
                    if (showSettings) {
                        IconButton(onClick = { showSettings = false }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    if (!showSettings) {
                        IconButton(onClick = { showSettings = true }) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = "Settings",
                                tint = CleanSpaceColors.TextPrimary
                            )
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!showSettings) {
                Column(modifier = Modifier.background(CleanSpaceColors.ObsidianBg)) {
                    // GATE 1 — Persistent Bottom Staging Cart
                    StagingCartBar(
                        stagedCount = state.stagedFiles.size,
                        stagedTotalBytes = state.stagedTotalBytes,
                        onReviewAndApply = { showGate2Manifest = true },
                        onClearCart = { viewModel.clearStagingCart() }
                    )
                    HorizontalDivider(color = CleanSpaceColors.Hairline)
                    CleanSpaceBottomBar(
                        selectedTab = selectedTab,
                        onSelectTab = { tab ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedTab = tab
                            if (tab == CleanerTab.TRASH) {
                                viewModel.refreshMediaStoreTrash()
                            }
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (showSettings) {
                SettingsScreen(
                    settings = state.settings,
                    protectedPaths = state.protectedPaths,
                    onUpdateSettings = { viewModel.updateSettings(it) },
                    onAddProtectedPath = { path, label -> viewModel.addProtectedPath(path, label) },
                    onRemoveProtectedPath = { viewModel.removeProtectedPath(it) }
                )
            } else {
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "tab_transition"
                ) { tab ->
                    when (tab) {
                        CleanerTab.HOME -> HomeScreen(
                            state = state,
                            onRescan = { viewModel.runFastScanAndAnalyze() },
                            onOpenOpportunity = { target ->
                                discoverFilter = when (target) {
                                    HomeOpportunityTarget.QUICK_WINS -> DiscoverFilter.QUICK_WINS
                                    HomeOpportunityTarget.SHRINK_VIDEOS -> DiscoverFilter.SHRINK_VIDEOS
                                    HomeOpportunityTarget.REPEATED_MOMENTS -> DiscoverFilter.S23_SMART
                                    HomeOpportunityTarget.TEMPORARY_CONTENT -> DiscoverFilter.SCREENSHOTS_DOWNLOADS
                                }
                                selectedTab = CleanerTab.DISCOVER
                            },
                            onStartSmartCleanup = {
                                discoverFilter = DiscoverFilter.ALL
                                selectedTab = CleanerTab.DISCOVER
                            }
                        )

                        CleanerTab.DISCOVER -> DiscoverScreen(
                            state = state,
                            selectedFilter = discoverFilter,
                            onSelectFilter = { discoverFilter = it },
                            onStageAllVerifiedQuickWins = { viewModel.stageAllVerifiedQuickWins() },
                            onToggleStage = { viewModel.toggleStage(it) },
                            onStageFiles = { viewModel.stageFiles(it) },
                            onMarkKept = { viewModel.markFilesKept(it) },
                            onProtectForever = { viewModel.protectForever(it) },
                            onKeepCrossAlbumInBoth = { viewModel.keepCrossAlbumInBoth(it) },
                            onStartVideoShrink = { key, toneMap -> viewModel.startVideoShrink(key, toneMap) },
                            onCancelVideoShrink = { viewModel.cancelVideoShrink() },
                            onDismissVideoShrinkResult = { viewModel.dismissVideoShrinkResult() }
                        )

                        CleanerTab.TIMELINE -> QuestsScreen(
                            quests = state.quests,
                            completedMonthsCount = state.completedMonthsCount,
                            recoveredSoFarBytes = state.settings.actuallyFreedBytes,
                            sortOrder = state.timelineSortOrder,
                            openedQuest = state.openedQuest,
                            questAnalysis = state.openedQuestAnalysis,
                            isAnalyzingQuest = state.isAnalyzingQuest,
                            stagedKeys = state.stagedFileKeys,
                            onSelectSortOrder = { viewModel.selectTimelineSortOrder(it) },
                            onOpenQuest = { viewModel.openQuest(it) },
                            onCloseQuest = { viewModel.closeQuest() },
                            onToggleStage = { viewModel.toggleStage(it) },
                            onStageFiles = { viewModel.stageFiles(it) },
                            onMarkKept = { viewModel.markFilesKept(it) },
                            onProtectForever = { viewModel.protectForever(it) },
                            onArchiveReceiptForTaxes = { viewModel.archiveReceiptForTaxes(it) },
                            onJumpToVideoShrinker = {
                                discoverFilter = DiscoverFilter.SHRINK_VIDEOS
                                selectedTab = CleanerTab.DISCOVER
                            }
                        )

                        CleanerTab.TRASH -> TrashRestoreScreen(
                            state = state,
                            onRefreshTrash = { viewModel.refreshMediaStoreTrash() },
                            onRestoreHoldingItems = { viewModel.restoreHoldingItems(it) },
                            onRestoreMediaStoreUris = { viewModel.requestRestoreMediaStoreItems(it) },
                            onPermanentlyEraseHoldingItems = { viewModel.permanentlyEraseHoldingItems(it) },
                            onPermanentlyEraseMediaStoreUris = { viewModel.requestPermanentDeleteMediaStoreItems(it) }
                        )
                    }
                }
            }
        }
    }

    // GATE 2 — Final Manifest
    if (showGate2Manifest) {
        if (state.stagedFiles.isEmpty()) {
            showGate2Manifest = false
        } else {
            FinalManifestDialog(
                stagedFiles = state.stagedFiles,
                onUnstageFile = { viewModel.unstageFiles(listOf(it)) },
                onDismiss = { showGate2Manifest = false },
                onProceedToGate3 = {
                    showGate2Manifest = false
                    showGate3Confirm = true
                }
            )
        }
    }

    // GATE 3 — Explicit "Are You Sure?" Prompt
    if (showGate3Confirm) {
        ExplicitConfirmTrashDialog(
            stagedFiles = state.stagedFiles,
            onCancel = { showGate3Confirm = false },
            onConfirmMoveToTrash = {
                showGate3Confirm = false
                viewModel.executeMoveStagedToTrash()
            }
        )
    }
}

@Composable
private fun CleanSpaceBottomBar(
    selectedTab: CleanerTab,
    onSelectTab: (CleanerTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CleanerTab.entries.forEach { tab ->
            val selected = tab == selectedTab
            val tint = if (selected) CleanSpaceColors.Mint else CleanSpaceColors.TextSecondary
            Column(
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelectTab(tab) }
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = tab.label,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = tint
                )
                Box(
                    modifier = Modifier
                        .width(18.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (selected) CleanSpaceColors.Mint else CleanSpaceColors.ObsidianBg)
                )
            }
        }
    }
}

private fun checkMediaReadPermissions(activity: Activity): Boolean {
    val images = ContextCompat.checkSelfPermission(
        activity,
        Manifest.permission.READ_MEDIA_IMAGES
    ) == PackageManager.PERMISSION_GRANTED
    val video = ContextCompat.checkSelfPermission(
        activity,
        Manifest.permission.READ_MEDIA_VIDEO
    ) == PackageManager.PERMISSION_GRANTED
    return images && video
}
