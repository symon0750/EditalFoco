package com.example.domain

import java.util.Locale

object DomainNormalizer {
    fun normalizeNameKey(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)

    /**
     * Normalizes user-entered URLs or hostnames to a lowercase bare domain without scheme, port,
     * path, query string, leading/trailing dots, or "www." prefix.
     */
    fun normalizeDomain(raw: String): String {
        var value = raw.trim().lowercase(Locale.ROOT)
        if (value.isEmpty()) return ""
        if (value.contains("://")) {
            value = value.substringAfter("://")
        }
        value = value.substringBefore("/")
            .substringBefore("?")
            .substringBefore("#")
            .substringBefore(":")
            .trim('.')
        while (value.startsWith("www.")) {
            value = value.removePrefix("www.")
        }
        return value
    }

    fun isValidDomain(normalized: String): Boolean {
        if (normalized.length < 3 || !normalized.contains(".")) return false
        if (normalized.contains(" ") || normalized.startsWith("-") || normalized.endsWith("-")) return false
        val labels = normalized.split(".")
        return labels.all { label ->
            label.isNotEmpty() &&
                !label.startsWith("-") &&
                !label.endsWith("-") &&
                label.all { ch -> ch.isLetterOrDigit() || ch == '-' }
        }
    }

    /**
     * RN010: Boundary-safe domain matching.
     * Matches exact domain or valid subdomain (e.g. "m.instagram.com" matches "instagram.com",
     * while "notinstagram.com" does NOT match "instagram.com").
     */
    fun matchesDomainRule(host: String, ruleDomain: String): Boolean {
        val cleanHost = normalizeDomain(host)
        val cleanRule = normalizeDomain(ruleDomain)
        if (cleanHost.isEmpty() || cleanRule.isEmpty()) return false
        return cleanHost == cleanRule || cleanHost.endsWith(".$cleanRule")
    }

    fun parseIntervalsCsv(raw: String): List<Int> {
        val tokens = raw.split(',', ';', ' ')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) {
            throw DomainValidationException("Informe ao menos um intervalo de revisão (em dias).")
        }
        val values = tokens.map { token ->
            val parsed = token.toIntOrNull()
                ?: throw DomainValidationException("Intervalo inválido: \"$token\". Use números inteiros positivos.")
            if (parsed !in 1..730) {
                throw DomainValidationException("Cada intervalo deve estar entre 1 e 730 dias.")
            }
            parsed
        }
        return values.distinct().sorted()
    }

    fun formatIntervalsCsv(intervals: List<Int>): String = intervals.joinToString(",")
}

object PomodoroValidation {
    fun validate(config: PomodoroConfig) {
        if (config.focusMinutes !in 1..240) {
            throw DomainValidationException("O tempo de foco deve ficar entre 1 e 240 minutos.")
        }
        if (config.shortBreakMinutes !in 1..60) {
            throw DomainValidationException("A pausa curta deve ficar entre 1 e 60 minutos.")
        }
        if (config.longBreakMinutes !in 1..120) {
            throw DomainValidationException("A pausa longa deve ficar entre 1 e 120 minutos.")
        }
        if (config.cyclesBeforeLongBreak !in 1..12) {
            throw DomainValidationException("Ciclos até pausa longa deve ficar entre 1 e 12.")
        }
        if (config.dailyGoalPomodoros !in 1..50) {
            throw DomainValidationException("A meta diária deve ficar entre 1 e 50 pomodoros.")
        }
        if (config.interruptedMinSeconds !in 10..300) {
            throw DomainValidationException("O limite para sessão interrompida deve ficar entre 10 e 300 segundos.")
        }
    }
}

data class CycleProgressionResult(
    val updatedItemId: Long,
    val newAccumulatedMinutes: Int,
    val nextIndex: Int,
    val completedLapIncrement: Int,
    val advanced: Boolean,
)

/**
 * RN005: Cycle items accumulate only minutes from the current lap.
 * When accumulatedMinutes >= targetMinutes, reset item progress to 0 and advance pointer modulo size.
 */
object CycleProgressionCalculator {
    fun calculateNext(
        items: List<CycleItem>,
        currentIndex: Int,
        completedItemId: Long,
        addedMinutes: Int,
    ): CycleProgressionResult? {
        if (items.isEmpty() || addedMinutes <= 0) return null
        val targetPosition = items.indexOfFirst { it.id == completedItemId }
            .takeIf { it >= 0 }
            ?: currentIndex.coerceIn(0, items.lastIndex)
        val item = items[targetPosition]
        val accumulated = item.accumulatedMinutes + addedMinutes
        return if (accumulated >= item.targetMinutes) {
            val nextIdx = (targetPosition + 1) % items.size
            val completedLap = if (targetPosition == items.lastIndex && items.isNotEmpty()) 1 else 0
            CycleProgressionResult(
                updatedItemId = item.id,
                newAccumulatedMinutes = 0,
                nextIndex = nextIdx,
                completedLapIncrement = completedLap,
                advanced = true,
            )
        } else {
            CycleProgressionResult(
                updatedItemId = item.id,
                newAccumulatedMinutes = accumulated,
                nextIndex = targetPosition,
                completedLapIncrement = 0,
                advanced = false,
            )
        }
    }
}

data class TimerRecoveryResult(
    val status: TimerStatus,
    val remainingMillis: Long,
    val completedWhileAway: Boolean,
    val usedWallClockFallback: Boolean,
)

/**
 * RN015: Recovers an active timer across app kills and device reboots.
 * Uses monotonic elapsedRealtime() only when bootCount matches and elapsed >= segmentStart;
 * otherwise falls back to wall-clock targetEndWallClockMillis.
 */
object TimerRecoveryCalculator {
    fun reconcile(
        snapshot: ActiveTimerSnapshot,
        currentWallClockMillis: Long,
        currentElapsedRealtimeMillis: Long,
        currentBootCount: Int,
    ): TimerRecoveryResult {
        return when (snapshot.status) {
            TimerStatus.IDLE -> TimerRecoveryResult(
                status = TimerStatus.IDLE,
                remainingMillis = snapshot.targetDurationMillis,
                completedWhileAway = false,
                usedWallClockFallback = false,
            )
            TimerStatus.PAUSED -> TimerRecoveryResult(
                status = TimerStatus.PAUSED,
                remainingMillis = snapshot.remainingMillisWhenPaused.coerceAtLeast(0L),
                completedWhileAway = false,
                usedWallClockFallback = false,
            )
            TimerStatus.AWAITING_NEXT -> TimerRecoveryResult(
                status = TimerStatus.AWAITING_NEXT,
                remainingMillis = 0L,
                completedWhileAway = false,
                usedWallClockFallback = false,
            )
            TimerStatus.RUNNING -> {
                val canUseMonotonic = snapshot.bootCount == currentBootCount &&
                    snapshot.targetEndElapsedMillis > 0L &&
                    currentElapsedRealtimeMillis >= snapshot.segmentStartElapsedMillis
                val remaining = if (canUseMonotonic) {
                    snapshot.targetEndElapsedMillis - currentElapsedRealtimeMillis
                } else {
                    snapshot.targetEndWallClockMillis - currentWallClockMillis
                }
                if (remaining <= 0L) {
                    TimerRecoveryResult(
                        status = TimerStatus.AWAITING_NEXT,
                        remainingMillis = 0L,
                        completedWhileAway = true,
                        usedWallClockFallback = !canUseMonotonic,
                    )
                } else {
                    TimerRecoveryResult(
                        status = TimerStatus.RUNNING,
                        remainingMillis = remaining.coerceAtMost(snapshot.targetDurationMillis.coerceAtLeast(remaining)),
                        completedWhileAway = false,
                        usedWallClockFallback = !canUseMonotonic,
                    )
                }
            }
        }
    }
}

/**
 * v5 (RN007 / RN008 / RN017): Per-topic review sequence calculator using the 12 fixed intervals.
 */
object ReviewSequenceCalculator {
    val OPTIONS: List<Int> = listOf(1, 3, 5, 7, 10, 14, 20, 28, 30, 60, 90, 120)
    private val OPTIONS_SET: Set<Int> = OPTIONS.toSet()
    const val LEGACY_FALLBACK_CSV: String = "1,7,28,60"

    fun filterValidIntervals(rawValues: Iterable<Int>): List<Int> =
        rawValues.filter { it in OPTIONS_SET }.distinct().sorted()

    fun parseValidIntervalsCsv(csv: String?): List<Int> {
        if (csv.isNullOrBlank()) return emptyList()
        val parsed = csv.split(',', ';', ' ')
            .mapNotNull { it.trim().toIntOrNull() }
        return filterValidIntervals(parsed)
    }

    fun formatIntervalsCsv(intervals: Iterable<Int>): String =
        filterValidIntervals(intervals).joinToString(",")

    fun resolveMigratedIntervalsCsv(legacyGlobalCsv: String?): String {
        val valid = parseValidIntervalsCsv(legacyGlobalCsv)
        return if (valid.isEmpty()) LEGACY_FALLBACK_CSV else valid.joinToString(",")
    }

    fun initialDraft(
        intervalsCsv: String,
        referenceEpochDay: Long,
    ): ScheduledReviewDraft? {
        val intervals = parseValidIntervalsCsv(intervalsCsv)
        if (intervals.isEmpty()) return null
        val days = intervals[0]
        return ScheduledReviewDraft(
            stageIndex = 0,
            intervalDays = days,
            dueDateEpochDay = referenceEpochDay + days,
            rationale = "Revisão D+$days",
        )
    }

    fun nextDraftAfterCompletion(
        intervalsCsv: String,
        completedStageIndex: Int,
        completionEpochDay: Long,
    ): ScheduledReviewDraft? {
        val intervals = parseValidIntervalsCsv(intervalsCsv)
        // Explicit guard before indexing or calling last() when topic configuration is empty.
        if (intervals.isEmpty()) return null
        val nextStage = (completedStageIndex + 1).coerceAtLeast(0)
        val days = if (nextStage < intervals.size) intervals[nextStage] else intervals.last()
        return ScheduledReviewDraft(
            stageIndex = nextStage,
            intervalDays = days,
            dueDateEpochDay = completionEpochDay + days,
            rationale = "Revisão D+$days",
        )
    }

    fun previewSequence(intervalsCsv: String): String {
        val intervals = parseValidIntervalsCsv(intervalsCsv)
        if (intervals.isEmpty()) return ""
        return intervals.joinToString(" → ") + " → ${intervals.last()}…"
    }
}

/**
 * RN016: Computes consecutive study days using local calendar epoch days.
 * Caller supplies only FOCUS sessions with status COMPLETED or INTERRUPTED (breaks and legacy MANUAL excluded).
 */
object StudyStreakCalculator {
    fun calculate(studyEpochDays: Set<Long>, todayEpochDay: Long): Int {
        var streak = 0
        var cursor = if (todayEpochDay in studyEpochDays) todayEpochDay else todayEpochDay - 1L
        while (cursor in studyEpochDays) {
            streak++
            cursor--
        }
        return streak
    }
}
