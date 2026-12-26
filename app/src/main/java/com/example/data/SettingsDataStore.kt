package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.ActiveTimerSnapshot
import com.example.domain.PomodoroConfig
import com.example.domain.PomodoroValidation
import com.example.domain.SessionContext
import com.example.domain.SessionMode
import com.example.domain.SessionSourceType
import com.example.domain.ThemeMode
import com.example.domain.TimerStatus
import com.example.domain.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

internal val Context.editalFocoDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "editalfoco_prefs",
)

class SettingsDataStore(context: Context) {
    private val dataStore = context.applicationContext.editalFocoDataStore

    private object Keys {
        val FOCUS_MIN = intPreferencesKey("focus_minutes")
        val SHORT_BREAK_MIN = intPreferencesKey("short_break_minutes")
        val LONG_BREAK_MIN = intPreferencesKey("long_break_minutes")
        val CYCLES_TO_LONG = intPreferencesKey("cycles_to_long_break")
        val DAILY_GOAL = intPreferencesKey("daily_goal_pomodoros")
        val INTERRUPTED_MIN_SEC = intPreferencesKey("interrupted_min_seconds")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val AUTO_START_BREAK = booleanPreferencesKey("auto_start_break")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val KEEP_BLOCKER_ON_BREAK = booleanPreferencesKey("keep_blocker_on_break")

        val THEME_MODE = stringPreferencesKey("theme_mode")
        // Legacy v4 key kept read-only solely for one-time v4 -> v5 backfill
        val LEGACY_DEFAULT_INTERVALS = stringPreferencesKey("default_review_intervals_csv")
        val V5_TOPIC_INTERVALS_MIGRATED = booleanPreferencesKey("v5_topic_intervals_migrated")
        val AUTO_BLOCKER = booleanPreferencesKey("auto_enable_blocker_on_focus")
        val REDIRECT_MODE = booleanPreferencesKey("redirect_mode_enabled")

        // Preserves user's pre-session review request across kill/reboot until PostSessionSheet completes
        val PENDING_REVIEW_SESSION_UID = stringPreferencesKey("pending_review_session_uid")

        // ActiveTimerSnapshot keys (RN015)
        val T_STATUS = stringPreferencesKey("timer_status")
        val T_MODE = stringPreferencesKey("timer_mode")
        val T_TARGET_MS = longPreferencesKey("timer_target_ms")
        val T_STARTED_WALL = longPreferencesKey("timer_started_wall_ms")
        val T_SEG_ELAPSED = longPreferencesKey("timer_seg_start_elapsed_ms")
        val T_SEG_WALL = longPreferencesKey("timer_seg_start_wall_ms")
        val T_END_ELAPSED = longPreferencesKey("timer_end_elapsed_ms")
        val T_END_WALL = longPreferencesKey("timer_end_wall_ms")
        val T_BOOT_COUNT = intPreferencesKey("timer_boot_count")
        val T_ACCUM_FOCUSED = longPreferencesKey("timer_accum_focused_ms")
        val T_PAUSED_REMAIN = longPreferencesKey("timer_paused_remaining_ms")
        val T_ROUND_COUNT = intPreferencesKey("timer_completed_focus_in_round")
        val T_ACTIVE_SESSION_UID = stringPreferencesKey("timer_active_session_uid")

        val C_SOURCE = stringPreferencesKey("ctx_source_type")
        val C_SUBJECT_ID = longPreferencesKey("ctx_subject_id")
        val C_SUBJECT_NAME = stringPreferencesKey("ctx_subject_name")
        val C_TOPIC_ID = longPreferencesKey("ctx_topic_id")
        val C_TOPIC_TITLE = stringPreferencesKey("ctx_topic_title")
        val C_ACTIVITY_ID = longPreferencesKey("ctx_activity_id")
        val C_ACTIVITY_NAME = stringPreferencesKey("ctx_activity_name")
        val C_CYCLE_ITEM_ID = longPreferencesKey("ctx_cycle_item_id")
        val C_SCHEDULE_BLOCK_ID = longPreferencesKey("ctx_schedule_block_id")
        val C_REVIEW_TASK_ID = longPreferencesKey("ctx_review_task_id")
        val C_NOTES = stringPreferencesKey("ctx_notes")
        val C_BLOCKER = booleanPreferencesKey("ctx_enable_blocker")
        val C_REQUEST_REVIEW = booleanPreferencesKey("ctx_request_review")
    }

    val settingsFlow: Flow<UserSettings> = dataStore.data.map { prefs ->
        UserSettings(
            pomodoro = PomodoroConfig(
                focusMinutes = prefs[Keys.FOCUS_MIN] ?: 25,
                shortBreakMinutes = prefs[Keys.SHORT_BREAK_MIN] ?: 5,
                longBreakMinutes = prefs[Keys.LONG_BREAK_MIN] ?: 15,
                cyclesBeforeLongBreak = prefs[Keys.CYCLES_TO_LONG] ?: 4,
                dailyGoalPomodoros = prefs[Keys.DAILY_GOAL] ?: 8,
                interruptedMinSeconds = prefs[Keys.INTERRUPTED_MIN_SEC] ?: 60,
                soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
                vibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: true,
                autoStartBreak = prefs[Keys.AUTO_START_BREAK] ?: false,
                keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false,
                keepBlockerOnBreak = prefs[Keys.KEEP_BLOCKER_ON_BREAK] ?: false,
            ),
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            autoEnableBlockerOnFocus = prefs[Keys.AUTO_BLOCKER] ?: false,
            redirectModeEnabled = prefs[Keys.REDIRECT_MODE] ?: false,
        )
    }

    val timerSnapshotFlow: Flow<ActiveTimerSnapshot> = dataStore.data.map { prefs ->
        parseSnapshot(prefs)
    }

    val pendingReviewSessionUidFlow: Flow<String?> = dataStore.data.map { prefs ->
        prefs[Keys.PENDING_REVIEW_SESSION_UID]
    }

    val v5TopicIntervalsMigratedFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[Keys.V5_TOPIC_INTERVALS_MIGRATED] ?: false
    }

    suspend fun getSettingsSync(): UserSettings = settingsFlow.first()

    suspend fun getTimerSnapshotSync(): ActiveTimerSnapshot = parseSnapshot(dataStore.data.first())

    suspend fun isV5TopicIntervalsMigrated(): Boolean =
        dataStore.data.first()[Keys.V5_TOPIC_INTERVALS_MIGRATED] ?: false

    suspend fun setV5TopicIntervalsMigrated(migrated: Boolean) {
        dataStore.edit { it[Keys.V5_TOPIC_INTERVALS_MIGRATED] = migrated }
    }

    suspend fun getLegacyDefaultReviewIntervalsCsv(): String? =
        dataStore.data.first()[Keys.LEGACY_DEFAULT_INTERVALS]

    suspend fun setPendingReviewSessionUid(sessionUid: String?) {
        dataStore.edit { setNullableString(it, Keys.PENDING_REVIEW_SESSION_UID, sessionUid) }
    }

    suspend fun updatePomodoroConfig(config: PomodoroConfig) {
        PomodoroValidation.validate(config)
        dataStore.edit { prefs ->
            prefs[Keys.FOCUS_MIN] = config.focusMinutes
            prefs[Keys.SHORT_BREAK_MIN] = config.shortBreakMinutes
            prefs[Keys.LONG_BREAK_MIN] = config.longBreakMinutes
            prefs[Keys.CYCLES_TO_LONG] = config.cyclesBeforeLongBreak
            prefs[Keys.DAILY_GOAL] = config.dailyGoalPomodoros
            prefs[Keys.INTERRUPTED_MIN_SEC] = config.interruptedMinSeconds
            prefs[Keys.SOUND_ENABLED] = config.soundEnabled
            prefs[Keys.VIBRATION_ENABLED] = config.vibrationEnabled
            prefs[Keys.AUTO_START_BREAK] = config.autoStartBreak
            prefs[Keys.KEEP_SCREEN_ON] = config.keepScreenOn
            prefs[Keys.KEEP_BLOCKER_ON_BREAK] = config.keepBlockerOnBreak
        }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun updateAutoEnableBlocker(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_BLOCKER] = enabled }
    }

    suspend fun updateRedirectModeEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.REDIRECT_MODE] = enabled }
    }

    suspend fun restoreSuggestedDefaults() {
        val defaults = UserSettings()
        dataStore.edit { prefs ->
            prefs[Keys.FOCUS_MIN] = defaults.pomodoro.focusMinutes
            prefs[Keys.SHORT_BREAK_MIN] = defaults.pomodoro.shortBreakMinutes
            prefs[Keys.LONG_BREAK_MIN] = defaults.pomodoro.longBreakMinutes
            prefs[Keys.CYCLES_TO_LONG] = defaults.pomodoro.cyclesBeforeLongBreak
            prefs[Keys.DAILY_GOAL] = defaults.pomodoro.dailyGoalPomodoros
            prefs[Keys.INTERRUPTED_MIN_SEC] = defaults.pomodoro.interruptedMinSeconds
            prefs[Keys.SOUND_ENABLED] = defaults.pomodoro.soundEnabled
            prefs[Keys.VIBRATION_ENABLED] = defaults.pomodoro.vibrationEnabled
            prefs[Keys.AUTO_START_BREAK] = defaults.pomodoro.autoStartBreak
            prefs[Keys.KEEP_SCREEN_ON] = defaults.pomodoro.keepScreenOn
            prefs[Keys.KEEP_BLOCKER_ON_BREAK] = defaults.pomodoro.keepBlockerOnBreak
        }
    }

    suspend fun saveTimerSnapshot(snapshot: ActiveTimerSnapshot) {
        dataStore.edit { prefs ->
            prefs[Keys.T_STATUS] = snapshot.status.name
            prefs[Keys.T_MODE] = snapshot.mode.name
            prefs[Keys.T_TARGET_MS] = snapshot.targetDurationMillis
            prefs[Keys.T_STARTED_WALL] = snapshot.startedAtWallClockMillis
            prefs[Keys.T_SEG_ELAPSED] = snapshot.segmentStartElapsedMillis
            prefs[Keys.T_SEG_WALL] = snapshot.segmentStartWallClockMillis
            prefs[Keys.T_END_ELAPSED] = snapshot.targetEndElapsedMillis
            prefs[Keys.T_END_WALL] = snapshot.targetEndWallClockMillis
            prefs[Keys.T_BOOT_COUNT] = snapshot.bootCount
            prefs[Keys.T_ACCUM_FOCUSED] = snapshot.accumulatedFocusedMillis
            prefs[Keys.T_PAUSED_REMAIN] = snapshot.remainingMillisWhenPaused
            prefs[Keys.T_ROUND_COUNT] = snapshot.completedFocusInRound
            setNullableString(prefs, Keys.T_ACTIVE_SESSION_UID, snapshot.activeSessionUid)

            val ctx = snapshot.context
            prefs[Keys.C_SOURCE] = ctx.sourceType.name
            setNullableLong(prefs, Keys.C_SUBJECT_ID, ctx.subjectId)
            setNullableString(prefs, Keys.C_SUBJECT_NAME, ctx.subjectName)
            setNullableLong(prefs, Keys.C_TOPIC_ID, ctx.topicId)
            setNullableString(prefs, Keys.C_TOPIC_TITLE, ctx.topicTitle)
            setNullableLong(prefs, Keys.C_ACTIVITY_ID, ctx.activityTypeId)
            setNullableString(prefs, Keys.C_ACTIVITY_NAME, ctx.activityTypeName)
            setNullableLong(prefs, Keys.C_CYCLE_ITEM_ID, ctx.cycleItemId)
            setNullableLong(prefs, Keys.C_SCHEDULE_BLOCK_ID, ctx.scheduleBlockId)
            setNullableLong(prefs, Keys.C_REVIEW_TASK_ID, ctx.reviewTaskId)
            prefs[Keys.C_NOTES] = ctx.initialNotes
            prefs[Keys.C_BLOCKER] = ctx.enableBlocker
            prefs[Keys.C_REQUEST_REVIEW] = ctx.requestReviewAfterSession
        }
    }

    private fun setNullableLong(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        key: Preferences.Key<Long>,
        value: Long?,
    ) {
        if (value == null) prefs.remove(key) else prefs[key] = value
    }

    private fun setNullableString(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        key: Preferences.Key<String>,
        value: String?,
    ) {
        if (value.isNullOrBlank()) prefs.remove(key) else prefs[key] = value
    }

    private fun parseSnapshot(prefs: Preferences): ActiveTimerSnapshot {
        val status = prefs[Keys.T_STATUS]?.let { runCatching { TimerStatus.valueOf(it) }.getOrNull() }
            ?: TimerStatus.IDLE
        val mode = prefs[Keys.T_MODE]?.let { runCatching { SessionMode.valueOf(it) }.getOrNull() }
            ?: SessionMode.FOCUS
        val sourceType = prefs[Keys.C_SOURCE]?.let { runCatching { SessionSourceType.valueOf(it) }.getOrNull() }
            ?: SessionSourceType.FREE
        return ActiveTimerSnapshot(
            status = status,
            mode = mode,
            targetDurationMillis = prefs[Keys.T_TARGET_MS] ?: 25 * 60_000L,
            startedAtWallClockMillis = prefs[Keys.T_STARTED_WALL] ?: 0L,
            segmentStartElapsedMillis = prefs[Keys.T_SEG_ELAPSED] ?: 0L,
            segmentStartWallClockMillis = prefs[Keys.T_SEG_WALL] ?: 0L,
            targetEndElapsedMillis = prefs[Keys.T_END_ELAPSED] ?: 0L,
            targetEndWallClockMillis = prefs[Keys.T_END_WALL] ?: 0L,
            bootCount = prefs[Keys.T_BOOT_COUNT] ?: 0,
            accumulatedFocusedMillis = prefs[Keys.T_ACCUM_FOCUSED] ?: 0L,
            remainingMillisWhenPaused = prefs[Keys.T_PAUSED_REMAIN] ?: 25 * 60_000L,
            completedFocusInRound = prefs[Keys.T_ROUND_COUNT] ?: 0,
            activeSessionUid = prefs[Keys.T_ACTIVE_SESSION_UID],
            context = SessionContext(
                sourceType = sourceType,
                subjectId = prefs[Keys.C_SUBJECT_ID],
                subjectName = prefs[Keys.C_SUBJECT_NAME],
                topicId = prefs[Keys.C_TOPIC_ID],
                topicTitle = prefs[Keys.C_TOPIC_TITLE],
                activityTypeId = prefs[Keys.C_ACTIVITY_ID],
                activityTypeName = prefs[Keys.C_ACTIVITY_NAME],
                cycleItemId = prefs[Keys.C_CYCLE_ITEM_ID],
                scheduleBlockId = prefs[Keys.C_SCHEDULE_BLOCK_ID],
                reviewTaskId = prefs[Keys.C_REVIEW_TASK_ID],
                initialNotes = prefs[Keys.C_NOTES] ?: "",
                enableBlocker = prefs[Keys.C_BLOCKER] ?: false,
                requestReviewAfterSession = prefs[Keys.C_REQUEST_REVIEW] ?: false,
            ),
        )
    }
}
