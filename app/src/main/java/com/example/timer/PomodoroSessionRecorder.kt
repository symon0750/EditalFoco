package com.example.timer

import android.os.SystemClock
import com.example.data.SettingsDataStore
import com.example.domain.ActiveTimerSnapshot
import com.example.domain.PomodoroConfig
import com.example.domain.SessionContext
import com.example.domain.SessionMode
import com.example.domain.SessionStatus
import com.example.domain.StudyRepository
import com.example.domain.StudySession
import com.example.domain.TimerStatus
import java.util.UUID

internal object PomodoroSessionRecorder {
    fun buildRunningSnapshot(
        mode: SessionMode,
        durationMillis: Long,
        sessionContext: SessionContext,
        accumulatedFocusedMillis: Long,
        completedFocusInRound: Int,
        bootCount: Int,
    ): ActiveTimerSnapshot {
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val sessionUid = if (mode == SessionMode.FOCUS) UUID.randomUUID().toString() else null
        return ActiveTimerSnapshot(
            status = TimerStatus.RUNNING,
            mode = mode,
            targetDurationMillis = durationMillis,
            startedAtWallClockMillis = nowWall,
            segmentStartElapsedMillis = nowElapsed,
            segmentStartWallClockMillis = nowWall,
            targetEndElapsedMillis = nowElapsed + durationMillis,
            targetEndWallClockMillis = nowWall + durationMillis,
            bootCount = bootCount,
            accumulatedFocusedMillis = accumulatedFocusedMillis,
            remainingMillisWhenPaused = durationMillis,
            completedFocusInRound = completedFocusInRound,
            activeSessionUid = sessionUid,
            context = sessionContext,
        )
    }

    fun buildIdleSnapshot(
        base: ActiveTimerSnapshot,
        mode: SessionMode,
        durationMillis: Long,
        completedFocusInRound: Int = base.completedFocusInRound,
    ): ActiveTimerSnapshot = base.copy(
        status = TimerStatus.IDLE,
        mode = mode,
        targetDurationMillis = durationMillis,
        remainingMillisWhenPaused = durationMillis,
        accumulatedFocusedMillis = 0L,
        completedFocusInRound = completedFocusInRound,
        activeSessionUid = null,
        context = base.context.copy(requestReviewAfterSession = false),
    )

    fun buildPausedSnapshot(
        current: ActiveTimerSnapshot,
        bootCount: Int,
        nowElapsed: Long,
        nowWall: Long,
    ): Pair<ActiveTimerSnapshot, Long> {
        val segElapsed = PomodoroSnapshotHelper.computeSegmentElapsed(current, bootCount, nowElapsed, nowWall)
        val remaining = (current.targetEndElapsedMillis - nowElapsed)
            .takeIf { current.bootCount == bootCount && nowElapsed >= current.segmentStartElapsedMillis }
            ?: (current.targetEndWallClockMillis - nowWall)
        val safeRemaining = remaining.coerceAtLeast(0L)
        val newAccum = if (current.mode == SessionMode.FOCUS) {
            current.accumulatedFocusedMillis + segElapsed
        } else current.accumulatedFocusedMillis
        val updated = current.copy(
            status = TimerStatus.PAUSED,
            accumulatedFocusedMillis = newAccum,
            remainingMillisWhenPaused = safeRemaining,
        )
        return updated to safeRemaining
    }

    fun buildResumedSnapshot(
        current: ActiveTimerSnapshot,
        bootCount: Int,
        nowElapsed: Long,
        nowWall: Long,
    ): Pair<ActiveTimerSnapshot, Long> {
        val remain = current.remainingMillisWhenPaused.coerceAtLeast(1_000L)
        val ensuredUid = if (current.mode == SessionMode.FOCUS) {
            current.activeSessionUid ?: UUID.randomUUID().toString()
        } else null
        val updated = current.copy(
            status = TimerStatus.RUNNING,
            segmentStartElapsedMillis = nowElapsed,
            segmentStartWallClockMillis = nowWall,
            targetEndElapsedMillis = nowElapsed + remain,
            targetEndWallClockMillis = nowWall + remain,
            bootCount = bootCount,
            activeSessionUid = ensuredUid,
        )
        return updated to remain
    }

    suspend fun recordInterruptedIfEligible(
        repository: StudyRepository,
        snapshot: ActiveTimerSnapshot,
        config: PomodoroConfig,
        bootCount: Int,
    ) {
        if (snapshot.mode != SessionMode.FOCUS ||
            (snapshot.status != TimerStatus.RUNNING && snapshot.status != TimerStatus.PAUSED)
        ) {
            return
        }
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val focusedMillis = snapshot.accumulatedFocusedMillis +
            if (snapshot.status == TimerStatus.RUNNING) {
                PomodoroSnapshotHelper.computeSegmentElapsed(snapshot, bootCount, nowElapsed, nowWall)
            } else 0L
        val focusedSeconds = (focusedMillis / 1000L).toInt()
        if (focusedSeconds < config.interruptedMinSeconds) return

        val uid = snapshot.activeSessionUid ?: UUID.randomUUID().toString()
        // RN003: INTERRUPTED never triggers PostSessionSheet or review scheduling
        repository.recordSessionAndAdvanceIdempotent(
            StudySession(
                subjectId = snapshot.context.subjectId,
                topicId = snapshot.context.topicId,
                activityTypeId = snapshot.context.activityTypeId,
                sourceType = snapshot.context.sourceType,
                cycleItemId = snapshot.context.cycleItemId,
                scheduleBlockId = snapshot.context.scheduleBlockId,
                reviewTaskId = snapshot.context.reviewTaskId,
                mode = SessionMode.FOCUS,
                status = SessionStatus.INTERRUPTED,
                startedAtMillis = snapshot.startedAtWallClockMillis.takeIf { it > 0 } ?: (nowWall - focusedMillis),
                endedAtMillis = nowWall,
                durationSeconds = focusedSeconds,
                pomodoroCount = 0,
                notes = snapshot.context.initialNotes,
                sessionUid = uid,
                pendingPostSummary = false,
            ),
        )
    }

    suspend fun recordCompletedFocus(
        repository: StudyRepository,
        settingsStore: SettingsDataStore,
        snapshot: ActiveTimerSnapshot,
        endedAtWallClock: Long,
    ) {
        val netSeconds = (snapshot.targetDurationMillis / 1000L).toInt().coerceAtLeast(1)
        val uid = snapshot.activeSessionUid ?: UUID.randomUUID().toString()
        repository.recordSessionAndAdvanceIdempotent(
            StudySession(
                subjectId = snapshot.context.subjectId,
                topicId = snapshot.context.topicId,
                activityTypeId = snapshot.context.activityTypeId,
                sourceType = snapshot.context.sourceType,
                cycleItemId = snapshot.context.cycleItemId,
                scheduleBlockId = snapshot.context.scheduleBlockId,
                reviewTaskId = snapshot.context.reviewTaskId,
                mode = SessionMode.FOCUS,
                status = SessionStatus.COMPLETED,
                startedAtMillis = snapshot.startedAtWallClockMillis.takeIf { it > 0 }
                    ?: (endedAtWallClock - snapshot.targetDurationMillis),
                endedAtMillis = endedAtWallClock,
                durationSeconds = netSeconds,
                pomodoroCount = 1,
                notes = snapshot.context.initialNotes,
                sessionUid = uid,
                pendingPostSummary = true,
            ),
        )
        // Persist review-request intent strictly after Room commit so it survives kill/reboot until PostSessionSheet closes
        if (snapshot.context.requestReviewAfterSession &&
            snapshot.context.topicId != null &&
            snapshot.context.reviewTaskId == null
        ) {
            settingsStore.setPendingReviewSessionUid(uid)
        }
    }
}
