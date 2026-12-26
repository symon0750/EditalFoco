package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.PomodoroConfig
import com.example.domain.PomodoroState
import com.example.domain.PomodoroTick
import com.example.domain.SessionContext
import com.example.domain.SessionMode
import com.example.domain.TimerStatus
import com.example.domain.UserSettings
import com.example.ui.screens.focus.ConfirmModeSwitchDialog
import com.example.ui.screens.focus.ConfirmSkipFocusDialog
import com.example.ui.screens.focus.ConfirmStopDialog
import com.example.ui.screens.focus.DailyGoalDialog
import com.example.ui.screens.focus.FocusTimerSection
import com.example.ui.screens.focus.FocusTodaySummarySection
import com.example.ui.screens.focus.TimerSettingsSheet
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FocusScreen(
    state: PomodoroState,
    settings: UserSettings,
    pendingReviewsCount: Int,
    elapsedFocusedSecondsProvider: () -> Int,
    onSelectMode: (SessionMode) -> Unit,
    onConfirmModeSwitch: (SessionMode) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipIdleOrBreak: () -> Unit,
    onConfirmSkipFocus: () -> Unit,
    onConfirmStop: () -> Unit,
    onOpenStartSessionSheet: (SessionContext?) -> Unit,
    onSaveTimerSettings: (PomodoroConfig) -> Unit,
    onRestoreTimerDefaults: () -> Unit,
    onOpenStudies: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier,
    timerTickFlow: StateFlow<PomodoroTick>? = null,
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val modes = remember { listOf(SessionMode.FOCUS, SessionMode.SHORT_BREAK, SessionMode.LONG_BREAK) }

    val isRunning = state.status == TimerStatus.RUNNING
    val isPaused = state.status == TimerStatus.PAUSED
    val isFocusIncomplete = state.mode == SessionMode.FOCUS && (isRunning || isPaused)
    val needsConfirmOnModeSwitch = isRunning || isFocusIncomplete

    // RF018: Real FLAG_KEEP_SCREEN_ON while timer is actively running and option is enabled
    val shouldKeepScreenOn = settings.pomodoro.keepScreenOn && isRunning
    DisposableEffect(context, shouldKeepScreenOn) {
        val window = context.findActivity()?.window
        if (shouldKeepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    var pendingSwitchTarget by remember { mutableStateOf<SessionMode?>(null) }
    var showStopDialog by remember { mutableStateOf(false) }
    var showSkipFocusDialog by remember { mutableStateOf(false) }
    var showTimerSettingsSheet by remember { mutableStateOf(false) }
    var showDailyGoalDialog by remember { mutableStateOf(false) }

    val latestMode by rememberUpdatedState(state.mode)
    val latestNeedsConfirm by rememberUpdatedState(needsConfirmOnModeSwitch)
    val latestOnSelectMode by rememberUpdatedState(onSelectMode)

    val pagerState = rememberPagerState(
        initialPage = modes.indexOf(state.mode).coerceAtLeast(0),
        pageCount = { modes.size },
    )
    // Suppresses settledPage bounce-back while an animation triggered by a tab click or mode confirm is in flight.
    var programmaticTargetPage by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(state.mode) {
        val targetIdx = modes.indexOf(state.mode).coerceAtLeast(0)
        if (pagerState.currentPage != targetIdx) {
            programmaticTargetPage = targetIdx
            try {
                pagerState.animateScrollToPage(targetIdx)
            } finally {
                if (programmaticTargetPage == targetIdx) {
                    programmaticTargetPage = null
                }
            }
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .drop(1)
            .collect { settledIdx ->
                if (programmaticTargetPage != null) return@collect
                val targetMode = modes.getOrNull(settledIdx) ?: return@collect
                val currentMode = latestMode
                if (targetMode != currentMode) {
                    if (latestNeedsConfirm) {
                        val originIdx = modes.indexOf(currentMode).coerceAtLeast(0)
                        pendingSwitchTarget = targetMode
                        programmaticTargetPage = originIdx
                        try {
                            pagerState.animateScrollToPage(originIdx)
                        } finally {
                            if (programmaticTargetPage == originIdx) {
                                programmaticTargetPage = null
                            }
                        }
                    } else {
                        latestOnSelectMode(targetMode)
                    }
                }
            }
    }

    fun requestModeChange(targetMode: SessionMode) {
        if (targetMode == state.mode) return
        if (needsConfirmOnModeSwitch) {
            pendingSwitchTarget = targetMode
        } else {
            programmaticTargetPage = modes.indexOf(targetMode).coerceAtLeast(0)
            onSelectMode(targetMode)
        }
    }

    val accentColor = when (state.mode) {
        SessionMode.FOCUS -> cs.primary
        SessionMode.SHORT_BREAK -> cs.tertiary
        SessionMode.LONG_BREAK -> cs.secondary
    }

    val timerSettingsLabel = stringResource(R.string.cd_open_timer_settings)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Foco",
                    style = MaterialTheme.typography.headlineLarge,
                    color = cs.onBackground,
                )
                IconButton(
                    onClick = { showTimerSettingsSheet = true },
                    modifier = Modifier.testTag("focus_timer_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = timerSettingsLabel,
                        tint = cs.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                modes.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = state.mode == mode,
                        onClick = { requestModeChange(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size),
                        modifier = Modifier.testTag("mode_chip_${mode.name.lowercase()}"),
                    ) {
                        Text(
                            text = when (mode) {
                                SessionMode.FOCUS -> "Foco"
                                SessionMode.SHORT_BREAK -> "Curta"
                                SessionMode.LONG_BREAK -> "Longa"
                            },
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            val ctxLabel = listOfNotNull(
                state.context.subjectName ?: "Sessão livre",
                state.context.topicTitle,
                state.context.activityTypeName,
            ).joinToString(" · ")
            Surface(
                onClick = { onOpenStartSessionSheet(null) },
                shape = CircleShape,
                color = cs.surfaceContainerLow,
                border = BorderStroke(1.dp, cs.outlineVariant),
                modifier = Modifier.height(48.dp).testTag("focus_context_pill"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MenuBook,
                        contentDescription = stringResource(R.string.cd_select_context),
                        tint = accentColor,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = ctxLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            AnimatedVisibility(visible = state.lastFinishedMode != null) {
                Surface(
                    color = cs.tertiaryContainer,
                    contentColor = cs.onTertiaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (state.lastFinishedMode == SessionMode.FOCUS) {
                                    "Foco salvo! Hora de respirar."
                                } else {
                                    "Pausa concluída! Pronto para retomar."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        TextButton(onClick = onDismissBanner) { Text("OK") }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            FocusTimerSection(
                state = state,
                timerTickFlow = timerTickFlow,
                settings = settings,
                modes = modes,
                pagerState = pagerState,
                accentColor = accentColor,
                timerSettingsLabel = timerSettingsLabel,
                isRunning = isRunning,
                isPaused = isPaused,
                onOpenTimerSettings = { showTimerSettingsSheet = true },
                onStopClick = { if (isFocusIncomplete) showStopDialog = true else onConfirmStop() },
                onPlayPauseClick = {
                    if (state.mode == SessionMode.FOCUS &&
                        (state.status == TimerStatus.IDLE || state.status == TimerStatus.AWAITING_NEXT)
                    ) {
                        onOpenStartSessionSheet(null)
                    } else {
                        onTogglePlayPause()
                    }
                },
                onSkipClick = { if (isFocusIncomplete) showSkipFocusDialog = true else onSkipIdleOrBreak() },
            )

            AnimatedVisibility(visible = !(isRunning && state.mode == SessionMode.FOCUS)) {
                FocusTodaySummarySection(
                    state = state,
                    pendingReviewsCount = pendingReviewsCount,
                    onEditDailyGoal = { showDailyGoalDialog = true },
                    onOpenStudies = onOpenStudies,
                )
            }
        }
    }

    pendingSwitchTarget?.let { target ->
        ConfirmModeSwitchDialog(
            currentMode = state.mode,
            targetMode = target,
            elapsedFocusedSeconds = elapsedFocusedSecondsProvider(),
            interruptedMinSeconds = settings.pomodoro.interruptedMinSeconds,
            onContinueCurrent = { pendingSwitchTarget = null },
            onConfirmSwitch = {
                pendingSwitchTarget = null
                onConfirmModeSwitch(target)
            },
        )
    }

    if (showStopDialog) {
        ConfirmStopDialog(
            elapsedFocusedSeconds = elapsedFocusedSecondsProvider(),
            interruptedMinSeconds = settings.pomodoro.interruptedMinSeconds,
            onContinue = { showStopDialog = false },
            onConfirmStop = {
                showStopDialog = false
                onConfirmStop()
            },
        )
    }

    if (showSkipFocusDialog) {
        ConfirmSkipFocusDialog(
            elapsedFocusedSeconds = elapsedFocusedSecondsProvider(),
            interruptedMinSeconds = settings.pomodoro.interruptedMinSeconds,
            onContinue = { showSkipFocusDialog = false },
            onConfirmSkip = {
                showSkipFocusDialog = false
                onConfirmSkipFocus()
            },
        )
    }

    if (showTimerSettingsSheet) {
        TimerSettingsSheet(
            config = settings.pomodoro,
            onSave = onSaveTimerSettings,
            onRestoreDefaults = onRestoreTimerDefaults,
            onDismiss = { showTimerSettingsSheet = false },
        )
    }

    if (showDailyGoalDialog) {
        DailyGoalDialog(
            currentGoal = settings.pomodoro.dailyGoalPomodoros,
            completedToday = state.todayCompletedPomodoros,
            onSave = { newGoal ->
                onSaveTimerSettings(settings.pomodoro.copy(dailyGoalPomodoros = newGoal))
            },
            onDismiss = { showDailyGoalDialog = false },
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
