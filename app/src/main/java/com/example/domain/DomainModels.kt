package com.example.domain

enum class TopicStatus(val label: String) {
    NOT_STARTED("Não iniciado"),
    IN_PROGRESS("Em andamento"),
    STUDIED("Estudado"),
    MASTERED("Dominado"),
}

enum class SessionMode(val label: String) {
    FOCUS("Foco"),
    SHORT_BREAK("Pausa curta"),
    LONG_BREAK("Pausa longa"),
}

enum class SessionStatus(val label: String) {
    COMPLETED("Concluída"),
    INTERRUPTED("Interrompida"),
    MANUAL("Manual"),
}

enum class SessionSourceType(val label: String) {
    CYCLE("Ciclo"),
    WEEKLY_SCHEDULE("Agenda"),
    REVIEW("Revisão"),
    FREE("Livre"),
}

enum class ReviewStatus(val label: String) {
    PENDING("Pendente"),
    COMPLETED("Concluída"),
    SKIPPED("Ignorada"),
}

enum class ReviewMigrationState {
    PENDING,
    COMPLETED,
    FAILED,
}

enum class BlockTargetType(val label: String) {
    APP_PACKAGE("Aplicativo"),
    WEBSITE_DOMAIN("Site"),
}

enum class BlockerEnforcementMode(val label: String) {
    OFF("Desligado"),
    DNS_ONLY("Somente DNS (Sites)"),
    WARNING_ONLY("Modo Aviso"),
    REDIRECT_ACTIVE("Redirecionamento Ativo"),
}

enum class TimerStatus {
    IDLE,
    RUNNING,
    PAUSED,
    AWAITING_NEXT,
}

enum class ThemeMode(val label: String) {
    SYSTEM("Sistema"),
    LIGHT("Claro"),
    DARK("Escuro"),
}

enum class MetricsPeriod(val label: String) {
    TODAY("Hoje"),
    DAYS_7("7 dias"),
    DAYS_30("30 dias"),
    ALL("Tudo"),
}

data class PomodoroConfig(
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val cyclesBeforeLongBreak: Int = 4,
    val dailyGoalPomodoros: Int = 8,
    val interruptedMinSeconds: Int = 60,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val autoStartBreak: Boolean = false,
    val keepScreenOn: Boolean = false,
    val keepBlockerOnBreak: Boolean = false,
) {
    fun durationMinutes(mode: SessionMode): Int = when (mode) {
        SessionMode.FOCUS -> focusMinutes
        SessionMode.SHORT_BREAK -> shortBreakMinutes
        SessionMode.LONG_BREAK -> longBreakMinutes
    }
}

data class UserSettings(
    val pomodoro: PomodoroConfig = PomodoroConfig(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val autoEnableBlockerOnFocus: Boolean = false,
    val redirectModeEnabled: Boolean = false,
)

data class Subject(
    val id: Long = 0L,
    val name: String,
    val colorToken: String = "primary",
    val isArchived: Boolean = false,
    val topicCount: Int = 0,
    val studiedTopicCount: Int = 0,
)

data class Topic(
    val id: Long = 0L,
    val subjectId: Long,
    val title: String,
    val status: TopicStatus = TopicStatus.NOT_STARTED,
    val lastStudiedAtMillis: Long? = null,
    val notes: String = "",
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
    val reviewIntervalsCsv: String = "",
)

data class ActivityType(
    val id: Long = 0L,
    val name: String,
    val iconName: String = "menu_book",
    val isDefault: Boolean = false,
    val isActive: Boolean = true,
)

data class StudyCycle(
    val id: Long = 0L,
    val name: String,
    val isActive: Boolean = false,
    val currentIndex: Int = 0,
    val completedLaps: Int = 0,
)

data class CycleItem(
    val id: Long = 0L,
    val cycleId: Long,
    val subjectId: Long,
    val targetMinutes: Int,
    val accumulatedMinutes: Int = 0,
    val sortOrder: Int = 0,
    val subjectName: String = "",
    val subjectColorToken: String = "primary",
)

data class WeeklySchedule(
    val id: Long = 0L,
    val name: String,
    val isActive: Boolean = false,
)

data class ScheduleBlock(
    val id: Long = 0L,
    val scheduleId: Long,
    val dayOfWeek: Int, // 1 = Monday .. 7 = Sunday
    val subjectId: Long,
    val targetMinutes: Int,
    val startTimeMinutes: Int? = null, // 0..1439 optional
    val sortOrder: Int = 0,
    val topicId: Long? = null,
    val subjectName: String = "",
    val subjectColorToken: String = "primary",
)

data class ReviewTask(
    val id: Long = 0L,
    val topicId: Long,
    val subjectId: Long,
    val dueDateEpochDay: Long,
    val stageIndex: Int = 0,
    val intervalDays: Int = 1,
    val status: ReviewStatus = ReviewStatus.PENDING,
    val rationale: String = "",
    val completedAtMillis: Long? = null,
    val sourceSessionId: Long? = null,
    val topicTitle: String = "",
    val subjectName: String = "",
    val subjectColorToken: String = "primary",
)

data class TopicReviewSummary(
    val topicId: Long,
    val subjectId: Long,
    val subjectName: String,
    val subjectColorToken: String,
    val topicTitle: String,
    val reviewIntervalsCsv: String,
    val nextPendingDueDay: Long?,
    val hasOverdue: Boolean,
    val hasToday: Boolean,
    val completedCount: Int,
)

data class StudySession(
    val id: Long = 0L,
    val subjectId: Long? = null,
    val topicId: Long? = null,
    val activityTypeId: Long? = null,
    val sourceType: SessionSourceType = SessionSourceType.FREE,
    val cycleItemId: Long? = null,
    val scheduleBlockId: Long? = null,
    val reviewTaskId: Long? = null,
    val mode: SessionMode = SessionMode.FOCUS,
    val status: SessionStatus = SessionStatus.COMPLETED,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val durationSeconds: Int,
    val pomodoroCount: Int = 1,
    val notes: String = "",
    val sessionUid: String? = null,
    val pendingPostSummary: Boolean = false,
    val subjectName: String? = null,
    val topicTitle: String? = null,
    val activityTypeName: String? = null,
)

data class PostSessionResult(
    val sessionId: Long,
    val alreadyRecorded: Boolean,
)

data class BlockRule(
    val id: Long = 0L,
    val targetType: BlockTargetType,
    val identifier: String,
    val displayLabel: String,
    val isEnabled: Boolean = true,
)

data class SessionContext(
    val sourceType: SessionSourceType = SessionSourceType.FREE,
    val subjectId: Long? = null,
    val subjectName: String? = null,
    val topicId: Long? = null,
    val topicTitle: String? = null,
    val activityTypeId: Long? = null,
    val activityTypeName: String? = null,
    val cycleItemId: Long? = null,
    val scheduleBlockId: Long? = null,
    val reviewTaskId: Long? = null,
    val initialNotes: String = "",
    val enableBlocker: Boolean = false,
    val requestReviewAfterSession: Boolean = false,
)

data class ActiveTimerSnapshot(
    val status: TimerStatus = TimerStatus.IDLE,
    val mode: SessionMode = SessionMode.FOCUS,
    val targetDurationMillis: Long = 25 * 60_000L,
    val startedAtWallClockMillis: Long = 0L,
    val segmentStartElapsedMillis: Long = 0L,
    val segmentStartWallClockMillis: Long = 0L,
    val targetEndElapsedMillis: Long = 0L,
    val targetEndWallClockMillis: Long = 0L,
    val bootCount: Int = 0,
    val accumulatedFocusedMillis: Long = 0L,
    val remainingMillisWhenPaused: Long = 25 * 60_000L,
    val completedFocusInRound: Int = 0,
    val activeSessionUid: String? = null,
    val context: SessionContext = SessionContext(),
)

data class PomodoroState(
    val status: TimerStatus = TimerStatus.IDLE,
    val mode: SessionMode = SessionMode.FOCUS,
    val remainingMillis: Long = 25 * 60_000L,
    val totalMillis: Long = 25 * 60_000L,
    val completedFocusInRound: Int = 0,
    val cyclesBeforeLongBreak: Int = 4,
    val todayCompletedPomodoros: Int = 0,
    val dailyGoalPomodoros: Int = 8,
    val todayFocusedSeconds: Int = 0,
    val context: SessionContext = SessionContext(),
    val lastFinishedMode: SessionMode? = null,
    val isBlockerActive: Boolean = false,
) {
    val progress: Float
        get() = if (totalMillis <= 0L) 0f
        else ((totalMillis - remainingMillis).toFloat() / totalMillis.toFloat()).coerceIn(0f, 1f)
}

data class PomodoroTick(
    val remainingMillis: Long = 25 * 60_000L,
    val totalMillis: Long = 25 * 60_000L,
) {
    val progress: Float
        get() = if (totalMillis <= 0L) 0f
        else ((totalMillis - remainingMillis).toFloat() / totalMillis.toFloat()).coerceIn(0f, 1f)
}

data class BlockerPermissionStatus(
    val hasUsageStatsAccess: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val hasVpnPermission: Boolean = false,
    val hasPostNotifications: Boolean = true,
    val hasPrivateDnsConflict: Boolean = false,
    val otherVpnActive: Boolean = false,
    val isServiceRunning: Boolean = false,
    val isVpnRunning: Boolean = false,
    val enforcementMode: BlockerEnforcementMode = BlockerEnforcementMode.OFF,
    val lastBlockedLabel: String? = null,
    val activeDnsServers: List<String> = emptyList(),
)

data class DateRange(
    val startMillis: Long,
    val endMillis: Long,
)

data class SubjectMetric(
    val subjectId: Long?,
    val subjectName: String,
    val colorToken: String,
    val totalSeconds: Int,
    val pomodoros: Int,
    val sharePercent: Float,
)

data class StudyMetrics(
    val totalFocusedSeconds: Int = 0,
    val totalPomodoros: Int = 0,
    val currentStreakDays: Int = 0,
    val bySubject: List<SubjectMetric> = emptyList(),
)

data class ScheduledReviewDraft(
    val stageIndex: Int,
    val intervalDays: Int,
    val dueDateEpochDay: Long,
    val rationale: String,
)

data class InstalledAppInfo(
    val packageName: String,
    val appLabel: String,
)

class DomainValidationException(message: String) : IllegalArgumentException(message)
