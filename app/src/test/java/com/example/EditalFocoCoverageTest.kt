package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.SettingsDataStore
import com.example.data.StudyRepositoryImpl
import com.example.domain.ActiveTimerSnapshot
import com.example.domain.ActivityType
import com.example.domain.BlockerCoordinator
import com.example.domain.BlockerPermissionStatus
import com.example.domain.CycleItem
import com.example.domain.DateUtils
import com.example.domain.InstalledAppInfo
import com.example.domain.ScheduledReviewDraft
import com.example.domain.SessionContext
import com.example.domain.SessionMode
import com.example.domain.SessionSourceType
import com.example.domain.SessionStatus
import com.example.domain.StudyCycle
import com.example.domain.StudySession
import com.example.domain.Subject
import com.example.domain.ThemeMode
import com.example.domain.TimerStatus
import com.example.domain.Topic
import com.example.timer.FocusNotificationDispatcher
import com.example.timer.PomodoroController
import com.example.ui.components.StartSessionSheet
import com.example.ui.navigation.EditalFocoAppUI
import com.example.ui.screens.focus.PostSessionSheet
import com.example.ui.screens.planner.PlannerScreen
import com.example.ui.theme.EditalFocoTheme
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class EditalFocoCoverageTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: EditalFocoApp
    private lateinit var db: AppDatabase
    private lateinit var repo: StudyRepositoryImpl

    private class FakeBlockerCoordinator : BlockerCoordinator {
        override val permissionStatus: Flow<BlockerPermissionStatus> =
            MutableStateFlow(BlockerPermissionStatus())
        override suspend fun refreshStatus() = Unit
        override suspend fun activateDuringFocus() = Unit
        override suspend fun deactivate() = Unit
        override suspend fun setRedirectModeEnabled(enabled: Boolean) = Unit
        override fun queryLaunchableApps(): List<InstalledAppInfo> = emptyList()
    }

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        db = AppDatabase.build(app, inMemory = true)
        repo = StudyRepositoryImpl(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `CT037 CT044 crash recovery persists review request only on COMPLETED focus`() = runBlocking(Dispatchers.IO) {
        withTimeout(15_000L) {
            val settingsStore = SettingsDataStore(app)
            try {
                settingsStore.saveTimerSnapshot(ActiveTimerSnapshot())
                settingsStore.setPendingReviewSessionUid(null)

                val subId = repo.saveSubject(Subject(name = "Direito Tributário"))
                val topicId = repo.saveTopic(Topic(subjectId = subId, title = "Impostos Federais"))
                repo.saveSelectedReviews(
                    topicId = topicId,
                    drafts = listOf(ScheduledReviewDraft(0, 1, DateUtils.todayEpochDay() + 1, "D+1")),
                )
                val review = repo.observeReviewTasks().first().first()
                val cycleId = repo.saveCycle(StudyCycle(name = "Ciclo MP", isActive = true))
                val item1 = repo.saveCycleItem(CycleItem(cycleId = cycleId, subjectId = subId, targetMinutes = 50))

                val now = System.currentTimeMillis()
                val uidA = "uid-ct037-pre-commit"
                val uidB = "uid-ct037-post-commit"
                val ctxWithReview = SessionContext(
                    sourceType = SessionSourceType.CYCLE,
                    subjectId = subId,
                    subjectName = "Direito Tributário",
                    topicId = topicId,
                    topicTitle = "Impostos Federais",
                    cycleItemId = item1,
                    reviewTaskId = null,
                    requestReviewAfterSession = true,
                )

                // (a) Crash BEFORE Room commit with requestReviewAfterSession = true
                settingsStore.saveTimerSnapshot(
                    ActiveTimerSnapshot(
                        status = TimerStatus.RUNNING,
                        mode = SessionMode.FOCUS,
                        targetDurationMillis = 1_500_000L,
                        startedAtWallClockMillis = now - 1_600_000L,
                        segmentStartElapsedMillis = 10L,
                        segmentStartWallClockMillis = now - 1_600_000L,
                        targetEndElapsedMillis = 1_500_010L,
                        targetEndWallClockMillis = now - 100_000L,
                        bootCount = -999,
                        activeSessionUid = uidA,
                        context = ctxWithReview,
                    ),
                )

                val controller = PomodoroController(
                    context = app,
                    repository = repo,
                    settingsStore = settingsStore,
                    notifications = FocusNotificationDispatcher(app),
                    blockerCoordinator = FakeBlockerCoordinator(),
                )
                controller.recoverFromPersistence()

                val afterA = repo.observeSessions().first()
                assertEquals(1, afterA.size)
                assertEquals(uidA, afterA.single().sessionUid)
                assertTrue(afterA.single().pendingPostSummary)
                assertEquals(uidA, settingsStore.pendingReviewSessionUidFlow.first())
                assertEquals(25, repo.observeCycleItems(cycleId).first().first().accumulatedMinutes)
                assertEquals("PENDING", repo.observeReviewTasks().first().first { it.id == review.id }.status.name)

                // (b) Crash AFTER Room commit and BEFORE DataStore reset: must NOT duplicate
                repo.recordSessionAndAdvanceIdempotent(
                    StudySession(
                        subjectId = subId,
                        topicId = topicId,
                        sourceType = SessionSourceType.CYCLE,
                        cycleItemId = item1,
                        mode = SessionMode.FOCUS,
                        status = SessionStatus.COMPLETED,
                        startedAtMillis = now - 1_500_000L,
                        endedAtMillis = now,
                        durationSeconds = 1_500,
                        pomodoroCount = 1,
                        sessionUid = uidB,
                        pendingPostSummary = true,
                    ),
                )
                settingsStore.saveTimerSnapshot(
                    ActiveTimerSnapshot(
                        status = TimerStatus.RUNNING,
                        mode = SessionMode.FOCUS,
                        targetDurationMillis = 1_500_000L,
                        startedAtWallClockMillis = now - 1_600_000L,
                        segmentStartElapsedMillis = 10L,
                        segmentStartWallClockMillis = now - 1_600_000L,
                        targetEndElapsedMillis = 1_500_010L,
                        targetEndWallClockMillis = now - 100_000L,
                        bootCount = -999,
                        activeSessionUid = uidB,
                        context = ctxWithReview.copy(requestReviewAfterSession = false),
                    ),
                )
                controller.recoverFromPersistence()

                assertEquals(2, repo.observeSessions().first().size)
                assertEquals(0, repo.observeCycleItems(cycleId).first().first().accumulatedMinutes)
                assertEquals(1, repo.observeActiveCycle().first()!!.completedLaps)
                assertNotNull(repo.observePendingPostSummarySession().first())
            } finally {
                settingsStore.saveTimerSnapshot(ActiveTimerSnapshot())
                settingsStore.setPendingReviewSessionUid(null)
            }
        }
    }

    @Test
    fun `CT010 CT032 start session sheet locks review link omits blocker switch and renders all activities`() {
        val topics = (1..14).map { idx -> Topic(id = idx.toLong(), subjectId = 1L, title = "Assunto $idx") }
        val activities = (1..10).map { idx -> ActivityType(id = idx.toLong(), name = "Atividade $idx", iconName = "menu_book", isActive = true) }
        var startedContext: SessionContext? = null

        composeRule.setContent {
            EditalFocoTheme {
                StartSessionSheet(
                    initialContext = SessionContext(
                        sourceType = SessionSourceType.REVIEW,
                        subjectId = 1L,
                        subjectName = "Constitucional",
                        topicId = 5L,
                        topicTitle = "Assunto 5",
                        reviewTaskId = 77L,
                    ),
                    subjects = listOf(Subject(id = 1L, name = "Constitucional")),
                    topics = topics,
                    activityTypes = activities,
                    activeCycleItems = emptyList(),
                    todayScheduleBlocks = emptyList(),
                    onApplyContext = {},
                    onStartFocus = { startedContext = it },
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("start_sheet_blocker_switch").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("context_schedule_review_checkbox").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("start_activity_chip_10").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("context_notes_input").performScrollTo().performTextInput("Revisar súmulas")
        composeRule.onNodeWithTag("context_start_focus_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        val ctx = requireNotNull(startedContext)
        assertEquals(SessionSourceType.REVIEW, ctx.sourceType)
        assertEquals(77L, ctx.reviewTaskId)
        assertEquals(10L, ctx.activityTypeId)
        assertEquals("Revisar súmulas", ctx.initialNotes)
    }

    @Test
    fun `CT034 start session sheet shows all 15 topics and review checkbox when not locked review`() {
        val topics = (1..15).map { idx -> Topic(id = idx.toLong(), subjectId = 1L, title = "Tópico Completo $idx") }
        var appliedContext: SessionContext? = null

        composeRule.setContent {
            EditalFocoTheme {
                StartSessionSheet(
                    initialContext = SessionContext(
                        sourceType = SessionSourceType.FREE,
                        subjectId = 1L,
                        subjectName = "Penal",
                    ),
                    subjects = listOf(Subject(id = 1L, name = "Penal")),
                    topics = topics,
                    activityTypes = listOf(ActivityType(id = 1L, name = "Lei Seca", iconName = "balance")),
                    activeCycleItems = emptyList(),
                    todayScheduleBlocks = emptyList(),
                    onApplyContext = { appliedContext = it },
                    onStartFocus = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("start_topic_chip_15").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("context_schedule_review_checkbox").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("context_apply_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(15L, appliedContext?.topicId)
        assertTrue(appliedContext?.requestReviewAfterSession == true)
    }

    @Test
    fun `CT040 post session sheet highlights requested review and separates close actions`() {
        var tempCloses = 0
        var savedNote: String? = null
        var permDismisses = 0
        var reviewTrigger: Pair<Long, Long>? = null
        val sampleSession = StudySession(
            id = 9L,
            subjectId = 1L,
            subjectName = "Civil",
            topicId = 2L,
            topicTitle = "Contratos",
            activityTypeName = "Questões",
            mode = SessionMode.FOCUS,
            status = SessionStatus.COMPLETED,
            startedAtMillis = System.currentTimeMillis() - 1_500_000L,
            endedAtMillis = System.currentTimeMillis(),
            durationSeconds = 1_500,
            pomodoroCount = 1,
            notes = "Nota inicial",
            pendingPostSummary = true,
        )

        composeRule.setContent {
            EditalFocoTheme {
                PostSessionSheet(
                    session = sampleSession,
                    reviewRequested = true,
                    onSaveAndComplete = { savedNote = it },
                    onTemporaryClose = { tempCloses++ },
                    onDismissPermanently = { permDismisses++ },
                    onScheduleReviews = { tId, sId -> reviewTrigger = tId to sId },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("post_session_saved_badge").assertIsDisplayed()
        composeRule.onNodeWithText("Confirmar datas de revisão").performScrollTo().performClick()
        assertEquals(2L to 9L, reviewTrigger)

        composeRule.onNodeWithTag("post_session_temp_close_button").performClick()
        composeRule.onNodeWithTag("post_session_later_button").performScrollTo().performClick()
        assertEquals(2, tempCloses)
        assertNull(savedNote)

        composeRule.onNodeWithTag("post_session_notes_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("post_session_notes_input").performTextInput("Nota revisada")
        composeRule.onNodeWithTag("post_session_complete_button").performScrollTo().performClick()
        assertEquals("Nota revisada", savedNote)

        composeRule.onNodeWithTag("post_session_dismiss_perm_button").performScrollTo().performClick()
        assertEquals(1, permDismisses)
    }

    @Test
    fun `CT045 Estudos renders four independent accordions`() {
        val vm = MainViewModel(app)
        composeRule.setContent {
            EditalFocoTheme {
                PlannerScreen(
                    viewModel = vm,
                    initialSectionIndex = 0,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studies_accordion_subjects").assertIsDisplayed()
        composeRule.onNodeWithTag("studies_accordion_cycles").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        // Both Disciplinas button and Ciclos button should remain visible simultaneously
        composeRule.onNodeWithTag("add_subject_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("add_cycle_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("studies_accordion_schedules").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("studies_accordion_reviews").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `CT018 CT003 navigation uses 4 v4 tabs Settings centralizes blocker and Metrics has 3 KPIs`() {
        val vm = MainViewModel(app)
        composeRule.setContent {
            EditalFocoTheme {
                EditalFocoAppUI(viewModel = vm)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_focus").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_planner").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_metrics").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_settings").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Plano").fetchSemanticsNodes().isEmpty())

        // Settings: theme + centralized auto blocker switch + no defaultPlanningMode
        composeRule.onNodeWithTag("nav_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_auto_blocker_switch").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("theme_chip_dark").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onNodeWithTag("theme_chip_dark")
                .fetchSemanticsNode()
                .config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Selected) { false }
        }
        val persistedTheme = runBlocking(Dispatchers.IO) {
            app.container.settingsDataStore.getSettingsSync().themeMode
        }
        assertEquals(ThemeMode.DARK, persistedTheme)
        assertTrue(composeRule.onAllNodesWithText("Modo padrão do Resumo de hoje em Foco").fetchSemanticsNodes().isEmpty())

        // Metrics: 3 KPIs and no manual session entry
        composeRule.onNodeWithTag("nav_metrics").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("metrics_kpi_total_time").assertIsDisplayed()
        composeRule.onNodeWithTag("metrics_kpi_pomodoros").assertIsDisplayed()
        composeRule.onNodeWithTag("metrics_kpi_streak").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("add_manual_session_button").fetchSemanticsNodes().isEmpty())
    }
}
