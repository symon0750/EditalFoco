package com.example

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.StudyRepositoryImpl
import com.example.domain.BlockTargetType
import com.example.domain.CycleItem
import com.example.domain.DateUtils
import com.example.domain.DomainValidationException
import com.example.domain.MetricsPeriod
import com.example.domain.PomodoroState
import com.example.domain.ScheduledReviewDraft
import com.example.domain.SessionMode
import com.example.domain.SessionSourceType
import com.example.domain.SessionStatus
import com.example.domain.StudyCycle
import com.example.domain.StudySession
import com.example.domain.Subject
import com.example.domain.TimerStatus
import com.example.domain.Topic
import com.example.domain.UserSettings
import com.example.ui.screens.FocusScreen
import com.example.ui.theme.EditalFocoTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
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
class EditalFocoRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var db: AppDatabase
    private lateinit var repo: StudyRepositoryImpl

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = AppDatabase.build(context, inMemory = true)
        repo = StudyRepositoryImpl(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `database seeds default activity types without review profiles`() = runTest {
        val activities = repo.observeActivityTypes().first()
        assertTrue(activities.size >= 10)
        assertTrue(activities.any { it.name == "Livro / Apostila" })
    }

    @Test
    fun `subject name uniqueness allows reusing archived name and blocks delete when in cycle`() = runTest {
        val id1 = repo.saveSubject(Subject(name = "Direito Penal"))
        val dupError = runCatching {
            repo.saveSubject(Subject(name = "direito penal "))
        }.exceptionOrNull()
        assertTrue(dupError is DomainValidationException)

        repo.archiveSubject(id1, true)
        val id2 = repo.saveSubject(Subject(name = "Direito Penal"))
        assertTrue(id2 != id1)

        val cycleId = repo.saveCycle(StudyCycle(name = "Ciclo TJ", isActive = true))
        repo.saveCycleItem(CycleItem(cycleId = cycleId, subjectId = id2, targetMinutes = 50))
        val deleteError = runCatching { repo.deleteSubject(id2) }.exceptionOrNull()
        assertTrue(deleteError is DomainValidationException)
    }

    @Test
    fun `block rules enforce composite unique index and normalize domain`() = runTest {
        repo.addBlockRule(BlockTargetType.WEBSITE_DOMAIN, "https://www.instagram.com/explore", "Instagram")
        val dup = runCatching {
            repo.addBlockRule(BlockTargetType.WEBSITE_DOMAIN, "instagram.com", "Instagram 2")
        }.exceptionOrNull()
        assertTrue(dup is DomainValidationException)
    }

    @Test
    fun `atomic session record updates cycle pointer and completes linked review`() = runTest {
        val subId = repo.saveSubject(Subject(name = "Constitucional"))
        val topicId = repo.saveTopic(Topic(subjectId = subId, title = "Direitos Fundamentais"))
        val today = DateUtils.todayEpochDay()

        val saved = repo.saveSelectedReviews(
            topicId = topicId,
            drafts = listOf(ScheduledReviewDraft(0, 1, today + 1, "Revisão D+1")),
        )
        assertEquals(1, saved)
        val firstReview = repo.observeReviewTasks().first().first()

        val cycleId = repo.saveCycle(StudyCycle(name = "Principal", isActive = true))
        val item1 = repo.saveCycleItem(CycleItem(cycleId = cycleId, subjectId = subId, targetMinutes = 25))
        repo.saveCycleItem(CycleItem(cycleId = cycleId, subjectId = subId, targetMinutes = 25))

        val now = System.currentTimeMillis()
        repo.recordSessionAndAdvance(
            StudySession(
                subjectId = subId,
                topicId = topicId,
                sourceType = SessionSourceType.CYCLE,
                cycleItemId = item1,
                reviewTaskId = firstReview.id,
                mode = SessionMode.FOCUS,
                status = SessionStatus.COMPLETED,
                startedAtMillis = now - 1_500_000L,
                endedAtMillis = now,
                durationSeconds = 1_500,
                pomodoroCount = 1,
                notes = "Art. 5º",
            ),
        )

        val updatedCycle = repo.observeActiveCycle().first()
        assertNotNull(updatedCycle)
        assertEquals(1, updatedCycle!!.currentIndex)

        val updatedReview = repo.observeReviewTasks().first().first { it.id == firstReview.id }
        assertEquals("COMPLETED", updatedReview.status.name)
    }

    @Test
    fun `CT036 idempotent session record prevents duplicate row double cycle advance and review re-completion`() = runTest {
        val subId = repo.saveSubject(Subject(name = "Administrativo"))
        val topicId = repo.saveTopic(Topic(subjectId = subId, title = "Atos Administrativos"))
        repo.saveSelectedReviews(
            topicId = topicId,
            drafts = listOf(ScheduledReviewDraft(0, 1, DateUtils.todayEpochDay() + 1, "Revisão D+1")),
        )
        val review = repo.observeReviewTasks().first().first()

        val cycleId = repo.saveCycle(StudyCycle(name = "Ciclo PF", isActive = true))
        val item1 = repo.saveCycleItem(CycleItem(cycleId = cycleId, subjectId = subId, targetMinutes = 60))
        val now = System.currentTimeMillis()

        val session = StudySession(
            subjectId = subId,
            topicId = topicId,
            sourceType = SessionSourceType.CYCLE,
            cycleItemId = item1,
            reviewTaskId = review.id,
            mode = SessionMode.FOCUS,
            status = SessionStatus.COMPLETED,
            startedAtMillis = now - 1_500_000L,
            endedAtMillis = now,
            durationSeconds = 1_500,
            pomodoroCount = 1,
            notes = "Resumo inicial",
            sessionUid = "uid-ct036-001",
            pendingPostSummary = true,
        )

        val first = repo.recordSessionAndAdvanceIdempotent(session)
        val second = repo.recordSessionAndAdvanceIdempotent(session)

        assertFalse(first.alreadyRecorded)
        assertTrue(second.alreadyRecorded)
        assertEquals(first.sessionId, second.sessionId)
        assertEquals(1, repo.observeSessions().first().size)
        assertEquals(25, repo.observeCycleItems(cycleId).first().first { it.id == item1 }.accumulatedMinutes)
        assertEquals("COMPLETED", repo.observeReviewTasks().first().first { it.id == review.id }.status.name)
    }

    @Test
    fun `CT038 interrupted session above threshold advances cycle minutes without pomodoro or review completion`() = runTest {
        val subId = repo.saveSubject(Subject(name = "Processo Civil"))
        val topicId = repo.saveTopic(Topic(subjectId = subId, title = "Tutela Provisória"))
        repo.saveSelectedReviews(
            topicId = topicId,
            drafts = listOf(ScheduledReviewDraft(0, 1, DateUtils.todayEpochDay() + 1, "Revisão D+1")),
        )
        val review = repo.observeReviewTasks().first().first()

        val cycleId = repo.saveCycle(StudyCycle(name = "Ciclo TRT", isActive = true))
        val item1 = repo.saveCycleItem(CycleItem(cycleId = cycleId, subjectId = subId, targetMinutes = 50))
        val now = System.currentTimeMillis()

        val interrupted = StudySession(
            subjectId = subId,
            topicId = topicId,
            sourceType = SessionSourceType.CYCLE,
            cycleItemId = item1,
            reviewTaskId = review.id,
            mode = SessionMode.FOCUS,
            status = SessionStatus.INTERRUPTED,
            startedAtMillis = now - 600_000L,
            endedAtMillis = now,
            durationSeconds = 600,
            pomodoroCount = 1,
            sessionUid = "uid-ct038-001",
            pendingPostSummary = false,
        )

        val first = repo.recordSessionAndAdvanceIdempotent(interrupted)
        val replay = repo.recordSessionAndAdvanceIdempotent(interrupted)
        assertFalse(first.alreadyRecorded)
        assertTrue(replay.alreadyRecorded)
        assertEquals(10, repo.observeCycleItems(cycleId).first().first { it.id == item1 }.accumulatedMinutes)
        assertEquals(0, repo.observeSessions().first().single().pomodoroCount)
        assertEquals("PENDING", repo.observeReviewTasks().first().first { it.id == review.id }.status.name)

        val metrics = repo.computeMetrics(MetricsPeriod.TODAY)
        assertEquals(600, metrics.totalFocusedSeconds)
        assertEquals(0, metrics.totalPomodoros)
        assertEquals(1, metrics.currentStreakDays)
    }

    @Test
    fun `CT040 pending post summary lifecycle differentiates temporary close from completion and permanent dismiss`() = runTest {
        val subId = repo.saveSubject(Subject(name = "Português"))
        val now = System.currentTimeMillis()
        val result = repo.recordSessionAndAdvanceIdempotent(
            StudySession(
                subjectId = subId,
                sourceType = SessionSourceType.FREE,
                mode = SessionMode.FOCUS,
                status = SessionStatus.COMPLETED,
                startedAtMillis = now - 1_500_000L,
                endedAtMillis = now,
                durationSeconds = 1_500,
                pomodoroCount = 1,
                notes = "",
                sessionUid = "uid-ct040-001",
                pendingPostSummary = true,
            ),
        )
        assertEquals(result.sessionId, repo.observePendingPostSummarySession().first()!!.id)
        repo.markPostSummaryCompleted(result.sessionId, "Crase facultativa")
        assertNull(repo.observePendingPostSummarySession().first())
        assertEquals("Crase facultativa", repo.observeSessions().first().single().notes)

        val second = repo.recordSessionAndAdvanceIdempotent(
            StudySession(
                subjectId = subId,
                sourceType = SessionSourceType.FREE,
                mode = SessionMode.FOCUS,
                status = SessionStatus.COMPLETED,
                startedAtMillis = now - 500_000L,
                endedAtMillis = now,
                durationSeconds = 1_500,
                pomodoroCount = 1,
                sessionUid = "uid-ct040-002",
                pendingPostSummary = true,
            ),
        )
        repo.dismissPostSummaryPermanently(second.sessionId)
        assertNull(repo.observePendingPostSummarySession().first())
        assertEquals(2, repo.observeSessions().first().size)
    }

    @Test
    fun `CT014 legacy manual session counts focused seconds without pomodoro or streak`() = runTest {
        val subId = repo.saveSubject(Subject(name = "Raciocínio Lógico"))
        val now = System.currentTimeMillis()
        repo.recordSessionAndAdvanceIdempotent(
            StudySession(
                subjectId = subId,
                sourceType = SessionSourceType.FREE,
                mode = SessionMode.FOCUS,
                status = SessionStatus.MANUAL,
                startedAtMillis = now - 1_800_000L,
                endedAtMillis = now,
                durationSeconds = 1_800,
                pomodoroCount = 5,
            ),
        )
        val todayStats = repo.observeTodayStats().first()
        assertEquals(0, todayStats.first)
        assertEquals(1_800, todayStats.second)
        assertEquals(0, repo.computeMetrics(MetricsPeriod.TODAY).currentStreakDays)
    }

    @Test
    fun `CT007 activity type rename preserves history and safe delete rejects linked or last active`() = runTest {
        val activities = repo.observeActivityTypes(onlyActive = false).first()
        assertTrue(activities.size >= 3)
        val linked = activities[0]
        val unused = activities[1]
        val subId = repo.saveSubject(Subject(name = "Ética"))
        val now = System.currentTimeMillis()
        repo.recordSessionAndAdvanceIdempotent(
            StudySession(
                subjectId = subId,
                activityTypeId = linked.id,
                sourceType = SessionSourceType.FREE,
                mode = SessionMode.FOCUS,
                status = SessionStatus.COMPLETED,
                startedAtMillis = now - 1_500_000L,
                endedAtMillis = now,
                durationSeconds = 1_500,
                pomodoroCount = 1,
            ),
        )

        repo.renameActivityType(linked.id, "Leitura Dirigida")
        assertEquals("Leitura Dirigida", repo.observeSessions().first().single().activityTypeName)

        // Delete with session history must fail
        val deleteLinkedErr = runCatching { repo.deleteActivityType(linked.id) }.exceptionOrNull()
        assertTrue(deleteLinkedErr is DomainValidationException)

        // Delete unused type must succeed
        repo.deleteActivityType(unused.id)
        assertFalse(repo.observeActivityTypes(onlyActive = false).first().any { it.id == unused.id })

        // Disable all but one active
        val remaining = repo.observeActivityTypes(onlyActive = true).first()
        remaining.drop(1).forEach { repo.setActivityTypeActive(it.id, false) }
        val lastActive = remaining.first()
        assertTrue(runCatching { repo.setActivityTypeActive(lastActive.id, false) }.exceptionOrNull() is DomainValidationException)
        assertTrue(runCatching { repo.deleteActivityType(lastActive.id) }.exceptionOrNull() is DomainValidationException)
    }

    @Test
    fun `MIGRATION_1_2 preserves legacy study sessions with null uid and zero pending flag`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE study_sessions (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                subject_id INTEGER,
                                topic_id INTEGER,
                                activity_type_id INTEGER,
                                source_type TEXT NOT NULL,
                                cycle_item_id INTEGER,
                                schedule_block_id INTEGER,
                                review_task_id INTEGER,
                                mode TEXT NOT NULL,
                                status TEXT NOT NULL,
                                started_at_millis INTEGER NOT NULL,
                                ended_at_millis INTEGER NOT NULL,
                                duration_seconds INTEGER NOT NULL,
                                pomodoro_count INTEGER NOT NULL,
                                notes TEXT NOT NULL
                            )
                            """.trimIndent(),
                        )
                        db.execSQL("INSERT INTO study_sessions (source_type, mode, status, started_at_millis, ended_at_millis, duration_seconds, pomodoro_count, notes) VALUES ('FREE', 'FOCUS', 'COMPLETED', 1000, 2500, 1500, 1, 'v1 row 1')")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
        val sqlite = helper.writableDatabase
        try {
            AppDatabase.MIGRATION_1_2.migrate(sqlite)
            sqlite.query("SELECT session_uid, pending_post_summary, notes FROM study_sessions ORDER BY id").use { cursor ->
                assertEquals(1, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.isNull(0))
                assertEquals(0, cursor.getInt(1))
                assertEquals("v1 row 1", cursor.getString(2))
            }
            sqlite.execSQL("INSERT INTO study_sessions (source_type, mode, status, started_at_millis, ended_at_millis, duration_seconds, pomodoro_count, notes, session_uid, pending_post_summary) VALUES ('FREE', 'FOCUS', 'COMPLETED', 5000, 6500, 1500, 1, 'u1', 'dup-uid', 1)")
            val err = runCatching {
                sqlite.execSQL("INSERT INTO study_sessions (source_type, mode, status, started_at_millis, ended_at_millis, duration_seconds, pomodoro_count, notes, session_uid, pending_post_summary) VALUES ('FREE', 'FOCUS', 'COMPLETED', 7000, 8500, 1500, 1, 'u2', 'dup-uid', 0)")
            }.exceptionOrNull()
            assertTrue(err is SQLiteConstraintException)
        } finally {
            sqlite.close()
            helper.close()
        }
    }

    @Test
    fun `focus screen renders timer without blocker shortcuts and allows switching mode when idle`() {
        var selectedMode: SessionMode? = null
        composeRule.setContent {
            EditalFocoTheme {
                FocusScreen(
                    state = PomodoroState(),
                    settings = UserSettings(),
                    pendingReviewsCount = 0,
                    elapsedFocusedSecondsProvider = { 0 },
                    onSelectMode = { selectedMode = it },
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
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("timer_ring_longpress").assertIsDisplayed()
        composeRule.onNodeWithTag("timer_display", useUnmergedTree = true).assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("focus_inline_blocker_toggle").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("focus_open_blocker_button").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("mode_chip_short_break").performClick()
        composeRule.waitForIdle()
        assertEquals(SessionMode.SHORT_BREAK, selectedMode)
    }

    @Test
    fun `focus screen confirms before switching mode or skipping active focus`() {
        var confirmedSwitch: SessionMode? = null
        var confirmedSkip = false
        composeRule.setContent {
            EditalFocoTheme {
                FocusScreen(
                    state = PomodoroState(
                        status = TimerStatus.RUNNING,
                        mode = SessionMode.FOCUS,
                        remainingMillis = 1_200_000L,
                        totalMillis = 1_500_000L,
                    ),
                    settings = UserSettings(),
                    pendingReviewsCount = 0,
                    elapsedFocusedSecondsProvider = { 300 },
                    onSelectMode = {},
                    onConfirmModeSwitch = { confirmedSwitch = it },
                    onTogglePlayPause = {},
                    onSkipIdleOrBreak = {},
                    onConfirmSkipFocus = { confirmedSkip = true },
                    onConfirmStop = {},
                    onOpenStartSessionSheet = {},
                    onSaveTimerSettings = {},
                    onRestoreTimerDefaults = {},
                    onOpenStudies = {},
                    onDismissBanner = {},
                )
            }
        }
        composeRule.onNodeWithTag("mode_chip_short_break").performClick()
        composeRule.waitForIdle()
        assertNull(confirmedSwitch)
        composeRule.onNodeWithTag("confirm_mode_switch_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(SessionMode.SHORT_BREAK, confirmedSwitch)

        composeRule.onNodeWithTag("timer_skip_button").performClick()
        composeRule.waitForIdle()
        assertFalse(confirmedSkip)
        composeRule.onNodeWithTag("confirm_skip_focus_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(confirmedSkip)
    }

    @Test
    fun `focus screen switches mode by clicking Curta Longa and Foco without bouncing back`() {
        var latestMode = SessionMode.FOCUS
        composeRule.setContent {
            var state by remember { mutableStateOf(PomodoroState(mode = SessionMode.FOCUS)) }
            EditalFocoTheme {
                FocusScreen(
                    state = state,
                    settings = UserSettings(),
                    pendingReviewsCount = 0,
                    elapsedFocusedSecondsProvider = { 0 },
                    onSelectMode = { mode ->
                        latestMode = mode
                        state = state.copy(mode = mode)
                    },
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
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("mode_chip_short_break").performClick()
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
        assertEquals(SessionMode.SHORT_BREAK, latestMode)

        composeRule.onNodeWithTag("mode_chip_long_break").performClick()
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
        assertEquals(SessionMode.LONG_BREAK, latestMode)

        composeRule.onNodeWithTag("mode_chip_focus").performClick()
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
        assertEquals(SessionMode.FOCUS, latestMode)
    }

    @Test
    fun `focus daily goal card click opens dialog callback`() {
        var editClicked = false
        composeRule.setContent {
            EditalFocoTheme {
                com.example.ui.screens.focus.FocusTodaySummarySection(
                    state = PomodoroState(dailyGoalPomodoros = 8),
                    pendingReviewsCount = 0,
                    onEditDailyGoal = { editClicked = true },
                    onOpenStudies = {},
                )
            }
        }
        composeRule.onNodeWithTag("focus_daily_goal_card").performClick()
        assertTrue(editClicked)
    }

    @Test
    fun `daily goal dialog supports steppers direct typing and validates range`() {
        val savedGoals = mutableListOf<Int>()
        var dismissed = false
        composeRule.setContent {
            EditalFocoTheme {
                com.example.ui.screens.focus.DailyGoalDialog(
                    currentGoal = 8,
                    completedToday = 2,
                    onSave = { savedGoals += it },
                    onDismiss = { dismissed = true },
                )
            }
        }
        // Default daily goal is 8 -> + gives 9, - returns to 8
        composeRule.onNodeWithTag("daily_goal_increment_button").performClick()
        composeRule.onNodeWithTag("daily_goal_input").assertTextContains("9")
        composeRule.onNodeWithTag("daily_goal_decrement_button").performClick()
        composeRule.onNodeWithTag("daily_goal_input").assertTextContains("8")

        // Out-of-range value displays inline error and blocks saving
        composeRule.onNodeWithTag("daily_goal_input").performTextClearance()
        composeRule.onNodeWithTag("daily_goal_input").performTextInput("0")
        composeRule.onNodeWithTag("daily_goal_save_button").performClick()
        composeRule.onNodeWithTag("daily_goal_helper_text")
            .assertTextContains("Informe um valor entre 1 e 50", substring = true)
        assertTrue(savedGoals.isEmpty())
        assertFalse(dismissed)

        // Valid typed value saves and dismisses
        composeRule.onNodeWithTag("daily_goal_input").performTextClearance()
        composeRule.onNodeWithTag("daily_goal_input").performTextInput("12")
        composeRule.onNodeWithTag("daily_goal_save_button").performClick()
        assertEquals(listOf(12), savedGoals)
        assertTrue(dismissed)
    }

    @Test
    fun `focus screen daily goal card opens dialog saves value and updates card label`() {
        composeRule.setContent {
            var settings by remember { mutableStateOf(UserSettings()) }
            var state by remember { mutableStateOf(PomodoroState(dailyGoalPomodoros = settings.pomodoro.dailyGoalPomodoros)) }
            EditalFocoTheme {
                FocusScreen(
                    state = state,
                    settings = settings,
                    pendingReviewsCount = 0,
                    elapsedFocusedSecondsProvider = { 0 },
                    onSelectMode = {},
                    onConfirmModeSwitch = {},
                    onTogglePlayPause = {},
                    onSkipIdleOrBreak = {},
                    onConfirmSkipFocus = {},
                    onConfirmStop = {},
                    onOpenStartSessionSheet = {},
                    onSaveTimerSettings = { config ->
                        settings = settings.copy(pomodoro = config)
                        state = state.copy(dailyGoalPomodoros = config.dailyGoalPomodoros)
                    },
                    onRestoreTimerDefaults = {},
                    onOpenStudies = {},
                    onDismissBanner = {},
                )
            }
        }
        composeRule.onNodeWithTag("focus_daily_goal_card").performScrollTo().performClick()
        composeRule.onNodeWithTag("daily_goal_increment_button").performClick()
        composeRule.onNodeWithTag("daily_goal_save_button").performClick()
        composeRule.onNodeWithTag("focus_daily_goal_label", useUnmergedTree = true)
            .assertTextContains("0/9 pomodoros")
    }
}
