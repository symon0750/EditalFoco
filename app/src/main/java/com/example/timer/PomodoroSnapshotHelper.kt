package com.example.timer

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.example.domain.ActiveTimerSnapshot
import com.example.domain.PomodoroConfig
import com.example.domain.SessionContext
import com.example.domain.SessionMode
import com.example.domain.TimerStatus

internal object PomodoroSnapshotHelper {
    fun currentBootCount(context: Context): Int = runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
    }.getOrDefault(0)

    fun computeSegmentElapsed(
        snapshot: ActiveTimerSnapshot,
        bootCount: Int,
        nowElapsed: Long = SystemClock.elapsedRealtime(),
        nowWall: Long = System.currentTimeMillis(),
    ): Long {
        val elapsed = if (snapshot.bootCount == bootCount && nowElapsed >= snapshot.segmentStartElapsedMillis) {
            nowElapsed - snapshot.segmentStartElapsedMillis
        } else {
            nowWall - snapshot.segmentStartWallClockMillis
        }
        return elapsed.coerceAtLeast(0L)
    }

    fun elapsedFocusedSeconds(
        snapshot: ActiveTimerSnapshot,
        bootCount: Int,
    ): Int {
        if (snapshot.mode != SessionMode.FOCUS) return 0
        if (snapshot.status == TimerStatus.IDLE || snapshot.status == TimerStatus.AWAITING_NEXT) return 0
        val focusedMillis = snapshot.accumulatedFocusedMillis +
            if (snapshot.status == TimerStatus.RUNNING) computeSegmentElapsed(snapshot, bootCount) else 0L
        return (focusedMillis / 1000L).toInt().coerceAtLeast(0)
    }

    fun nextModeAfter(
        finished: SessionMode,
        completedFocusBefore: Int,
        cyclesBeforeLongBreak: Int,
    ): SessionMode = when (finished) {
        SessionMode.FOCUS -> {
            if (completedFocusBefore + 1 >= cyclesBeforeLongBreak) {
                SessionMode.LONG_BREAK
            } else {
                SessionMode.SHORT_BREAK
            }
        }
        SessionMode.SHORT_BREAK, SessionMode.LONG_BREAK -> SessionMode.FOCUS
    }

    fun shouldKeepBlockerActive(
        status: TimerStatus,
        mode: SessionMode,
        contextEnableBlocker: Boolean,
        config: PomodoroConfig,
    ): Boolean {
        if (!contextEnableBlocker || status != TimerStatus.RUNNING) return false
        return mode == SessionMode.FOCUS || config.keepBlockerOnBreak
    }

    fun contextLabel(ctx: SessionContext): String? {
        val parts = listOfNotNull(ctx.subjectName, ctx.topicTitle, ctx.activityTypeName)
        return parts.joinToString(" · ").ifBlank { null }
    }
}
