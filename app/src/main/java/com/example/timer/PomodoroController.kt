package com.example.timer

import android.content.Context
import android.os.SystemClock
import com.example.data.SettingsDataStore
import com.example.domain.ActiveTimerSnapshot
import com.example.domain.BlockerCoordinator
import com.example.domain.PomodoroState
import com.example.domain.PomodoroTick
import com.example.domain.SessionContext
import com.example.domain.SessionMode
import com.example.domain.StudyRepository
import com.example.domain.TimerRecoveryCalculator
import com.example.domain.TimerStatus
import com.example.domain.UserSettings
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PomodoroController(
    private val context: Context,
    private val repository: StudyRepository,
    private val settingsStore: SettingsDataStore,
    private val notifications: FocusNotificationDispatcher,
    private val blockerCoordinator: BlockerCoordinator,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    // In-process optimization only; true cross-restart idempotency is guaranteed by Room session_uid UNIQUE transaction.
    private val persistenceMutex = Mutex()
    private var tickJob: Job? = null
    private var currentSettings = UserSettings()
    private var currentSnapshot = ActiveTimerSnapshot()

    private val _state = MutableStateFlow(PomodoroState())
    val state: StateFlow<PomodoroState> = _state.asStateFlow()

    private val _tick = MutableStateFlow(PomodoroTick())
    val tick: StateFlow<PomodoroTick> = _tick.asStateFlow()

    private fun updateTick(remainingMillis: Long, totalMillis: Long) {
        _tick.value = PomodoroTick(remainingMillis = remainingMillis, totalMillis = totalMillis)
    }

    init {
        scope.launch {
            combine(
                settingsStore.settingsFlow,
                repository.observeTodayStats(),
            ) { settings, stats -> settings to stats }
                .collect { (settings, stats) ->
                    currentSettings = settings
                    val (todayPomodoros, todaySeconds) = stats
                    _state.update { s ->
                        val idleTotal = if (s.status == TimerStatus.IDLE) {
                            settings.pomodoro.durationMinutes(s.mode) * 60_000L
                        } else s.totalMillis
                        val idleRemain = if (s.status == TimerStatus.IDLE) idleTotal else s.remainingMillis
                        s.copy(
                            cyclesBeforeLongBreak = settings.pomodoro.cyclesBeforeLongBreak,
                            dailyGoalPomodoros = settings.pomodoro.dailyGoalPomodoros,
                            todayCompletedPomodoros = todayPomodoros,
                            todayFocusedSeconds = todaySeconds,
                            totalMillis = idleTotal,
                            remainingMillis = idleRemain,
                        )
                    }
                    if (_state.value.status == TimerStatus.IDLE) {
                        val idleTotal = settings.pomodoro.durationMinutes(_state.value.mode) * 60_000L
                        updateTick(idleTotal, idleTotal)
                    }
                }
        }
        scope.launch { recoverFromPersistence() }
    }

    fun hasActiveOrIncompleteFocus(): Boolean {
        val snap = currentSnapshot
        return snap.mode == SessionMode.FOCUS &&
            (snap.status == TimerStatus.RUNNING || snap.status == TimerStatus.PAUSED)
    }

    fun currentElapsedFocusedSeconds(): Int =
        PomodoroSnapshotHelper.elapsedFocusedSeconds(
            snapshot = currentSnapshot,
            bootCount = PomodoroSnapshotHelper.currentBootCount(context),
        )

    suspend fun recoverFromPersistence() = persistenceMutex.withLock {
        val snapshot = settingsStore.getTimerSnapshotSync()
        val settings = settingsStore.getSettingsSync()
        currentSettings = settings
        currentSnapshot = snapshot

        val recovery = TimerRecoveryCalculator.reconcile(
            snapshot = snapshot,
            currentWallClockMillis = System.currentTimeMillis(),
            currentElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
            currentBootCount = PomodoroSnapshotHelper.currentBootCount(context),
        )

        if (recovery.completedWhileAway && snapshot.status == TimerStatus.RUNNING) {
            completeCurrentSessionLocked(
                snapshot = snapshot,
                endedAtWallClock = snapshot.targetEndWallClockMillis.coerceAtMost(System.currentTimeMillis()),
                showNotification = true,
            )
            return@withLock
        }

        val blockerActive = PomodoroSnapshotHelper.shouldKeepBlockerActive(
            status = recovery.status,
            mode = snapshot.mode,
            contextEnableBlocker = snapshot.context.enableBlocker,
            config = settings.pomodoro,
        )

        _state.update { s ->
            s.copy(
                status = recovery.status,
                mode = snapshot.mode,
                remainingMillis = recovery.remainingMillis,
                totalMillis = snapshot.targetDurationMillis,
                completedFocusInRound = snapshot.completedFocusInRound,
                context = snapshot.context,
                isBlockerActive = blockerActive,
            )
        }
        updateTick(recovery.remainingMillis, snapshot.targetDurationMillis)

        if (recovery.status == TimerStatus.RUNNING) {
            val endWall = if (recovery.usedWallClockFallback) {
                snapshot.targetEndWallClockMillis
            } else {
                System.currentTimeMillis() + recovery.remainingMillis
            }
            notifications.showRunningTimer(
                snapshot.mode,
                endWall,
                PomodoroSnapshotHelper.contextLabel(snapshot.context),
            )
            FocusNotificationChannels.scheduleTimerEndAlarm(context, endWall, snapshot.mode)
            if (blockerActive) blockerCoordinator.activateDuringFocus() else blockerCoordinator.deactivate()
            startTickLoop()
        } else {
            stopTickLoop()
            notifications.cancelRunningTimer()
        }
    }

    fun selectMode(mode: SessionMode) {
        if (currentSnapshot.status == TimerStatus.RUNNING ||
            (currentSnapshot.mode == SessionMode.FOCUS && currentSnapshot.status == TimerStatus.PAUSED)
        ) {
            return
        }
        val durationMillis = currentSettings.pomodoro.durationMinutes(mode) * 60_000L
        currentSnapshot = PomodoroSessionRecorder.buildIdleSnapshot(currentSnapshot, mode, durationMillis)
        _state.update {
            it.copy(
                status = TimerStatus.IDLE,
                mode = mode,
                totalMillis = durationMillis,
                remainingMillis = durationMillis,
                lastFinishedMode = null,
                isBlockerActive = false,
            )
        }
        updateTick(durationMillis, durationMillis)
        scope.launch {
            persistenceMutex.withLock { settingsStore.saveTimerSnapshot(currentSnapshot) }
        }
    }

    fun confirmModeSwitch(targetMode: SessionMode) {
        scope.launch {
            persistenceMutex.withLock {
                stopAndRecordLocked(saveAsInterrupted = true, targetModeAfterReset = targetMode)
            }
        }
    }

    fun confirmSkipFocus() {
        scope.launch {
            persistenceMutex.withLock {
                val nextMode = PomodoroSnapshotHelper.nextModeAfter(
                    finished = currentSnapshot.mode,
                    completedFocusBefore = currentSnapshot.completedFocusInRound,
                    cyclesBeforeLongBreak = currentSettings.pomodoro.cyclesBeforeLongBreak,
                )
                stopAndRecordLocked(saveAsInterrupted = true, targetModeAfterReset = nextMode)
            }
        }
    }

    fun updateContext(context: SessionContext) {
        currentSnapshot = currentSnapshot.copy(context = context)
        _state.update { it.copy(context = context) }
        scope.launch {
            persistenceMutex.withLock { settingsStore.saveTimerSnapshot(currentSnapshot) }
        }
    }

    fun startWithContext(context: SessionContext, mode: SessionMode = SessionMode.FOCUS) {
        scope.launch {
            persistenceMutex.withLock {
                val settings = settingsStore.getSettingsSync()
                currentSettings = settings
                val finalCtx = context.copy(
                    enableBlocker = mode == SessionMode.FOCUS && settings.autoEnableBlockerOnFocus,
                    requestReviewAfterSession = mode == SessionMode.FOCUS &&
                        context.requestReviewAfterSession &&
                        context.topicId != null &&
                        context.reviewTaskId == null,
                )
                if (currentSnapshot.status == TimerStatus.RUNNING || currentSnapshot.status == TimerStatus.PAUSED) {
                    stopAndRecordLocked(saveAsInterrupted = true, targetModeAfterReset = mode)
                }
                val durationMillis = settings.pomodoro.durationMinutes(mode) * 60_000L
                startNewSegmentLocked(mode, durationMillis, finalCtx, 0L, currentSnapshot.completedFocusInRound)
            }
        }
    }

    fun togglePlayPause() {
        when (currentSnapshot.status) {
            TimerStatus.IDLE, TimerStatus.AWAITING_NEXT -> {
                val mode = _state.value.mode
                val durationMillis = currentSettings.pomodoro.durationMinutes(mode) * 60_000L
                val ctx = currentSnapshot.context.copy(
                    enableBlocker = mode == SessionMode.FOCUS && currentSettings.autoEnableBlockerOnFocus,
                )
                scope.launch {
                    persistenceMutex.withLock {
                        startNewSegmentLocked(mode, durationMillis, ctx, 0L, currentSnapshot.completedFocusInRound)
                    }
                }
            }
            TimerStatus.RUNNING -> pause()
            TimerStatus.PAUSED -> resume()
        }
    }

    private suspend fun startNewSegmentLocked(
        mode: SessionMode,
        durationMillis: Long,
        sessionContext: SessionContext,
        accumulatedFocusedMillis: Long,
        completedFocusInRound: Int,
    ) {
        val snapshot = PomodoroSessionRecorder.buildRunningSnapshot(
            mode = mode,
            durationMillis = durationMillis,
            sessionContext = sessionContext,
            accumulatedFocusedMillis = accumulatedFocusedMillis,
            completedFocusInRound = completedFocusInRound,
            bootCount = PomodoroSnapshotHelper.currentBootCount(context),
        )
        currentSnapshot = snapshot
        settingsStore.saveTimerSnapshot(snapshot)

        val blockerActive = PomodoroSnapshotHelper.shouldKeepBlockerActive(
            status = TimerStatus.RUNNING,
            mode = mode,
            contextEnableBlocker = sessionContext.enableBlocker,
            config = currentSettings.pomodoro,
        )
        _state.update {
            it.copy(
                status = TimerStatus.RUNNING,
                mode = mode,
                totalMillis = durationMillis,
                remainingMillis = durationMillis,
                completedFocusInRound = completedFocusInRound,
                context = sessionContext,
                lastFinishedMode = null,
                isBlockerActive = blockerActive,
            )
        }
        updateTick(durationMillis, durationMillis)
        notifications.showRunningTimer(
            mode,
            snapshot.targetEndWallClockMillis,
            PomodoroSnapshotHelper.contextLabel(sessionContext),
        )
        FocusNotificationChannels.scheduleTimerEndAlarm(context, snapshot.targetEndWallClockMillis, mode)
        if (blockerActive) blockerCoordinator.activateDuringFocus() else blockerCoordinator.deactivate()
        startTickLoop()
    }

    private fun pause() {
        stopTickLoop()
        val (updated, safeRemaining) = PomodoroSessionRecorder.buildPausedSnapshot(
            current = currentSnapshot,
            bootCount = PomodoroSnapshotHelper.currentBootCount(context),
            nowElapsed = SystemClock.elapsedRealtime(),
            nowWall = System.currentTimeMillis(),
        )
        currentSnapshot = updated
        _state.update { it.copy(status = TimerStatus.PAUSED, remainingMillis = safeRemaining, isBlockerActive = false) }
        updateTick(safeRemaining, currentSnapshot.targetDurationMillis)
        notifications.cancelRunningTimer()
        FocusNotificationChannels.cancelTimerEndAlarm(context)
        scope.launch {
            persistenceMutex.withLock {
                settingsStore.saveTimerSnapshot(currentSnapshot)
                blockerCoordinator.deactivate()
            }
        }
    }

    private fun resume() {
        val (updated, remain) = PomodoroSessionRecorder.buildResumedSnapshot(
            current = currentSnapshot,
            bootCount = PomodoroSnapshotHelper.currentBootCount(context),
            nowElapsed = SystemClock.elapsedRealtime(),
            nowWall = System.currentTimeMillis(),
        )
        currentSnapshot = updated
        val blockerActive = PomodoroSnapshotHelper.shouldKeepBlockerActive(
            status = TimerStatus.RUNNING,
            mode = currentSnapshot.mode,
            contextEnableBlocker = currentSnapshot.context.enableBlocker,
            config = currentSettings.pomodoro,
        )
        _state.update { it.copy(status = TimerStatus.RUNNING, remainingMillis = remain, isBlockerActive = blockerActive) }
        updateTick(remain, currentSnapshot.targetDurationMillis)
        notifications.showRunningTimer(
            currentSnapshot.mode,
            currentSnapshot.targetEndWallClockMillis,
            PomodoroSnapshotHelper.contextLabel(currentSnapshot.context),
        )
        FocusNotificationChannels.scheduleTimerEndAlarm(context, currentSnapshot.targetEndWallClockMillis, currentSnapshot.mode)
        scope.launch {
            persistenceMutex.withLock {
                settingsStore.saveTimerSnapshot(currentSnapshot)
                if (blockerActive) blockerCoordinator.activateDuringFocus() else blockerCoordinator.deactivate()
            }
        }
        startTickLoop()
    }

    fun skipCurrent() {
        if (hasActiveOrIncompleteFocus()) return
        scope.launch {
            persistenceMutex.withLock {
                val nextMode = PomodoroSnapshotHelper.nextModeAfter(
                    finished = currentSnapshot.mode,
                    completedFocusBefore = currentSnapshot.completedFocusInRound,
                    cyclesBeforeLongBreak = currentSettings.pomodoro.cyclesBeforeLongBreak,
                )
                stopAndRecordLocked(saveAsInterrupted = false, targetModeAfterReset = nextMode)
            }
        }
    }

    fun stopAndRecord() {
        scope.launch {
            persistenceMutex.withLock {
                stopAndRecordLocked(saveAsInterrupted = true, targetModeAfterReset = currentSnapshot.mode)
            }
        }
    }

    private suspend fun stopAndRecordLocked(saveAsInterrupted: Boolean, targetModeAfterReset: SessionMode) {
        stopTickLoop()
        val snap = currentSnapshot
        notifications.cancelRunningTimer()
        FocusNotificationChannels.cancelTimerEndAlarm(context)
        blockerCoordinator.deactivate()

        if (saveAsInterrupted) {
            PomodoroSessionRecorder.recordInterruptedIfEligible(
                repository = repository,
                snapshot = snap,
                config = currentSettings.pomodoro,
                bootCount = PomodoroSnapshotHelper.currentBootCount(context),
            )
        }

        val resetDuration = currentSettings.pomodoro.durationMinutes(targetModeAfterReset) * 60_000L
        currentSnapshot = PomodoroSessionRecorder.buildIdleSnapshot(snap, targetModeAfterReset, resetDuration)
        settingsStore.saveTimerSnapshot(currentSnapshot)
        _state.update {
            it.copy(
                status = TimerStatus.IDLE,
                mode = targetModeAfterReset,
                totalMillis = resetDuration,
                remainingMillis = resetDuration,
                isBlockerActive = false,
                lastFinishedMode = null,
            )
        }
        updateTick(resetDuration, resetDuration)
    }

    private suspend fun completeCurrentSessionLocked(
        snapshot: ActiveTimerSnapshot,
        endedAtWallClock: Long,
        showNotification: Boolean,
        cancelTickLoop: Boolean = true,
    ) {
        if (cancelTickLoop) stopTickLoop()
        notifications.cancelRunningTimer()
        FocusNotificationChannels.cancelTimerEndAlarm(context)

        val suggestedNext = PomodoroSnapshotHelper.nextModeAfter(
            finished = snapshot.mode,
            completedFocusBefore = snapshot.completedFocusInRound,
            cyclesBeforeLongBreak = currentSettings.pomodoro.cyclesBeforeLongBreak,
        )
        val keepBlockerForAutoBreak = currentSettings.pomodoro.autoStartBreak &&
            snapshot.mode == SessionMode.FOCUS &&
            currentSettings.pomodoro.keepBlockerOnBreak &&
            snapshot.context.enableBlocker
        if (!keepBlockerForAutoBreak) {
            blockerCoordinator.deactivate()
        }

        var nextRoundCount = snapshot.completedFocusInRound
        if (snapshot.mode == SessionMode.FOCUS) {
            PomodoroSessionRecorder.recordCompletedFocus(
                repository = repository,
                settingsStore = settingsStore,
                snapshot = snapshot,
                endedAtWallClock = endedAtWallClock,
            )
            nextRoundCount = (snapshot.completedFocusInRound + 1)
                .takeIf { it < currentSettings.pomodoro.cyclesBeforeLongBreak } ?: 0
        }

        if (showNotification) {
            notifications.showSessionFinished(snapshot.mode)
            TimerFeedbackPlayer.playCompletion(context, currentSettings.pomodoro)
        }

        val nextDuration = currentSettings.pomodoro.durationMinutes(suggestedNext) * 60_000L
        if (currentSettings.pomodoro.autoStartBreak && snapshot.mode == SessionMode.FOCUS) {
            val nextCtx = snapshot.context.copy(enableBlocker = keepBlockerForAutoBreak)
            startNewSegmentLocked(suggestedNext, nextDuration, nextCtx, 0L, nextRoundCount)
            return
        }

        currentSnapshot = PomodoroSessionRecorder.buildIdleSnapshot(snapshot, suggestedNext, nextDuration, nextRoundCount)
        settingsStore.saveTimerSnapshot(currentSnapshot)
        _state.update {
            it.copy(
                status = TimerStatus.IDLE,
                mode = suggestedNext,
                totalMillis = nextDuration,
                remainingMillis = nextDuration,
                completedFocusInRound = nextRoundCount,
                lastFinishedMode = snapshot.mode,
                isBlockerActive = false,
            )
        }
        updateTick(nextDuration, nextDuration)
    }

    private fun startTickLoop() {
        tickJob?.cancel()
        tickJob = scope.launch {
            while (currentSnapshot.status == TimerStatus.RUNNING) {
                val recovery = TimerRecoveryCalculator.reconcile(
                    snapshot = currentSnapshot,
                    currentWallClockMillis = System.currentTimeMillis(),
                    currentElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
                    currentBootCount = PomodoroSnapshotHelper.currentBootCount(context),
                )
                if (recovery.completedWhileAway) {
                    persistenceMutex.withLock {
                        if (currentSnapshot.status == TimerStatus.RUNNING) {
                            completeCurrentSessionLocked(
                                currentSnapshot,
                                System.currentTimeMillis(),
                                showNotification = true,
                                cancelTickLoop = false,
                            )
                        }
                    }
                    break
                } else {
                    updateTick(recovery.remainingMillis, currentSnapshot.targetDurationMillis)
                }
                delay(500L)
            }
        }
    }

    private fun stopTickLoop() {
        tickJob?.cancel()
        tickJob = null
    }

    fun dismissFinishedBanner() { _state.update { it.copy(lastFinishedMode = null) } }

    fun toggleBlockerDuringSession() {
        val next = !currentSnapshot.context.enableBlocker
        val updatedCtx = currentSnapshot.context.copy(enableBlocker = next)
        currentSnapshot = currentSnapshot.copy(context = updatedCtx)
        val blockerActive = PomodoroSnapshotHelper.shouldKeepBlockerActive(
            status = currentSnapshot.status,
            mode = currentSnapshot.mode,
            contextEnableBlocker = next,
            config = currentSettings.pomodoro,
        )
        _state.update { it.copy(context = updatedCtx, isBlockerActive = blockerActive) }
        scope.launch {
            persistenceMutex.withLock {
                settingsStore.saveTimerSnapshot(currentSnapshot)
                if (blockerActive) blockerCoordinator.activateDuringFocus() else blockerCoordinator.deactivate()
            }
        }
    }
}
