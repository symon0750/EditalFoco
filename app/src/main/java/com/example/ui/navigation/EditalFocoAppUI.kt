package com.example.ui.navigation

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.domain.DateUtils
import com.example.domain.SessionContext
import com.example.ui.components.SimpleReviewSheet
import com.example.ui.components.StartSessionSheet
import com.example.ui.screens.FocusBlockerScreen
import com.example.ui.screens.FocusScreen
import com.example.ui.screens.MetricsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.focus.PostSessionSheet
import com.example.ui.screens.planner.PlannerScreen
import com.example.ui.viewmodel.MainViewModel

object Routes {
    const val FOCUS = "focus"
    const val PLANNER = "planner"
    const val METRICS = "metrics"
    const val SETTINGS = "settings"
    const val BLOCKER = "blocker"
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val primaryTabs = listOf(
    NavTab(Routes.FOCUS, "Foco", Icons.Rounded.Timer, Icons.Outlined.Timer),
    NavTab(Routes.PLANNER, "Estudos", Icons.Rounded.MenuBook, Icons.Outlined.MenuBook),
    NavTab(Routes.METRICS, "Métricas", Icons.Rounded.BarChart, Icons.Outlined.BarChart),
    NavTab(Routes.SETTINGS, "Configurações", Icons.Rounded.Settings, Icons.Outlined.Settings),
)

@Composable
fun EditalFocoAppUI(
    viewModel: MainViewModel,
    initialTabOverride: String? = null,
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val pomodoroState by viewModel.pomodoroState.collectAsStateWithLifecycle()
    val subjects by viewModel.subjects.collectAsStateWithLifecycle()
    val allTopics by viewModel.allTopics.collectAsStateWithLifecycle()
    val activityTypes by viewModel.activityTypes.collectAsStateWithLifecycle()
    val activeCycleItems by viewModel.activeCycleItems.collectAsStateWithLifecycle()
    val activeScheduleBlocks by viewModel.activeScheduleBlocks.collectAsStateWithLifecycle()
    val pendingReviewsCount by viewModel.pendingReviewsTodayCount.collectAsStateWithLifecycle()
    val pendingPostSummary by viewModel.pendingPostSummarySession.collectAsStateWithLifecycle()
    val pendingReviewSessionUid by viewModel.pendingReviewSessionUid.collectAsStateWithLifecycle()
    val reviewMigrationState by viewModel.reviewMigrationState.collectAsStateWithLifecycle()

    var startSheetInitialContext by remember { mutableStateOf<SessionContext?>(null) }
    var plannerInitialSection by remember { mutableIntStateOf(0) }
    var postSummaryReviewTarget by remember { mutableStateOf<Pair<Long, Long>?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Graceful regardless of choice */ }

    fun maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(initialTabOverride) {
        when (initialTabOverride) {
            "focus" -> navController.navigate(Routes.FOCUS) { launchSingleTop = true }
            "reviews" -> {
                plannerInitialSection = 3
                navController.navigate(Routes.PLANNER) { launchSingleTop = true }
            }
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showPrimaryNav = primaryTabs.any { it.route == currentRoute }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val startWithContextAndNavigate: (SessionContext) -> Unit = { ctx ->
        maybeRequestNotificationPermission()
        viewModel.startSessionWithContext(ctx)
        navigateToTab(Routes.FOCUS)
    }

    val openStartSheetPreFilled: (SessionContext?) -> Unit = { ctx ->
        startSheetInitialContext = ctx ?: pomodoroState.context
    }

    val todayDow = DateUtils.currentDayOfWeekIso()
    val todayScheduleBlocks = remember(activeScheduleBlocks, todayDow) {
        activeScheduleBlocks.filter { it.dayOfWeek == todayDow }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showPrimaryNav && !useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        primaryTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${tab.route}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (showPrimaryNav && useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        primaryTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_${tab.route}"),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.FOCUS,
                    ) {
                        composable(Routes.FOCUS) {
                            FocusScreen(
                                state = pomodoroState,
                                timerTickFlow = viewModel.timerTick,
                                settings = settings,
                                pendingReviewsCount = pendingReviewsCount,
                                elapsedFocusedSecondsProvider = { viewModel.currentElapsedFocusedSeconds() },
                                onSelectMode = { viewModel.selectTimerMode(it) },
                                onConfirmModeSwitch = { viewModel.confirmModeSwitch(it) },
                                onTogglePlayPause = {
                                    maybeRequestNotificationPermission()
                                    viewModel.toggleTimerPlayPause()
                                },
                                onSkipIdleOrBreak = { viewModel.skipTimerStage() },
                                onConfirmSkipFocus = { viewModel.confirmSkipFocus() },
                                onConfirmStop = { viewModel.stopTimer() },
                                onOpenStartSessionSheet = openStartSheetPreFilled,
                                onSaveTimerSettings = { cfg -> viewModel.updatePomodoroConfig(cfg) },
                                onRestoreTimerDefaults = { viewModel.restoreSuggestedDefaults() },
                                onOpenStudies = {
                                    plannerInitialSection = if (pendingReviewsCount > 0) 3 else 0
                                    navigateToTab(Routes.PLANNER)
                                },
                                onDismissBanner = { viewModel.dismissFinishedBanner() },
                            )
                        }

                        composable(Routes.PLANNER) {
                            PlannerScreen(
                                viewModel = viewModel,
                                initialSectionIndex = plannerInitialSection,
                            )
                        }

                        composable(Routes.METRICS) {
                            MetricsScreen(viewModel = viewModel)
                        }

                        composable(Routes.SETTINGS) {
                            SettingsScreen(
                                viewModel = viewModel,
                                onOpenBlocker = { navController.navigate(Routes.BLOCKER) },
                            )
                        }

                        composable(Routes.BLOCKER) {
                            FocusBlockerScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                }
            }
        }
    }

    startSheetInitialContext?.let { initialCtx ->
        val pendingReviewTasks by remember(viewModel) {
            viewModel.observePendingReviewTasks()
        }.collectAsStateWithLifecycle(initialValue = emptyList())
        StartSessionSheet(
            initialContext = initialCtx,
            subjects = subjects,
            topics = allTopics,
            activityTypes = activityTypes,
            activeCycleItems = activeCycleItems,
            todayScheduleBlocks = todayScheduleBlocks,
            pendingReviewTasks = pendingReviewTasks,
            onApplyContext = { viewModel.updateSessionContext(it) },
            onStartFocus = startWithContextAndNavigate,
            onDismiss = { startSheetInitialContext = null },
        )
    }

    pendingPostSummary?.let { session ->
        val reviewRequested = !pendingReviewSessionUid.isNullOrBlank() &&
            pendingReviewSessionUid == session.sessionUid
        PostSessionSheet(
            session = session,
            reviewRequested = reviewRequested,
            onSaveAndComplete = { notes ->
                viewModel.concludePostSummary(session.id, notes)
            },
            onTemporaryClose = {
                viewModel.suppressPostSummaryTemporarily(session.id)
            },
            onDismissPermanently = {
                viewModel.dismissPostSummaryPermanently(session.id)
            },
            onScheduleReviews = { topicId, sessionId ->
                postSummaryReviewTarget = topicId to sessionId
            },
        )
    }

    postSummaryReviewTarget?.let { (topicId, sessionId) ->
        val subjectId = allTopics.find { it.id == topicId }?.subjectId
        SimpleReviewSheet(
            subjects = subjects,
            topics = allTopics,
            observePendingDueDays = viewModel::observePendingDueDaysForTopic,
            migrationState = reviewMigrationState,
            onRetryMigration = { viewModel.retryReviewIntervalsMigration() },
            initialSubjectId = subjectId,
            initialTopicId = topicId,
            onSaveTopicIntervals = { tId, intervals ->
                viewModel.updateTopicReviewIntervals(tId, intervals)
            },
            onConfirmSave = { tId, drafts ->
                viewModel.saveSelectedReviews(tId, drafts, sourceSessionId = sessionId) {
                    viewModel.clearPendingReviewRequest()
                    postSummaryReviewTarget = null
                }
            },
            onDismiss = { postSummaryReviewTarget = null },
        )
    }
}
