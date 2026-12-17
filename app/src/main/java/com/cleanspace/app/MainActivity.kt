package com.cleanspace.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.outlined.Checklist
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
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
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
import com.cleanspace.core.model.MediaType
import com.cleanspace.platform.work.CleanSpaceWorkScheduler
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var notificationReviewId by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        notificationReviewId = intent.getStringExtra(CleanSpaceWorkScheduler.EXTRA_REVIEW_COMPRESSION)
    }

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
        notificationReviewId = intent.getStringExtra(CleanSpaceWorkScheduler.EXTRA_REVIEW_COMPRESSION)
        intent.removeExtra(CleanSpaceWorkScheduler.EXTRA_REVIEW_COMPRESSION)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            CleanSpaceTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val requestedReview by viewModel.compressionReview.collectAsStateWithLifecycle()
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route ?: "home"
                val snackbarHostState = remember { SnackbarHostState() }
                var adHocMomentGroup by remember { mutableStateOf<ItemGroup?>(null) }
                var activeCompareGroup by remember { mutableStateOf<ItemGroup?>(null) }
                var lastComparedGroupId by remember { mutableStateOf<String?>(null) }

                LaunchedEffect(currentRoute) {
                    val mapped = routeToAppScreen(currentRoute)
                    viewModel.onNavRouteChanged(mapped)
                    if (mapped == AppScreen.Home) {
                        adHocMomentGroup = null
                        activeCompareGroup = null
                        lastComparedGroupId = null
                    }
                }

                LaunchedEffect(Unit) {
                    viewModel.events.collect { event ->
                        when (event) {
                            is UiEvent.Snackbar -> {
                                // Never block event collection while a snackbar is visible!
                                launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    val res = snackbarHostState.showSnackbar(
                                        message = event.message,
                                        actionLabel = when {
                                            event.undoBatchId != null -> "Undo"
                                            event.reviewCompressionId != null -> "Review result"
                                            else -> null
                                        },
                                        duration = if (event.undoBatchId != null || event.reviewCompressionId != null)
                                            SnackbarDuration.Long else SnackbarDuration.Short
                                    )
                                    if (res == SnackbarResult.ActionPerformed) {
                                        event.undoBatchId?.let(viewModel::undoBatch)
                                        event.reviewCompressionId?.let(viewModel::openCompressionReview)
                                    }
                                }
                            }
                            is UiEvent.Navigate -> {
                                val targetRoute = event.screen.toNavRoute()
                                runCatching {
                                    if (event.screen == AppScreen.Home && event.popToHomeFirst) {
                                        navController.popBackStack("home", inclusive = false)
                                    } else {
                                        navController.navigate(targetRoute) {
                                            launchSingleTop = true
                                            if (event.popToHomeFirst) {
                                                popUpTo("home") { inclusive = false }
                                            } else if (event.replaceCurrent) {
                                                navController.currentDestination?.route?.let { cur ->
                                                    popUpTo(cur) { inclusive = true }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            UiEvent.NavigateBack -> {
                                adHocMomentGroup = null
                                navController.popBackStack()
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

                val showingInitialSetup = state.settingsLoaded && !state.settings.setupCompleted && currentRoute == "home"
                val isHome = currentRoute == "home" && !showingInitialSetup
                val showSelectionBar = state.settingsLoaded &&
                    !showingInitialSetup &&
                    state.selectedForRemoval.isNotEmpty() &&
                    currentRoute != "setup" &&
                    currentRoute != "trash" &&
                    !currentRoute.startsWith("compare/") &&
                    currentRoute != "compressions"

                LaunchedEffect(notificationReviewId, state.settingsLoaded) {
                    if (state.settingsLoaded) {
                        notificationReviewId?.let { recordId ->
                            viewModel.openCompressionReview(recordId)
                            notificationReviewId = null
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    CalmBackdrop()
                    if (state.settingsLoaded) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        snackbarHost = {
                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = if (isHome && !showSelectionBar) {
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
                                        val onVideoCard = currentRoute.startsWith("card/LARGE_VIDEOS")
                                        val selectedVideoItems = if (onVideoCard) state.selectedForRemoval.mapNotNull { state.allItemsById[it] }.filter { it.type == MediaType.VIDEO } else emptyList()
                                        var batchPick by remember { mutableStateOf<List<MediaItem>?>(null) }
                                        batchPick?.let { picked ->
                                            androidx.compose.material3.AlertDialog(
                                                onDismissRequest = { batchPick = null },
                                                title = { Text("Compress ${picked.size} video${if (picked.size == 1) "" else "s"}") },
                                                text = {
                                                    Column {
                                                        listOf<Pair<String, com.cleanspace.core.ports.ShrinkTarget?>>(
                                                            "Best for each video (recommended)" to null,
                                                            "Up to 1080p" to com.cleanspace.core.ports.ShrinkTarget.P1080,
                                                            "Up to 720p (smallest practical)" to com.cleanspace.core.ports.ShrinkTarget.P720
                                                        ).forEach { (label, target) ->
                                                            androidx.compose.material3.TextButton(onClick = {
                                                                viewModel.shrinkVideosBatch(picked, target)
                                                                viewModel.deselectAll(picked.map { it.id })
                                                                batchPick = null
                                                            }) { Text(label) }
                                                        }
                                                        Text("Originals are kept until you compare and choose which to keep.", style = MaterialTheme.typography.bodySmall)
                                                    }
                                                },
                                                confirmButton = {},
                                                dismissButton = { androidx.compose.material3.TextButton(onClick = { batchPick = null }) { Text("Cancel") } }
                                            )
                                        }
                                        if (onVideoCard && selectedVideoItems.isNotEmpty()) {
                                            Button(
                                                onClick = {
                                                    batchPick = selectedVideoItems
                                                },
                                                shape = RoundedCornerShape(16.dp),
                                                modifier = Modifier.weight(1f).height(50.dp)
                                            ) {
                                                Icon(Icons.Default.Compress, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Compress ${selectedVideoItems.size} video${if (selectedVideoItems.size == 1) "" else "s"}")
                                            }
                                            androidx.compose.material3.TextButton(onClick = { viewModel.openApplySheet() }) { Text("Review") }
                                        } else {
                                            Button(
                                                onClick = { viewModel.openApplySheet() },
                                                shape = RoundedCornerShape(16.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = MaterialTheme.colorScheme.primary,
                                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(50.dp)
                                            ) {
                                                Icon(
                                                    Icons.Outlined.Checklist,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    "Review ${state.selectedForRemoval.size} selected (${Formatters.formatBytes(state.selectedBytes)})"
                                                )
                                            }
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
                            if (showingInitialSetup) {
                                SetupScreen(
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
                            } else {
                                NavHost(
                                    navController = navController,
                                    startDestination = "home",
                                    enterTransition = {
                                        fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                            slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 10 }
                                    },
                                    exitTransition = {
                                        fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                                            slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 14 }
                                    },
                                    popEnterTransition = {
                                        fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                            slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 14 }
                                    },
                                    popExitTransition = {
                                        fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                                            slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 10 }
                                    }
                                ) {
                                    composable("home") {
                                        HomeScreen(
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
                                    }

                                    composable("setup") {
                                        SetupScreen(
                                            state = state,
                                            onRequestMediaPermissions = ::requestMediaPermissions,
                                            onRequestAllFilesAccess = ::openAllFilesSettings,
                                            onRequestManageMedia = ::openManageMediaSettings,
                                            onAnswerBackup = viewModel::setBackupAnswer,
                                            onStartCloudTest = viewModel::startCloudTest,
                                            onOpenCloudApp = ::openAppByPackage,
                                            onFinishCloudTest = viewModel::finishCloudTest,
                                            onFinishSetup = {
                                                viewModel.completeSetup()
                                                navController.popBackStack("home", inclusive = false)
                                            }
                                        )
                                    }

                                    composable(
                                        route = "card/{cardName}/{showSkipped}",
                                        arguments = listOf(
                                            navArgument("cardName") { type = NavType.StringType },
                                            navArgument("showSkipped") { type = NavType.BoolType }
                                        )
                                    ) { entry ->
                                        val cardName = entry.arguments?.getString("cardName").orEmpty()
                                        val card = CleanupCard.entries.firstOrNull { it.name == cardName } ?: CleanupCard.LARGE_VIDEOS
                                        val showSkipped = entry.arguments?.getBoolean("showSkipped") ?: false
                                        CardListScreen(
                                            card = card,
                                            showSkippedOnly = showSkipped,
                                            state = state,
                                            analyzer = viewModel.analyzer,
                                            onBack = { navController.popBackStack() },
                                            onNextGuidedStep = viewModel::advanceGuidedStep,
                                            onRequestAllFilesAccess = ::openAllFilesSettings,
                                            onToggleSelect = viewModel::toggleSelection,
                                            onSelectAll = viewModel::selectAll,
                                            onDeselectAll = viewModel::deselectAll,
                                            onSetDecision = viewModel::setDecision,
                                            onClearDecision = viewModel::clearDecision,
                                            onShrinkVideo = viewModel::shrinkVideo,
                                            onShrinkVideosBatch = viewModel::shrinkVideosBatch,
                                            onTrimVideo = viewModel::trimVideo,
                                            onOpenCompressions = { viewModel.navigateTo(AppScreen.Compressions) },
                                            onOpenSetGroup = { c, gid -> viewModel.navigateTo(AppScreen.SetReview(c, gid)) }
                                        )
                                    }

                                    composable(
                                        route = "set/{cardName}/{groupId}",
                                        arguments = listOf(
                                            navArgument("cardName") { type = NavType.StringType },
                                            navArgument("groupId") { type = NavType.StringType }
                                        )
                                    ) { entry ->
                                        val cardName = entry.arguments?.getString("cardName").orEmpty()
                                        val card = CleanupCard.entries.firstOrNull { it.name == cardName } ?: CleanupCard.EXACT_DUPLICATES
                                        val groupId = Uri.decode(entry.arguments?.getString("groupId").orEmpty())
                                        val liveGroups = viewModel.findGroupsForCard(card)
                                        val adHoc = adHocMomentGroup?.takeIf { it.id == groupId }
                                        SetReviewScreen(
                                            card = card,
                                            initialGroupId = groupId,
                                            liveGroups = liveGroups,
                                            adHocGroup = adHoc,
                                            lastComparedGroupId = lastComparedGroupId,
                                            onConsumedComparedGroup = { lastComparedGroupId = null },
                                            state = state,
                                            analyzer = viewModel.analyzer,
                                            onBack = {
                                                adHocMomentGroup = null
                                                activeCompareGroup = null
                                                lastComparedGroupId = null
                                                navController.popBackStack()
                                            },
                                            onNextGuidedStep = {
                                                adHocMomentGroup = null
                                                activeCompareGroup = null
                                                viewModel.advanceGuidedStep()
                                            },
                                            onJumpToCard = { targetCard ->
                                                adHocMomentGroup = null
                                                activeCompareGroup = null
                                                viewModel.jumpToCardFromCurrent(targetCard)
                                            },
                                            onOpenVideoSets = {
                                                val firstVideoGroup = viewModel.findGroupsForCard(CleanupCard.LARGE_VIDEOS).firstOrNull()
                                                if (firstVideoGroup != null) {
                                                    adHocMomentGroup = null
                                                    viewModel.navigateTo(AppScreen.SetReview(CleanupCard.LARGE_VIDEOS, firstVideoGroup.id))
                                                }
                                            },
                                            onOpenCompare = { c, g ->
                                                activeCompareGroup = g
                                                viewModel.navigateTo(AppScreen.Compare(c, g.id))
                                            },
                                            onShrinkVideo = { item, target ->
                                                viewModel.deselectAll(listOf(item.id))
                                                viewModel.shrinkVideo(item, target)
                                            },
                                            onTrimVideo = { item, startMs, endMs, target ->
                                                viewModel.deselectAll(listOf(item.id))
                                                viewModel.trimVideo(item, startMs, endMs, target)
                                            },
                                            onOpenCompressions = { viewModel.navigateTo(AppScreen.Compressions) },
                                            onConfirmSet = { g, rem ->
                                                viewModel.confirmSetDecisions(g, rem, autoNavigate = false)
                                            }
                                        )
                                    }

                                    composable(
                                        route = "compare/{cardName}/{groupId}",
                                        arguments = listOf(
                                            navArgument("cardName") { type = NavType.StringType },
                                            navArgument("groupId") { type = NavType.StringType }
                                        )
                                    ) { entry ->
                                        val cardName = entry.arguments?.getString("cardName").orEmpty()
                                        val card = CleanupCard.entries.firstOrNull { it.name == cardName } ?: CleanupCard.SIMILAR_SETS
                                        val groupId = Uri.decode(entry.arguments?.getString("groupId").orEmpty())
                                        val group = activeCompareGroup?.takeIf { it.id == groupId }
                                            ?: adHocMomentGroup?.takeIf { it.id == groupId }
                                            ?: viewModel.findGroupsForCard(card).firstOrNull { it.id == groupId }
                                        CompareScreen(
                                            group = group,
                                            state = state,
                                            onBack = {
                                                activeCompareGroup = null
                                                navController.popBackStack()
                                            },
                                            onFinishCompare = { g, rem ->
                                                activeCompareGroup = null
                                                lastComparedGroupId = g.id
                                                viewModel.confirmSetDecisions(g, rem, autoNavigate = false)
                                                navController.popBackStack()
                                            }
                                        )
                                    }

                                    composable(
                                        route = "month/{monthKey}",
                                        arguments = listOf(navArgument("monthKey") { type = NavType.StringType })
                                    ) { entry ->
                                        val monthKey = Uri.decode(entry.arguments?.getString("monthKey").orEmpty())
                                        MonthViewScreen(
                                            monthKey = monthKey,
                                            state = state,
                                            onBack = { navController.popBackStack() },
                                            onToggleSelect = viewModel::toggleSelection,
                                            onSelectAll = viewModel::selectAll,
                                            onDeselectAll = viewModel::deselectAll,
                                            onKeepAllMoment = viewModel::keepAllInMoment,
                                            onOpenMomentAsSet = { momentGroup ->
                                                adHocMomentGroup = momentGroup
                                                viewModel.navigateTo(AppScreen.SetReview(CleanupCard.SIMILAR_SETS, momentGroup.id))
                                            },
                                            onShrinkVideo = viewModel::shrinkVideo,
                                            onShrinkVideosBatch = viewModel::shrinkVideosBatch,
                                            onOpenCompressions = { viewModel.navigateTo(AppScreen.Compressions) },
                                            onMarkMonthDone = viewModel::markMonthDone
                                        )
                                    }

                                    composable(
                                        route = "browse/{initialType}/{sizeTier}/{folderPath}",
                                        arguments = listOf(
                                            navArgument("initialType") { type = NavType.StringType },
                                            navArgument("sizeTier") { type = NavType.StringType },
                                            navArgument("folderPath") { type = NavType.StringType }
                                        )
                                    ) { entry ->
                                        val raw = entry.arguments?.getString("initialType").orEmpty()
                                        val rawTier = entry.arguments?.getString("sizeTier").orEmpty()
                                        val rawFolder = Uri.decode(entry.arguments?.getString("folderPath").orEmpty())
                                        val initialType = MediaType.entries.firstOrNull { it.name == raw }
                                        val initialSizeTier = rawTier.takeIf { it.isNotBlank() && it != "NONE" }
                                        val initialFolderPath = rawFolder.takeIf { it.isNotBlank() && it != "NONE" }
                                        BrowseMediaScreen(
                                            initialType = initialType,
                                            initialSizeTier = initialSizeTier,
                                            initialFolderPath = initialFolderPath,
                                            state = state,
                                            onBack = { navController.popBackStack() },
                                            onToggleSelect = viewModel::toggleSelection,
                                            onSelectAll = viewModel::selectAll,
                                            onDeselectAll = viewModel::deselectAll,
                                            onSetDecision = viewModel::setDecision,
                                            onShrinkVideo = viewModel::shrinkVideo,
                                            onShrinkVideosBatch = viewModel::shrinkVideosBatch,
                                            onOpenCompressions = { viewModel.navigateTo(AppScreen.Compressions) }
                                        )
                                    }

                                    composable("compressions") {
                                        CompressionsScreen(
                                            state = state,
                                            requestedReviewId = requestedReview,
                                            onReviewOpened = viewModel::clearCompressionReview,
                                            onDiscardCompressedCopy = viewModel::discardCompressedCopy,
                                            onBack = { navController.popBackStack() },
                                            onCancelJob = viewModel::cancelCompressionJob,
                                            onCancelAllQueued = viewModel::cancelAllQueuedCompressions,
                                            onDismissFailed = viewModel::dismissFailedCompression,
                                            onClearHistory = viewModel::clearCompressionHistory,
                                            onKeepCompressedCopy = viewModel::keepCompressedCopy,
                                            onRestoreTrashEntry = { entryId -> viewModel.restoreTrashEntries(listOf(entryId)) },
                                            onOpenLargeVideos = { viewModel.openCard(CleanupCard.LARGE_VIDEOS) }
                                        )
                                    }

                                    composable("trash") {
                                        TrashScreen(
                                            state = state,
                                            onBack = { navController.popBackStack() },
                                            onRestoreEntries = viewModel::restoreTrashEntries,
                                            onEmptyEntries = viewModel::emptyTrashEntries
                                        )
                                    }

                                    composable("history") {
                                        HistoryScreen(
                                            state = state,
                                            onBack = { navController.popBackStack() },
                                            onUndoBatch = viewModel::undoBatch
                                        )
                                    }

                                    composable("apps") {
                                        BiggestAppsScreen(
                                            state = state,
                                            onBack = { navController.popBackStack() },
                                            onRefresh = viewModel::refreshAppStats,
                                            onRequestUsageAccess = ::openUsageAccessSettings,
                                            onOpenOwnAppInfo = { openAppInfoSettings(packageName) },
                                            onOpenAppStorage = ::openAppInfoSettings,
                                            onOpenApp = ::openAppByPackage,
                                            onUninstallApp = ::uninstallApp,
                                            onToggleKeepApp = viewModel::toggleKeepApp,
                                            onBrowseAppFolder = { folderPath ->
                                                viewModel.navigateTo(
                                                    AppScreen.BrowseMedia(initialType = null, initialFolderPath = folderPath)
                                                )
                                            }
                                        )
                                    }

                                    composable("prevent") {
                                        PreventClutterScreen(
                                            state = state,
                                            onBack = { navController.popBackStack() },
                                            onToggleItem = viewModel::togglePreventClutter,
                                            onOpenSettingsTarget = ::openClutterTarget
                                        )
                                    }

                                    composable("settings") {
                                        SettingsScreen(
                                            state = state,
                                            onBack = { navController.popBackStack() },
                                            onSetSensitivity = viewModel::setSensitivity,
                                            onSetHiddenFolders = viewModel::setIncludeHiddenFolders,
                                            onSetCrossFolderDuplicates = viewModel::setIncludeCrossFolderDuplicates,
                                            onSetMonthlyReminder = viewModel::setMonthlyReminder,
                                            onExportDecisions = { exportJsonLauncher.launch("cleanspace-decisions.json") },
                                            onImportDecisions = { importJsonLauncher.launch(arrayOf("application/json")) },
                                            onOpenCrashLog = { viewModel.navigateTo(AppScreen.CrashLog) },
                                            onOpenSetup = { viewModel.navigateTo(AppScreen.Setup) }
                                        )
                                    }

                                    composable("crashlog") {
                                        CrashLogScreen(
                                            crashLog = state.lastCrashLog,
                                            onBack = { navController.popBackStack() },
                                            onClear = viewModel::clearCrashLog
                                        )
                                    }
                                }
                            }

                            if (state.showApplySheet) {
                                ApplyConfirmationSheet(
                                    state = state,
                                    onDismiss = viewModel::closeApplySheet,
                                    onDeselectItems = viewModel::deselectAll,
                                    onClearAll = {
                                        viewModel.clearSelection()
                                        viewModel.closeApplySheet()
                                    },
                                    onCompressVideosInstead = { videos ->
                                        viewModel.shrinkVideosBatch(videos, null)
                                        viewModel.deselectAll(videos.map { it.id })
                                        if (videos.size >= state.selectedForRemoval.size) {
                                            viewModel.closeApplySheet()
                                        }
                                    },
                                    onConfirmMoveToTrash = viewModel::applySelectedToTrash
                                )
                            }
                        }
                    }
                    }
                }
            }
        }
    }

    private fun AppScreen.toNavRoute(): String = when (this) {
        AppScreen.Home -> "home"
        AppScreen.Setup -> "setup"
        is AppScreen.CardList -> "card/${card.name}/$showSkippedOnly"
        is AppScreen.SetReview -> "set/${card.name}/${Uri.encode(groupId)}"
        is AppScreen.Compare -> "compare/${card.name}/${Uri.encode(groupId)}"
        is AppScreen.MonthDetail -> "month/${Uri.encode(monthKey)}"
        is AppScreen.BrowseMedia -> "browse/${initialType?.name ?: "ALL"}/${initialSizeTier ?: "NONE"}/${Uri.encode(initialFolderPath ?: "NONE")}"
        AppScreen.Compressions -> "compressions"
        AppScreen.Trash -> "trash"
        AppScreen.History -> "history"
        AppScreen.BiggestApps -> "apps"
        AppScreen.PreventClutter -> "prevent"
        AppScreen.Settings -> "settings"
        AppScreen.CrashLog -> "crashlog"
    }

    private fun routeToAppScreen(route: String): AppScreen = when {
        route == "home" -> AppScreen.Home
        route == "setup" -> AppScreen.Setup
        route == "compressions" -> AppScreen.Compressions
        route == "trash" -> AppScreen.Trash
        route == "history" -> AppScreen.History
        route == "apps" -> AppScreen.BiggestApps
        route == "prevent" -> AppScreen.PreventClutter
        route == "settings" -> AppScreen.Settings
        route == "crashlog" -> AppScreen.CrashLog
        route.startsWith("card/") -> AppScreen.CardList(CleanupCard.LARGE_VIDEOS)
        route.startsWith("set/") -> AppScreen.SetReview(CleanupCard.EXACT_DUPLICATES, "")
        route.startsWith("compare/") -> AppScreen.Compare(CleanupCard.SIMILAR_SETS, "")
        route.startsWith("month/") -> AppScreen.MonthDetail("")
        route.startsWith("browse/") -> AppScreen.BrowseMedia(null)
        else -> AppScreen.Home
    }

    private fun requestMediaPermissions() {
        val perms = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_IMAGES)
                add(Manifest.permission.READ_MEDIA_VIDEO)
                add(Manifest.permission.ACCESS_MEDIA_LOCATION)
                add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
                add(Manifest.permission.ACCESS_MEDIA_LOCATION)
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
