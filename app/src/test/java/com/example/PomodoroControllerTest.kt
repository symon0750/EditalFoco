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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PomodoroControllerTest {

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

        // Reset singleton DataStore keys cleanly before each test.
        settingsStore.restoreSuggestedDefaults()
        settingsStore.updateAutoEnableBlocker(false)
        settingsStore.setPendingReviewSessionUid(null)
        settingsStore.saveTimerSnapshot(ActiveTimerSnapshot())
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 1)
    }

    @After
    fun tearDown(): Unit = runBlocking {
        // Stop any running tick loop created by controllers during the test.
        activeControllers.forEach { controller ->
            if (controller.state.value.status == TimerStatus.RUNNING ||
                controller.state.value.status == TimerStatus.PAUSED
            ) {
                controller.stopAndRecord()
                awaitCondition(timeoutMs = 3_000L) {
                    controller.state.value.status == TimerStatus.IDLE
                }
            }
        }
        activeControllers.clear()
        settingsStore.setPendingReviewSessionUid(null)
        settingsStore.saveTimerSnapshot(ActiveTimerSnapshot())
        db.close()
    }

    private fun createController(): PomodoroController {
        val controller = PomodoroController(
            context = context,
            repository = repo,
            settingsStore = settingsStore,
            notifications = notifications,
            blockerCoordinator = blocker,
        )
        activeControllers += controller
        return controller
    }

    private fun idleMainLooper(millis: Long = 0L) {
        val looper = shadowOf(Looper.getMainLooper())
        if (millis > 0L) {
            looper.idleFor(Duration.ofMillis(millis))
        } else {
            looper.idle()
        }
    }

    private suspend fun awaitCondition(
        timeoutMs: Long = 8_000L,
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

    // -------------------------------------------------------------------------
    // M1.1 — Natural completion via real startTickLoop() -> completeCurrentSessionLocked()
    // -------------------------------------------------------------------------

    @Test
    fun `M1_1 focus completes naturally via tick loop with autoStartBreak false`() = runBlocking {
        settingsStore.updatePomodoroConfig(
            PomodoroConfig(
                focusMinutes = 1,
                shortBreakMinutes = 5,
                longBreakMinutes = 15,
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
        assertTrue(controller.state.value.isBlockerActive)
        assertNotNull(alarmManager.peekNextScheduledAlarm())
        assertNotNull(notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ONGOING))

        advanceClocks(61_000L)
        awaitCondition(detail = {
            "state=${controller.state.value} tick=${controller.tick.value} " +
                "alarm=${alarmManager.peekNextScheduledAlarm()} " +
                "ongoingNotif=${notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ONGOING) != null} " +
                "finishedNotif=${notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ALERT) != null} " +
                "deactivateCount=${blocker.deactivateCount} " +
                "sessions=${repo.observeSessions().first().size} " +
                "wall=${System.currentTimeMillis()} elapsed=${SystemClock.elapsedRealtime()}"
        }) {
            controller.state.value.status == TimerStatus.IDLE && controller.state.value.lastFinishedMode == SessionMode.FOCUS
        }

        val sessions = repo.observeSessions().first()
        assertEquals(1, sessions.size)
        val saved = sessions.single()
        assertEquals(SessionMode.FOCUS, saved.mode)
        assertEquals(SessionStatus.COMPLETED, saved.status)
        assertEquals(1, saved.pomodoroCount)
        assertTrue(saved.pendingPostSummary)
        assertEquals(startedUid, saved.sessionUid)
        assertEquals(startedUid, settingsStore.pendingReviewSessionUidFlow.first())

        assertEquals(SessionMode.SHORT_BREAK, controller.state.value.mode)
        assertEquals(TimerStatus.IDLE, controller.state.value.status)
        assertEquals(1, controller.state.value.completedFocusInRound)
        assertFalse(controller.state.value.isBlockerActive)
        assertTrue(blocker.deactivateCount >= 1)
        assertNull(alarmManager.nextScheduledAlarm)
        assertNull(notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ONGOING))
        assertNotNull(notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ALERT))

        val snap = settingsStore.getTimerSnapshotSync()
        assertEquals(TimerStatus.IDLE, snap.status)
        assertEquals(SessionMode.SHORT_BREAK, snap.mode)
        assertEquals(1, snap.completedFocusInRound)
        assertNull(snap.activeSessionUid)
    }

    @Test
    fun `M1_1 focus completes with autoStartBreak true and keepBlockerOnBreak false`() = runBlocking {
        settingsStore.updatePomodoroConfig(
            PomodoroConfig(
                focusMinutes = 1,
                shortBreakMinutes = 2,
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
        awaitCondition(detail = {
            "state=${controller.state.value} tick=${controller.tick.value} " +
                "alarm=${alarmManager.peekNextScheduledAlarm()} " +
                "ongoingNotif=${notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ONGOING) != null} " +
                "finishedNotif=${notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ALERT) != null} " +
                "deactivateCount=${blocker.deactivateCount} " +
                "sessions=${repo.observeSessions().first().size} " +
                "wall=${System.currentTimeMillis()} elapsed=${SystemClock.elapsedRealtime()}"
        }) {
            controller.state.value.mode == SessionMode.SHORT_BREAK && controller.state.value.status == TimerStatus.RUNNING
        }

        val sessions = repo.observeSessions().first()
        assertEquals(1, sessions.size)
        assertEquals(SessionStatus.COMPLETED, sessions.single().status)

        assertEquals(SessionMode.SHORT_BREAK, controller.state.value.mode)
        assertEquals(TimerStatus.RUNNING, controller.state.value.status)
        assertEquals(1, controller.state.value.completedFocusInRound)
        assertFalse(controller.state.value.isBlockerActive)
        assertTrue(blocker.deactivateCount >= 1)
        assertNotNull(alarmManager.nextScheduledAlarm)
        assertNotNull(notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ONGOING))
        assertNotNull(notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ALERT))

        val snap = settingsStore.getTimerSnapshotSync()
        assertEquals(SessionMode.SHORT_BREAK, snap.mode)
        assertEquals(TimerStatus.RUNNING, snap.status)
        assertFalse(snap.context.enableBlocker)
    }

    @Test
    fun `M1_1 focus completes with autoStartBreak true and keepBlockerOnBreak true wrapping to long break`() = runBlocking {
        settingsStore.updatePomodoroConfig(
            PomodoroConfig(
                focusMinutes = 1,
                shortBreakMinutes = 2,
                longBreakMinutes = 3,
                cyclesBeforeLongBreak = 2,
                autoStartBreak = true,
                keepBlockerOnBreak = true,
            ),
        )
        settingsStore.updateAutoEnableBlocker(true)
        // Seed snapshot with 1 completed focus so this completion wraps counter to 0 and enters LONG_BREAK.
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
        awaitCondition(detail = {
            "state=${controller.state.value} tick=${controller.tick.value} " +
                "alarm=${alarmManager.peekNextScheduledAlarm()} " +
                "ongoingNotif=${notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ONGOING) != null} " +
                "finishedNotif=${notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ALERT) != null} " +
                "deactivateCount=${blocker.deactivateCount} " +
                "sessions=${repo.observeSessions().first().size} " +
                "wall=${System.currentTimeMillis()} elapsed=${SystemClock.elapsedRealtime()}"
        }) {
            controller.state.value.mode == SessionMode.LONG_BREAK && controller.state.value.status == TimerStatus.RUNNING
        }

        val sessions = repo.observeSessions().first()
        assertEquals(1, sessions.size)
        assertEquals(SessionStatus.COMPLETED, sessions.single().status)

        assertEquals(SessionMode.LONG_BREAK, controller.state.value.mode)
        assertEquals(TimerStatus.RUNNING, controller.state.value.status)
        assertEquals(0, controller.state.value.completedFocusInRound)
        assertTrue(controller.state.value.isBlockerActive)
        assertEquals("Blocker must NOT deactivate when keepBlockerOnBreak is true", deactivateBefore, blocker.deactivateCount)
        assertTrue("Blocker must re-activate for auto-started break", blocker.activateCount > activateBefore)
        assertNotNull(alarmManager.nextScheduledAlarm)
        assertNotNull(notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ONGOING))

        val snap = settingsStore.getTimerSnapshotSync()
        assertEquals(SessionMode.LONG_BREAK, snap.mode)
        assertEquals(TimerStatus.RUNNING, snap.status)
        assertTrue(snap.context.enableBlocker)
        assertEquals(0, snap.completedFocusInRound)
    }

    // -------------------------------------------------------------------------
    // M1.2 — Mode switch, skip, and selectMode restrictions
    // -------------------------------------------------------------------------

    @Test
    fun `M1_2 selectMode and skipCurrent are restricted during active or paused focus and allowed on paused break`() = runBlocking {
        settingsStore.updateAutoEnableBlocker(true)
        val controller = createController()
        awaitCondition { controller.state.value.status == TimerStatus.IDLE }

        controller.startWithContext(SessionContext(subjectName = "Civil"), SessionMode.FOCUS)
        awaitCondition { controller.state.value.status == TimerStatus.RUNNING }

        // While FOCUS RUNNING: selectMode and skipCurrent must be ignored.
        controller.selectMode(SessionMode.SHORT_BREAK)
        controller.skipCurrent()
        idleMainLooper(100L)
        assertEquals(SessionMode.FOCUS, controller.state.value.mode)
        assertEquals(TimerStatus.RUNNING, controller.state.value.status)

        // While FOCUS PAUSED: selectMode and skipCurrent must still be ignored.
        controller.togglePlayPause()
        awaitCondition { controller.state.value.status == TimerStatus.PAUSED }
        controller.selectMode(SessionMode.LONG_BREAK)
        controller.skipCurrent()
        idleMainLooper(100L)
        assertEquals(SessionMode.FOCUS, controller.state.value.mode)
        assertEquals(TimerStatus.PAUSED, controller.state.value.status)

        // Switch to SHORT_BREAK via confirmModeSwitch, start and then pause it; selectMode must be allowed on paused break.
        controller.confirmModeSwitch(SessionMode.SHORT_BREAK)
        awaitCondition { controller.state.value.mode == SessionMode.SHORT_BREAK && controller.state.value.status == TimerStatus.IDLE }
        controller.togglePlayPause()
        awaitCondition { controller.state.value.mode == SessionMode.SHORT_BREAK && controller.state.value.status == TimerStatus.RUNNING }
        controller.togglePlayPause()
        awaitCondition { controller.state.value.mode == SessionMode.SHORT_BREAK && controller.state.value.status == TimerStatus.PAUSED }

        controller.selectMode(SessionMode.LONG_BREAK)
        awaitCondition {
            controller.state.value.mode == SessionMode.LONG_BREAK &&
                controller.state.value.status == TimerStatus.IDLE
        }
        awaitCondition { settingsStore.getTimerSnapshotSync().mode == SessionMode.LONG_BREAK }
        assertFalse(controller.state.value.isBlockerActive)
        assertEquals(SessionMode.LONG_BREAK, settingsStore.getTimerSnapshotSync().mode)

        // skipCurrent on break resets to FOCUS IDLE without recording INTERRUPTED.
        controller.togglePlayPause()
        awaitCondition { controller.state.value.mode == SessionMode.LONG_BREAK && controller.state.value.status == TimerStatus.RUNNING }
        val sessionsBeforeBreakSkip = repo.observeSessions().first().size
        controller.skipCurrent()
        awaitCondition { controller.state.value.mode == SessionMode.FOCUS && controller.state.value.status == TimerStatus.IDLE }
        assertEquals(sessionsBeforeBreakSkip, repo.observeSessions().first().size)
        assertNull(alarmManager.nextScheduledAlarm)
    }

    @Test
    fun `M1_2 confirmModeSwitch and confirmSkipFocus record INTERRUPTED and keep cycle counter unchanged`() = runBlocking {
        settingsStore.updatePomodoroConfig(
            PomodoroConfig(
                focusMinutes = 25,
                cyclesBeforeLongBreak = 4,
                interruptedMinSeconds = 10,
            ),
        )
        settingsStore.updateAutoEnableBlocker(true)
        val controller = createController()
        awaitCondition { controller.state.value.status == TimerStatus.IDLE }

        // confirmModeSwitch after >= threshold records INTERRUPTED and switches to target mode.
        controller.startWithContext(SessionContext(subjectName = "Penal"), SessionMode.FOCUS)
        awaitCondition { controller.state.value.status == TimerStatus.RUNNING }
        advanceClocks(15_000L)
        controller.confirmModeSwitch(SessionMode.LONG_BREAK)
        awaitCondition { controller.state.value.mode == SessionMode.LONG_BREAK && controller.state.value.status == TimerStatus.IDLE }

        val afterSwitch = repo.observeSessions().first()
        assertEquals(1, afterSwitch.size)
        assertEquals(SessionStatus.INTERRUPTED, afterSwitch.single().status)
        assertEquals(0, afterSwitch.single().pomodoroCount)
        assertEquals(0, controller.state.value.completedFocusInRound)
        assertFalse(controller.state.value.isBlockerActive)
        assertNull(alarmManager.nextScheduledAlarm)

        // confirmSkipFocus after >= threshold records INTERRUPTED and moves to SHORT_BREAK IDLE.
        controller.startWithContext(SessionContext(subjectName = "Processo Penal"), SessionMode.FOCUS)
        awaitCondition { controller.state.value.status == TimerStatus.RUNNING }
        advanceClocks(15_000L)
        controller.confirmSkipFocus()
        awaitCondition { controller.state.value.mode == SessionMode.SHORT_BREAK && controller.state.value.status == TimerStatus.IDLE }

        val afterSkip = repo.observeSessions().first()
        assertEquals(2, afterSkip.size)
        assertTrue(afterSkip.all { it.status == SessionStatus.INTERRUPTED })
        assertEquals(0, controller.state.value.completedFocusInRound)
        assertFalse(controller.state.value.isBlockerActive)
        assertNull(alarmManager.nextScheduledAlarm)
        assertTrue(blocker.deactivateCount >= 2)
    }

    // -------------------------------------------------------------------------
    // M1.3 — pause() and resume()
    // -------------------------------------------------------------------------

    @Test
    fun `M1_3 pause and resume preserve remaining time snapshot alarm and blocker`() = runBlocking {
        settingsStore.updateAutoEnableBlocker(true)
        val controller = createController()
        awaitCondition { controller.state.value.status == TimerStatus.IDLE }

        controller.startWithContext(SessionContext(subjectName = "Ética"), SessionMode.FOCUS)
        awaitCondition { controller.state.value.status == TimerStatus.RUNNING }
        assertTrue(controller.state.value.isBlockerActive)
        assertNotNull(alarmManager.nextScheduledAlarm)
        val activateInitial = blocker.activateCount

        advanceClocks(90_000L)
        controller.togglePlayPause()
        awaitCondition { controller.state.value.status == TimerStatus.PAUSED }
        awaitCondition { blocker.deactivateCount >= 1 }

        val pausedRemaining = controller.state.value.remainingMillis
        assertTrue("Expected ~23m30s left, got $pausedRemaining", pausedRemaining in 1_400_000L..1_415_000L)
        assertEquals(pausedRemaining, controller.tick.value.remainingMillis)
        assertFalse(controller.state.value.isBlockerActive)
        assertNull(alarmManager.nextScheduledAlarm)
        assertNull(notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ONGOING))

        val pausedSnap = settingsStore.getTimerSnapshotSync()
        assertEquals(TimerStatus.PAUSED, pausedSnap.status)
        assertEquals(pausedRemaining, pausedSnap.remainingMillisWhenPaused)
        assertTrue(pausedSnap.accumulatedFocusedMillis >= 89_000L)

        // Advancing clocks while paused must not reduce remaining time.
        advanceClocks(60_000L)
        assertEquals(pausedRemaining, controller.tick.value.remainingMillis)

        // Resume restores RUNNING, alarm, notification, blocker, and tick decrement.
        controller.togglePlayPause()
        awaitCondition { controller.state.value.status == TimerStatus.RUNNING }
        awaitCondition { blocker.activateCount > activateInitial }
        assertTrue(controller.state.value.isBlockerActive)
        assertEquals(pausedRemaining, controller.state.value.remainingMillis)
        assertNotNull(alarmManager.nextScheduledAlarm)
        assertNotNull(notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ONGOING))
        assertEquals(TimerStatus.RUNNING, settingsStore.getTimerSnapshotSync().status)

        advanceClocks(30_000L)
        awaitCondition { controller.tick.value.remainingMillis <= pausedRemaining - 25_000L }
    }

    // -------------------------------------------------------------------------
    // M1.4 — recoverFromPersistence()
    // -------------------------------------------------------------------------

    @Test
    fun `M1_4 recoverFromPersistence restores PAUSED snapshot without starting tick loop`() = runBlocking {
        settingsStore.saveTimerSnapshot(
            ActiveTimerSnapshot(
                status = TimerStatus.PAUSED,
                mode = SessionMode.FOCUS,
                targetDurationMillis = 1_500_000L,
                remainingMillisWhenPaused = 600_000L,
                completedFocusInRound = 2,
                accumulatedFocusedMillis = 900_000L,
                context = SessionContext(subjectName = "Direito", enableBlocker = true),
            ),
        )

        val controller = createController()
        awaitCondition {
            controller.state.value.status == TimerStatus.PAUSED &&
                controller.state.value.remainingMillis == 600_000L
        }

        assertEquals(SessionMode.FOCUS, controller.state.value.mode)
        assertEquals(2, controller.state.value.completedFocusInRound)
        assertEquals("Direito", controller.state.value.context.subjectName)
        assertEquals(600_000L, controller.tick.value.remainingMillis)
        assertFalse(controller.state.value.isBlockerActive)
        assertNull(alarmManager.nextScheduledAlarm)
        assertNull(notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ONGOING))

        // Tick loop must not be running while paused.
        advanceClocks(10_000L)
        assertEquals(600_000L, controller.tick.value.remainingMillis)
    }

    @Test
    fun `M1_4 recoverFromPersistence uses monotonic clock when bootCount matches`() = runBlocking {
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 7)
        settingsStore.saveTimerSnapshot(
            ActiveTimerSnapshot(
                status = TimerStatus.RUNNING,
                mode = SessionMode.FOCUS,
                targetDurationMillis = 600_000L,
                startedAtWallClockMillis = nowWall - 120_000L,
                segmentStartElapsedMillis = nowElapsed - 120_000L,
                segmentStartWallClockMillis = nowWall - 120_000L,
                targetEndElapsedMillis = nowElapsed + 480_000L,
                // Skew wall clock far away to prove monotonic clock is selected.
                targetEndWallClockMillis = nowWall + 9_999_000L,
                bootCount = 7,
                context = SessionContext(subjectName = "Português", enableBlocker = true),
            ),
        )

        val controller = createController()
        awaitCondition { controller.state.value.status == TimerStatus.RUNNING }
        awaitCondition { blocker.activateCount >= 1 }

        val remaining = controller.state.value.remainingMillis
        assertTrue("Expected monotonic remaining ~480s, got $remaining", remaining in 475_000L..482_000L)
        assertTrue(controller.state.value.isBlockerActive)
        assertNotNull(alarmManager.nextScheduledAlarm)
        assertNotNull(notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ONGOING))

        advanceClocks(10_000L)
        awaitCondition(detail = { "rem=${controller.tick.value.remainingMillis} prev=$remaining wall=${System.currentTimeMillis()} elapsed=${SystemClock.elapsedRealtime()} targetElapsed=${nowElapsed + 480_000L}" }) {
            controller.tick.value.remainingMillis <= remaining - 5_000L
        }
    }

    @Test
    fun `M1_4 recoverFromPersistence falls back to wall clock when bootCount differs`() = runBlocking {
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val targetWallEnd = nowWall + 300_000L
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 8)
        settingsStore.saveTimerSnapshot(
            ActiveTimerSnapshot(
                status = TimerStatus.RUNNING,
                mode = SessionMode.FOCUS,
                targetDurationMillis = 600_000L,
                startedAtWallClockMillis = nowWall - 300_000L,
                segmentStartElapsedMillis = nowElapsed - 1_000L,
                segmentStartWallClockMillis = nowWall - 300_000L,
                // Skew monotonic clock far away to prove wall-clock fallback is selected.
                targetEndElapsedMillis = nowElapsed + 9_999_000L,
                targetEndWallClockMillis = targetWallEnd,
                bootCount = 3,
                context = SessionContext(subjectName = "RLM", enableBlocker = true),
            ),
        )

        val controller = createController()
        awaitCondition { controller.state.value.status == TimerStatus.RUNNING }
        awaitCondition { blocker.activateCount >= 1 }

        val remaining = controller.state.value.remainingMillis
        assertTrue("Expected wall-clock fallback ~300s, got $remaining", remaining in 295_000L..302_000L)
        assertTrue(controller.state.value.isBlockerActive)
        val scheduledAlarm = alarmManager.peekNextScheduledAlarm()
        assertNotNull(scheduledAlarm)
        assertEquals(targetWallEnd, scheduledAlarm?.triggerAtMs)
        assertNotNull(notificationManager.getNotification(FocusNotificationChannels.NOTIF_ID_TIMER_ONGOING))

        // Advancing only monotonic elapsedRealtime (Robolectric ShadowSystemClock.advanceBy)
        // must keep wall-clock fallback near ~300s instead of jumping to the skewed ~9999s monotonic target.
        advanceClocks(10_000L)
        assertTrue(
            "Wall-clock fallback tick must stay near ~300s, got ${controller.tick.value.remainingMillis}",
            controller.tick.value.remainingMillis in 290_000L..302_000L,
        )
    }

    // -------------------------------------------------------------------------
    // M1.5 — settingsFlow updates in IDLE vs RUNNING
    // -------------------------------------------------------------------------

    @Test
    fun `M1_5 settingsFlow updates durations in IDLE and preserves active session remaining in RUNNING`() = runBlocking {
        val controller = createController()
        awaitCondition { controller.state.value.status == TimerStatus.IDLE }

        // In IDLE: durations, tick, daily goal, and cyclesBeforeLongBreak update immediately.
        settingsStore.updatePomodoroConfig(
            PomodoroConfig(
                focusMinutes = 40,
                cyclesBeforeLongBreak = 6,
                dailyGoalPomodoros = 12,
            ),
        )
        awaitCondition {
            controller.state.value.totalMillis == 2_400_000L &&
                controller.state.value.dailyGoalPomodoros == 12 &&
                controller.state.value.cyclesBeforeLongBreak == 6
        }
        assertEquals(2_400_000L, controller.state.value.remainingMillis)
        assertEquals(2_400_000L, controller.tick.value.remainingMillis)
        assertEquals(2_400_000L, controller.tick.value.totalMillis)

        // Start a 40-minute session and let 30s pass.
        controller.startWithContext(SessionContext(subjectName = "Informática"), SessionMode.FOCUS)
        awaitCondition { controller.state.value.status == TimerStatus.RUNNING }
        advanceClocks(30_000L)
        awaitCondition { controller.tick.value.remainingMillis <= 2_375_000L }
        val tickBeforeSettingsChange = controller.tick.value.remainingMillis
        val stateRemainBefore = controller.state.value.remainingMillis

        // In RUNNING: daily goal and cycles update, active duration and remaining stay intact.
        settingsStore.updatePomodoroConfig(
            PomodoroConfig(
                focusMinutes = 15,
                cyclesBeforeLongBreak = 3,
                dailyGoalPomodoros = 9,
            ),
        )
        awaitCondition {
            controller.state.value.dailyGoalPomodoros == 9 &&
                controller.state.value.cyclesBeforeLongBreak == 3
        }
        assertEquals(TimerStatus.RUNNING, controller.state.value.status)
        assertEquals(2_400_000L, controller.state.value.totalMillis)
        assertEquals(stateRemainBefore, controller.state.value.remainingMillis)
        assertTrue(
            "Active tick must not reset to new 15min duration, got ${controller.tick.value.remainingMillis}",
            controller.tick.value.remainingMillis in (tickBeforeSettingsChange - 2_000L)..tickBeforeSettingsChange,
        )
    }
}
