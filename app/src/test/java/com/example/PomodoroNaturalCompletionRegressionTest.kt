package com.example

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.SettingsDataStore
import com.example.data.StudyRepositoryImpl
import com.example.domain.ActiveTimerSnapshot
import com.example.domain.BlockerCoordinator
import com.example.domain.BlockerPermissionStatus
import com.example.domain.InstalledAppInfo
import com.example.domain.PomodoroConfig
import com.example.domain.SessionContext
import com.example.domain.SessionMode
import com.example.domain.SessionStatus
import com.example.domain.Subject
import com.example.domain.TimerStatus
import com.example.domain.Topic
import com.example.timer.FocusNotificationChannels
import com.example.timer.FocusNotificationDispatcher
import com.example.timer.PomodoroController
import java.time.Duration
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowNotificationManager
import org.robolectric.shadows.ShadowSystemClock

/**
 * Regression tests for the self-cancelling tickJob bug on natural completion:
 * startTickLoop() previously invoked completeCurrentSessionLocked() which called
 * stopTickLoop() -> tickJob?.cancel(), cancelling its own coroutine before Room persistence.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PomodoroNaturalCompletionRegressionTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repo: StudyRepositoryImpl
    private lateinit var settingsStore: SettingsDataStore
    private lateinit var notifications: FocusNotificationDispatcher
    private lateinit var blocker: FakeBlockerCoordinator
    private lateinit var alarmManager: ShadowAlarmManager
    private lateinit var notificationManager: ShadowNotificationManager
    private val activeControllers = mutableListOf<PomodoroController>()

    private class FakeBlockerCoordinator : BlockerCoordinator {
        val status = MutableStateFlow(BlockerPermissionStatus())
        override val permissionStatus: StateFlow<BlockerPermissionStatus> = status.asStateFlow()
        var activateCount = 0
        var deactivateCount = 0

        override suspend fun refreshStatus() = Unit
        override fun queryLaunchableApps(): List<InstalledAppInfo> = emptyList()
        override suspend fun activateDuringFocus() { activateCount++ }
        override suspend fun deactivate() { deactivateCount++ }
        override suspend fun setRedirectModeEnabled(enabled: Boolean) = Unit
    }

    @Before
    fun setUp(): Unit = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        shadowOf(context as Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        FocusNotificationChannels.ensureCreated(context)
        db = AppDatabase.build(context, inMemory = true)
        repo = StudyRepositoryImpl(db)
        settingsStore = SettingsDataStore(context)
        notifications = FocusNotificationDispatcher(context)
        blocker = FakeBlockerCoordinator()
        alarmManager = shadowOf(context.getSystemService(AlarmManager::class.java))
        notificationManager = shadowOf(context.getSystemService(NotificationManager::class.java))

        settingsStore.restoreSuggestedDefaults()
        settingsStore.updateAutoEnableBlocker(false)
        settingsStore.setPendingReviewSessionUid(null)
        settingsStore.saveTimerSnapshot(ActiveTimerSnapshot())
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 1)
    }

    @After
    fun tearDown(): Unit = runBlocking {
        activeControllers.forEach { controller ->
            if (controller.state.value.status == TimerStatus.RUNNING ||
                controller.state.value.status == TimerStatus.PAUSED
            ) {
                controller.stopAndRecord()
                idleMainLooper(100L)
            }
        }
        activeControllers.clear()
        settingsStore.setPendingReviewSessionUid(null)
        settingsStore.saveTimerSnapshot(ActiveTimerSnapshot())
        db.close()
    }

    private fun createController(): PomodoroController = PomodoroController(
        context = context,
        repository = repo,
        settingsStore = settingsStore,
        notifications = notifications,
        blockerCoordinator = blocker,
    ).also { activeControllers += it }

    private fun idleMainLooper(millis: Long = 0L) {
        val looper = shadowOf(Looper.getMainLooper())
        if (millis > 0L) looper.idleFor(Duration.ofMillis(millis)) else looper.idle()
    }

    private suspend fun awaitCondition(
        timeoutMs: Long = 3_000L,
        detail: suspend () -> String = { "" },
        condition: suspend () -> Boolean,
    ) {
        try {
            withTimeout(timeoutMs) {
                while (!condition()) {
                    idleMainLooper(50L)
                    delay(10L)
                }
                idleMainLooper()
            }
        } catch (t: Throwable) {
            throw AssertionError("Timed out (${detail()})", t)
        }
    }

    private fun advanceClocks(millis: Long) {
        ShadowSystemClock.advanceBy(Duration.ofMillis(millis))
        idleMainLooper(600L)
    }

    @Test
    fun `natural completion without autoStartBreak persists session once and stops loop`() = runBlocking {
        settingsStore.updatePomodoroConfig(
            PomodoroConfig(
                focusMinutes = 1,
                shortBreakMinutes = 2,
                cyclesBeforeLongBreak = 4,
                autoStartBreak = false,
                keepBlockerOnBreak = false,
            ),
        )
        settingsStore.updateAutoEnableBlocker(true)
        val subjectId = repo.saveSubject(Subject(name = "Constitucional", colorToken = "primary"))
        val topicId = repo.saveTopic(Topic(subjectId = subjectId, title = "Direitos Fundamentais"))

        val controller = createController()
        awaitCondition { controller.state.value.totalMillis == 60_000L }

        controller.startWithContext(
            SessionContext(
                subjectId = subjectId,
                subjectName = "Constitucional",
                topicId = topicId,
                topicTitle = "Direitos Fundamentais",
                requestReviewAfterSession = true,
            ),
            SessionMode.FOCUS,
        )
        awaitCondition { controller.state.value.status == TimerStatus.RUNNING }
        val startedUid = settingsStore.getTimerSnapshotSync().activeSessionUid
        assertNotNull(startedUid)

        advanceClocks(61_000L)
        awaitCondition(detail = { "state=${controller.state.value} sessions=${repo.observeSessions().first().size}" }) {
            controller.state.value.status == TimerStatus.IDLE &&
                controller.state.value.lastFinishedMode == SessionMode.FOCUS
        }

        val sessions = repo.observeSessions().first()
        assertEquals(1, sessions.size)
        val saved = sessions.single()
        assertEquals(SessionStatus.COMPLETED, saved.status)
        assertEquals(1, saved.pomodoroCount)
        assertTrue(saved.pendingPostSummary)
        assertEquals(startedUid, saved.sessionUid)
        assertEquals(startedUid, settingsStore.pendingReviewSessionUidFlow.first())

        assertEquals(SessionMode.SHORT_BREAK, controller.state.value.mode)
        assertEquals(1, controller.state.value.completedFocusInRound)
        assertFalse(controller.state.value.isBlockerActive)
        assertEquals(1, blocker.deactivateCount)
        assertNull(alarmManager.peekNextScheduledAlarm())
        assertNull(notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ONGOING))
        assertNotNull(notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ALERT))

        // Advancing clocks afterwards must not change IDLE tick or create duplicate sessions.
        advanceClocks(15_000L)
        assertEquals(TimerStatus.IDLE, controller.state.value.status)
        assertEquals(120_000L, controller.tick.value.remainingMillis)
        assertEquals(1, repo.observeSessions().first().size)
    }

    @Test
    fun `natural completion with autoStartBreak true keeps single healthy break loop until break ends`() = runBlocking {
        settingsStore.updatePomodoroConfig(
            PomodoroConfig(
                focusMinutes = 1,
                shortBreakMinutes = 1,
                cyclesBeforeLongBreak = 2,
                autoStartBreak = true,
                keepBlockerOnBreak = false,
            ),
        )
        settingsStore.updateAutoEnableBlocker(true)

        val controller = createController()
        awaitCondition { controller.state.value.totalMillis == 60_000L }

        controller.startWithContext(SessionContext(subjectName = "Administrativo"), SessionMode.FOCUS)
        awaitCondition { controller.state.value.status == TimerStatus.RUNNING }

        advanceClocks(61_000L)
        awaitCondition(detail = { "state=${controller.state.value} tick=${controller.tick.value}" }) {
            controller.state.value.mode == SessionMode.SHORT_BREAK &&
                controller.state.value.status == TimerStatus.RUNNING
        }

        val sessionsAfterFocus = repo.observeSessions().first()
        assertEquals(1, sessionsAfterFocus.size)
        assertEquals(SessionStatus.COMPLETED, sessionsAfterFocus.single().status)
        assertEquals(1, controller.state.value.completedFocusInRound)
        val snapAfterFocus = settingsStore.getTimerSnapshotSync()
        assertEquals(SessionMode.SHORT_BREAK, snapAfterFocus.mode)
        assertEquals(TimerStatus.RUNNING, snapAfterFocus.status)
        assertEquals(controller.state.value.completedFocusInRound, snapAfterFocus.completedFocusInRound)
        assertFalse(snapAfterFocus.context.enableBlocker)
        assertFalse(controller.state.value.isBlockerActive)
        assertTrue(blocker.deactivateCount >= 1)
        assertNotNull(alarmManager.peekNextScheduledAlarm())
        assertNotNull(notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ONGOING))
        assertNotNull(notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ALERT))

        // Observe ticks during auto-started break: loop must stay alive (no undue cancellation)
        // and advance accurately by ~10s (no lost ticks or doubled countdown).
        val initialBreakRemaining = controller.tick.value.remainingMillis
        val tickValues = mutableListOf<Long>()
        advanceClocks(10_000L)
        tickValues += controller.tick.value.remainingMillis
        val after10s = tickValues.last()
        assertTrue(
            "Expected break tick to advance ~10s from $initialBreakRemaining, got $after10s",
            after10s in (initialBreakRemaining - 12_000L)..(initialBreakRemaining - 8_000L),
        )

        // Complete the auto-started break naturally; must return to FOCUS IDLE without duplicate focus rows.
        advanceClocks(55_000L)
        awaitCondition(detail = { "state=${controller.state.value} tick=${controller.tick.value}" }) {
            controller.state.value.mode == SessionMode.FOCUS &&
                controller.state.value.status == TimerStatus.IDLE &&
                controller.state.value.lastFinishedMode == SessionMode.SHORT_BREAK
        }
        assertEquals(1, repo.observeSessions().first().size)
        assertNull(alarmManager.peekNextScheduledAlarm())
        assertNull(notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ONGOING))
    }

    @Test
    fun `natural completion with autoStartBreak and keepBlockerOnBreak preserves blocker and break loop`() = runBlocking {
        settingsStore.updatePomodoroConfig(
            PomodoroConfig(
                focusMinutes = 1,
                shortBreakMinutes = 1,
                longBreakMinutes = 1,
                cyclesBeforeLongBreak = 2,
                autoStartBreak = true,
                keepBlockerOnBreak = true,
            ),
        )
        settingsStore.updateAutoEnableBlocker(true)
        settingsStore.saveTimerSnapshot(
            ActiveTimerSnapshot(
                status = TimerStatus.IDLE,
                mode = SessionMode.FOCUS,
                targetDurationMillis = 60_000L,
                remainingMillisWhenPaused = 60_000L,
                completedFocusInRound = 1,
            ),
        )

        val controller = createController()
        awaitCondition { controller.state.value.completedFocusInRound == 1 }

        controller.startWithContext(SessionContext(subjectName = "Tributário"), SessionMode.FOCUS)
        awaitCondition { controller.state.value.status == TimerStatus.RUNNING }
        val activateBefore = blocker.activateCount
        val deactivateBefore = blocker.deactivateCount

        advanceClocks(61_000L)
        awaitCondition {
            controller.state.value.mode == SessionMode.LONG_BREAK &&
                controller.state.value.status == TimerStatus.RUNNING
        }

        assertEquals(1, repo.observeSessions().first().size)
        assertEquals(0, controller.state.value.completedFocusInRound)
        val snapAfterFocus = settingsStore.getTimerSnapshotSync()
        assertEquals(SessionMode.LONG_BREAK, snapAfterFocus.mode)
        assertEquals(TimerStatus.RUNNING, snapAfterFocus.status)
        assertEquals(controller.state.value.completedFocusInRound, snapAfterFocus.completedFocusInRound)
        assertTrue(snapAfterFocus.context.enableBlocker)
        assertTrue(controller.state.value.isBlockerActive)
        assertEquals(deactivateBefore, blocker.deactivateCount)
        assertTrue(blocker.activateCount > activateBefore)
        assertNotNull(alarmManager.peekNextScheduledAlarm())

        val breakStartRemaining = controller.tick.value.remainingMillis
        advanceClocks(15_000L)
        val breakAfter15s = controller.tick.value.remainingMillis
        assertTrue(
            "Expected long-break tick to advance ~15s from $breakStartRemaining, got $breakAfter15s",
            breakAfter15s in (breakStartRemaining - 17_000L)..(breakStartRemaining - 13_000L),
        )

        // Complete the long break naturally and verify blocker deactivates cleanly and session count stays 1.
        advanceClocks(50_000L)
        awaitCondition {
            controller.state.value.mode == SessionMode.FOCUS &&
                controller.state.value.status == TimerStatus.IDLE &&
                controller.state.value.lastFinishedMode == SessionMode.LONG_BREAK
        }
        assertEquals(1, repo.observeSessions().first().size)
        assertFalse(controller.state.value.isBlockerActive)
        assertEquals(deactivateBefore + 1, blocker.deactivateCount)
    }

    @Test
    fun `recoverFromPersistence still completes overdue session using default cancelTickLoop true`() = runBlocking {
        settingsStore.updatePomodoroConfig(
            PomodoroConfig(focusMinutes = 1, shortBreakMinutes = 2, autoStartBreak = false),
        )
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        settingsStore.saveTimerSnapshot(
            ActiveTimerSnapshot(
                status = TimerStatus.RUNNING,
                mode = SessionMode.FOCUS,
                activeSessionUid = "overdue-recovery-uid",
                startedAtWallClockMillis = nowWall - 90_000L,
                targetEndWallClockMillis = nowWall - 30_000L,
                targetEndElapsedMillis = nowElapsed - 30_000L,
                bootCount = 1,
                targetDurationMillis = 60_000L,
            ),
        )

        val controller = createController()
        awaitCondition {
            controller.state.value.status == TimerStatus.IDLE &&
                controller.state.value.lastFinishedMode == SessionMode.FOCUS
        }

        val sessions = repo.observeSessions().first()
        assertEquals(1, sessions.size)
        assertEquals("overdue-recovery-uid", sessions.single().sessionUid)
        assertEquals(SessionStatus.COMPLETED, sessions.single().status)
        assertNull(alarmManager.peekNextScheduledAlarm())
        assertNull(notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ONGOING))
        assertNotNull(notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ALERT))
    }
}
