package com.example

import android.content.Context
import android.os.SystemClock
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.blocker.RedirectScreen
import com.example.data.AppDatabase
import com.example.data.SettingsDataStore
import com.example.data.StudyRepositoryImpl
import com.example.domain.BlockerCoordinator
import com.example.domain.BlockerPermissionStatus
import com.example.domain.InstalledAppInfo
import com.example.domain.PomodoroState
import com.example.domain.PomodoroTick
import com.example.domain.SessionContext
import com.example.domain.SessionMode
import com.example.domain.TimerStatus
import com.example.domain.UserSettings
import com.example.timer.FocusNotificationDispatcher
import com.example.timer.PomodoroController
import com.example.ui.screens.FocusScreen
import com.example.ui.theme.EditalFocoTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class P2TimerTickIsolationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repo: StudyRepositoryImpl
    private lateinit var settingsStore: SettingsDataStore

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
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = AppDatabase.build(context, inMemory = true)
        repo = StudyRepositoryImpl(db)
        settingsStore = SettingsDataStore(context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `PomodoroController emits tick updates without re-emitting structural state during tick loop`() = runBlocking {
        val blocker = FakeBlockerCoordinator()
        val controller = PomodoroController(
            context = context,
            repository = repo,
            settingsStore = settingsStore,
            notifications = FocusNotificationDispatcher(context),
            blockerCoordinator = blocker,
        )

        val stateEmissions = java.util.concurrent.CopyOnWriteArrayList<PomodoroState>()
        val tickEmissions = java.util.concurrent.CopyOnWriteArrayList<PomodoroTick>()
        val stateJob = launch(kotlinx.coroutines.Dispatchers.IO) { controller.state.collect { stateEmissions += it } }
        val tickJob = launch(kotlinx.coroutines.Dispatchers.IO) { controller.tick.collect { tickEmissions += it } }

        suspend fun awaitCondition(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
            val looper = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            val deadline = System.currentTimeMillis() + timeoutMs
            while (!condition() && System.currentTimeMillis() < deadline) {
                looper.idleFor(java.time.Duration.ofMillis(100))
                delay(20L)
            }
            looper.idle()
            assertTrue("Timed out waiting for condition", condition())
        }

        try {
            settingsStore.updateAutoEnableBlocker(true)
            controller.startWithContext(SessionContext(subjectName = "Penal"), SessionMode.FOCUS)
            awaitCondition { controller.state.value.status == TimerStatus.RUNNING }
            assertTrue(controller.state.value.isBlockerActive)
            assertTrue(blocker.activateCount >= 1)

            // Allow startTickLoop() to emit multiple 500 ms ticks while checking _state stays silent
            delay(50L)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            val stateCountAtStart = stateEmissions.size
            val tickCountAtStart = tickEmissions.size
            awaitCondition(timeoutMs = 5_000L) {
                tickEmissions.size >= tickCountAtStart + 2
            }

            assertTrue("Expected tick emissions while running, got ${tickEmissions.size - tickCountAtStart}",
                tickEmissions.size >= tickCountAtStart + 2)
            assertEquals("Structural PomodoroState must NOT emit during tick loop",
                stateCountAtStart, stateEmissions.size)

            // Pause / Stop still emit structural state and keep blocker synced
            controller.togglePlayPause()
            awaitCondition { controller.state.value.status == TimerStatus.PAUSED }
            assertFalse(controller.state.value.isBlockerActive)
            awaitCondition { blocker.deactivateCount >= 1 }

            controller.stopAndRecord()
            awaitCondition { controller.state.value.status == TimerStatus.IDLE }
            assertEquals(SessionMode.FOCUS, controller.state.value.mode)
        } finally {
            stateJob.cancel()
            tickJob.cancel()
        }
    }

    @Test
    fun `FocusScreen updates timer readout from tickFlow without changing PomodoroState`() {
        val tickFlow = MutableStateFlow(PomodoroTick(remainingMillis = 1_500_000L, totalMillis = 1_500_000L))
        val staticState = PomodoroState(
            status = TimerStatus.RUNNING,
            mode = SessionMode.FOCUS,
            remainingMillis = 1_500_000L,
            totalMillis = 1_500_000L,
        )
        composeRule.setContent {
            EditalFocoTheme {
                FocusScreen(
                    state = staticState,
                    timerTickFlow = tickFlow,
                    settings = UserSettings(),
                    pendingReviewsCount = 0,
                    elapsedFocusedSecondsProvider = { 0 },
                    onSelectMode = {},
                    onConfirmModeSwitch = {},
                    onTogglePlayPause = {},
                    onSkipIdleOrBreak = {},
                    onConfirmSkipFocus = {},
                    onConfirmStop = {},
                    onOpenStartSessionSheet = {},
                    onSaveTimerSettings = {},
                    onRestoreTimerDefaults = {},
                    onOpenStudies = {},
                    onDismissBanner = {},
                )
            }
        }
        composeRule.onNodeWithTag("timer_display", useUnmergedTree = true).assertTextEquals("25:00")

        tickFlow.value = PomodoroTick(remainingMillis = 1_440_000L, totalMillis = 1_500_000L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("timer_display", useUnmergedTree = true).assertTextEquals("24:00")
    }

    @Test
    fun `RedirectScreen renders remaining time from pomodoroTick`() {
        composeRule.setContent {
            EditalFocoTheme {
                RedirectScreen(
                    blockedLabel = "Instagram",
                    pomodoroState = PomodoroState(
                        status = TimerStatus.RUNNING,
                        mode = SessionMode.FOCUS,
                        remainingMillis = 1_500_000L,
                        totalMillis = 1_500_000L,
                    ),
                    pomodoroTick = PomodoroTick(remainingMillis = 900_000L, totalMillis = 1_500_000L),
                    onReturn = {},
                    onPauseAndReturn = {},
                )
            }
        }
        composeRule.onNodeWithTag("redirect_remaining_time", useUnmergedTree = true).assertTextEquals("15:00")
    }
}
