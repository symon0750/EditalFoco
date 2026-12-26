package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.domain.ActivityType
import com.example.domain.CycleItem
import com.example.domain.DateUtils
import com.example.domain.ReviewStatus
import com.example.domain.ReviewTask
import com.example.domain.ScheduleBlock
import com.example.domain.SessionContext
import com.example.domain.SessionSourceType
import com.example.domain.Subject
import com.example.domain.Topic
import com.example.ui.components.StartSessionSheet
import com.example.ui.theme.EditalFocoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class StartSessionSheetCharacterizationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val subjectA = Subject(id = 1L, name = "Constitucional")
    private val subjectB = Subject(id = 2L, name = "Administrativo")
    private val archivedSubject = Subject(id = 3L, name = "Arquivada", isArchived = true)
    private val topicA1 = Topic(id = 10L, subjectId = 1L, title = "Direitos Fundamentais")
    private val topicB1 = Topic(id = 20L, subjectId = 2L, title = "Licitações")
    private val archivedTopic = Topic(id = 30L, subjectId = 1L, title = "Arquivado", isArchived = true)
    private val activityRead = ActivityType(id = 100L, name = "Leitura", iconName = "menu_book", isActive = true)
    private val inactiveActivity = ActivityType(id = 101L, name = "Inativa", iconName = "menu_book", isActive = false)
    private val cycleItemA = CycleItem(id = 50L, cycleId = 1L, subjectId = 1L, subjectName = "Constitucional", targetMinutes = 60, accumulatedMinutes = 15)
    private val scheduleBlockB = ScheduleBlock(id = 60L, scheduleId = 1L, dayOfWeek = 1, subjectId = 2L, subjectName = "Administrativo", targetMinutes = 45)

    @Test
    fun `M3 switches across all 4 origins and builds matching SessionContext`() {
        val today = DateUtils.todayEpochDay()
        val reviewTask = ReviewTask(
            id = 70L,
            topicId = 20L,
            topicTitle = "Licitações",
            subjectId = 2L,
            subjectName = "Administrativo",
            dueDateEpochDay = today,
            stageIndex = 0,
            intervalDays = 1,
            status = ReviewStatus.PENDING,
        )
        val appliedContexts = mutableListOf<SessionContext>()
        var dismissCount = 0

        composeRule.setContent {
            EditalFocoTheme {
                StartSessionSheet(
                    initialContext = SessionContext(sourceType = SessionSourceType.FREE),
                    subjects = listOf(subjectA, subjectB, archivedSubject),
                    topics = listOf(topicA1, topicB1, archivedTopic),
                    activityTypes = listOf(activityRead, inactiveActivity),
                    activeCycleItems = listOf(cycleItemA),
                    todayScheduleBlocks = listOf(scheduleBlockB),
                    pendingReviewTasks = listOf(reviewTask),
                    onApplyContext = { appliedContexts += it },
                    onStartFocus = {},
                    onDismiss = { dismissCount++ },
                )
            }
        }
        composeRule.waitForIdle()

        // Archived/inactive options are hidden
        assertTrue(composeRule.onAllNodesWithTag("start_activity_chip_101").fetchSemanticsNodes().isEmpty())

        // CYCLE origin auto-selects first cycle item and its subject
        composeRule.onNodeWithTag("start_origin_cycle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("start_topic_chip_10").performScrollTo().performClick()
        composeRule.onNodeWithTag("context_schedule_review_checkbox").performScrollTo().performClick()
        composeRule.onNodeWithTag("context_apply_button").performScrollTo().performClick()
        assertEquals(1, appliedContexts.size)
        with(appliedContexts.last()) {
            assertEquals(SessionSourceType.CYCLE, sourceType)
            assertEquals(50L, cycleItemId)
            assertNull(scheduleBlockId)
            assertNull(reviewTaskId)
            assertEquals(1L, subjectId)
            assertEquals("Constitucional", subjectName)
            assertEquals(10L, topicId)
            assertTrue(requestReviewAfterSession)
        }
        assertEquals(1, dismissCount)

        // WEEKLY_SCHEDULE origin clears cycleItemId and auto-selects first block
        composeRule.onNodeWithTag("start_origin_weekly_schedule").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("context_apply_button").performScrollTo().performClick()
        with(appliedContexts.last()) {
            assertEquals(SessionSourceType.WEEKLY_SCHEDULE, sourceType)
            assertEquals(60L, scheduleBlockId)
            assertNull(cycleItemId)
            assertNull(reviewTaskId)
            assertEquals(2L, subjectId)
            assertEquals("Administrativo", subjectName)
            assertNull(topicId)
            assertFalse(requestReviewAfterSession)
        }

        // REVIEW origin hides subject/topic/checkbox and links selected reviewTask
        composeRule.onNodeWithTag("start_origin_review").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("context_schedule_review_checkbox").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("context_apply_button").performScrollTo().performClick()
        with(appliedContexts.last()) {
            assertEquals(SessionSourceType.REVIEW, sourceType)
            assertEquals(70L, reviewTaskId)
            assertNull(cycleItemId)
            assertNull(scheduleBlockId)
            assertEquals(2L, subjectId)
            assertEquals(20L, topicId)
            assertFalse(requestReviewAfterSession)
        }

        // FREE origin clears cycle/schedule/review IDs
        composeRule.onNodeWithTag("start_origin_free").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("context_apply_button").performScrollTo().performClick()
        with(appliedContexts.last()) {
            assertEquals(SessionSourceType.FREE, sourceType)
            assertNull(cycleItemId)
            assertNull(scheduleBlockId)
            assertNull(reviewTaskId)
        }
    }

    @Test
    fun `M3 CYCLE and WEEKLY_SCHEDULE without items silently fall back to FREE on confirm`() {
        val startedContexts = mutableListOf<SessionContext>()

        composeRule.setContent {
            EditalFocoTheme {
                StartSessionSheet(
                    initialContext = SessionContext(sourceType = SessionSourceType.CYCLE),
                    subjects = listOf(subjectA),
                    topics = listOf(topicA1),
                    activityTypes = listOf(activityRead),
                    activeCycleItems = emptyList(),
                    todayScheduleBlocks = emptyList(),
                    pendingReviewTasks = emptyList(),
                    onApplyContext = {},
                    onStartFocus = { startedContexts += it },
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("context_start_focus_button").assertIsEnabled().performScrollTo().performClick()
        assertEquals(SessionSourceType.FREE, startedContexts.last().sourceType)
        assertNull(startedContexts.last().cycleItemId)

        composeRule.onNodeWithTag("start_origin_weekly_schedule").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("context_start_focus_button").assertIsEnabled().performScrollTo().performClick()
        assertEquals(SessionSourceType.FREE, startedContexts.last().sourceType)
        assertNull(startedContexts.last().scheduleBlockId)
    }

    @Test
    fun `M3 clears topic review flag and origin when switching subject Geral or Livre and toggles activity`() {
        val appliedContexts = mutableListOf<SessionContext>()

        composeRule.setContent {
            EditalFocoTheme {
                StartSessionSheet(
                    initialContext = SessionContext(
                        sourceType = SessionSourceType.CYCLE,
                        subjectId = 1L,
                        subjectName = "Constitucional",
                        topicId = 10L,
                        topicTitle = "Direitos Fundamentais",
                        cycleItemId = 50L,
                        activityTypeId = 100L,
                        activityTypeName = "Leitura",
                        requestReviewAfterSession = true,
                    ),
                    subjects = listOf(subjectA, subjectB),
                    topics = listOf(topicA1, topicB1),
                    activityTypes = listOf(activityRead),
                    activeCycleItems = listOf(cycleItemA),
                    todayScheduleBlocks = listOf(scheduleBlockB),
                    onApplyContext = { appliedContexts += it },
                    onStartFocus = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()

        // Toggle selected activity chip off -> activityTypeId/name become null
        composeRule.onNodeWithTag("start_activity_chip_100").performScrollTo().performClick()
        // Clicking Geral clears topicId and requestReview
        composeRule.onNodeWithText("Geral").performScrollTo().performClick()
        composeRule.onNodeWithTag("context_apply_button").performScrollTo().performClick()
        with(appliedContexts.last()) {
            assertEquals(SessionSourceType.CYCLE, sourceType)
            assertEquals(50L, cycleItemId)
            assertNull(topicId)
            assertFalse(requestReviewAfterSession)
            assertNull(activityTypeId)
            assertNull(activityTypeName)
        }

        // Switching to another subject incompatible with cycleItem drops CYCLE -> FREE
        composeRule.onNodeWithText("Administrativo").performScrollTo().performClick()
        composeRule.onNodeWithTag("context_apply_button").performScrollTo().performClick()
        with(appliedContexts.last()) {
            assertEquals(SessionSourceType.FREE, sourceType)
            assertNull(cycleItemId)
            assertEquals(2L, subjectId)
            assertEquals("Administrativo", subjectName)
        }

        // Clicking "Livre" subject chip clears subject, topic, cycle/schedule, and review flag
        composeRule.onNodeWithTag("start_topic_chip_20").performScrollTo().performClick()
        composeRule.onNodeWithTag("context_schedule_review_checkbox").performScrollTo().performClick()
        composeRule.onAllNodesWithText("Livre")[1].performScrollTo().performClick()
        // Note: wait to make sure we clicked the subject chip; check result via Apply
        composeRule.onNodeWithTag("context_apply_button").performScrollTo().performClick()
        with(appliedContexts.last()) {
            assertEquals(SessionSourceType.FREE, sourceType)
            assertNull(subjectId)
            assertNull(topicId)
            assertNull(cycleItemId)
            assertNull(scheduleBlockId)
            assertFalse(requestReviewAfterSession)
        }
    }

    @Test
    fun `M3 renders multiple pending reviews with Atrasada Hoje and future date labels and locks selection`() {
        val today = DateUtils.todayEpochDay()
        val overdueTask = ReviewTask(
            id = 1L,
            topicId = 10L,
            topicTitle = "Direitos Fundamentais",
            subjectId = 1L,
            subjectName = "Constitucional",
            dueDateEpochDay = today - 2,
            stageIndex = 0,
            intervalDays = 1,
            status = ReviewStatus.PENDING,
        )
        val todayTask = ReviewTask(
            id = 2L,
            topicId = 20L,
            topicTitle = "Licitações",
            subjectId = 2L,
            subjectName = "Administrativo",
            dueDateEpochDay = today,
            stageIndex = 1,
            intervalDays = 7,
            status = ReviewStatus.PENDING,
        )
        val futureDay = today + 5
        val futureTask = ReviewTask(
            id = 3L,
            topicId = 20L,
            topicTitle = "Contratos",
            subjectId = 2L,
            subjectName = "Administrativo",
            dueDateEpochDay = futureDay,
            stageIndex = 2,
            intervalDays = 28,
            status = ReviewStatus.PENDING,
        )
        var startedCtx: SessionContext? = null

        composeRule.setContent {
            EditalFocoTheme {
                StartSessionSheet(
                    initialContext = SessionContext(sourceType = SessionSourceType.REVIEW),
                    subjects = listOf(subjectA, subjectB),
                    topics = listOf(topicA1, topicB1),
                    activityTypes = listOf(activityRead),
                    activeCycleItems = emptyList(),
                    todayScheduleBlocks = emptyList(),
                    pendingReviewTasks = listOf(overdueTask, todayTask, futureTask),
                    onApplyContext = {},
                    onStartFocus = { startedCtx = it },
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Constitucional · Atrasada").assertIsDisplayed()
        composeRule.onNodeWithText("Administrativo · Hoje").assertIsDisplayed()
        composeRule.onNodeWithText("Administrativo · ${DateUtils.formatDateShortBr(futureDay)}").assertIsDisplayed()

        composeRule.onNodeWithTag("start_review_item_2").performScrollTo().performClick()
        composeRule.onNodeWithTag("context_notes_input").performScrollTo().performTextInput("Revisar lei 14.133")
        composeRule.onNodeWithTag("context_start_focus_button").performScrollTo().performClick()

        val ctx = requireNotNull(startedCtx)
        assertEquals(SessionSourceType.REVIEW, ctx.sourceType)
        assertEquals(2L, ctx.reviewTaskId)
        assertEquals(2L, ctx.subjectId)
        assertEquals(20L, ctx.topicId)
        assertEquals("Revisar lei 14.133", ctx.initialNotes)
        assertFalse(ctx.requestReviewAfterSession)
    }

    @Test
    fun `M3 isLockedReview preserves initial context values even when absent from catalog lists`() {
        var startedCtx: SessionContext? = null

        composeRule.setContent {
            EditalFocoTheme {
                StartSessionSheet(
                    initialContext = SessionContext(
                        sourceType = SessionSourceType.REVIEW,
                        subjectId = 99L,
                        subjectName = "Penal",
                        topicId = 999L,
                        topicTitle = "Tipicidade",
                        reviewTaskId = 888L,
                        requestReviewAfterSession = true,
                    ),
                    subjects = emptyList(),
                    topics = emptyList(),
                    activityTypes = listOf(activityRead),
                    activeCycleItems = emptyList(),
                    todayScheduleBlocks = emptyList(),
                    pendingReviewTasks = emptyList(),
                    onApplyContext = {},
                    onStartFocus = { startedCtx = it },
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("start_session_locked_review_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("context_start_focus_button").assertIsEnabled().performScrollTo().performClick()

        val ctx = requireNotNull(startedCtx)
        assertEquals(SessionSourceType.REVIEW, ctx.sourceType)
        assertEquals(99L, ctx.subjectId)
        assertEquals("Penal", ctx.subjectName)
        assertEquals(999L, ctx.topicId)
        assertEquals("Tipicidade", ctx.topicTitle)
        assertEquals(888L, ctx.reviewTaskId)
        assertFalse(ctx.requestReviewAfterSession)
    }

    @Test
    fun `M3 REVIEW origin with stale initial reviewTaskId disables confirmation until valid task selected`() {
        val today = DateUtils.todayEpochDay()
        val task = ReviewTask(
            id = 5L,
            topicId = 10L,
            topicTitle = "Direitos Fundamentais",
            subjectId = 1L,
            subjectName = "Constitucional",
            dueDateEpochDay = today,
            stageIndex = 0,
            intervalDays = 1,
            status = ReviewStatus.PENDING,
        )
        var startedCtx: SessionContext? = null

        composeRule.setContent {
            EditalFocoTheme {
                StartSessionSheet(
                    initialContext = SessionContext(
                        sourceType = SessionSourceType.REVIEW,
                        reviewTaskId = null,
                    ),
                    subjects = listOf(subjectA),
                    topics = listOf(topicA1),
                    activityTypes = emptyList(),
                    activeCycleItems = emptyList(),
                    todayScheduleBlocks = emptyList(),
                    pendingReviewTasks = listOf(task),
                    onApplyContext = {},
                    onStartFocus = { startedCtx = it },
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()

        // Initially reviewTaskId is null (not locked review) -> confirm disabled until user picks a task
        composeRule.onNodeWithTag("context_start_focus_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("context_apply_button").assertIsNotEnabled()

        composeRule.onNodeWithTag("start_review_item_5").performScrollTo().performClick()
        composeRule.onNodeWithTag("context_start_focus_button").assertIsEnabled().performScrollTo().performClick()
        assertEquals(5L, startedCtx?.reviewTaskId)
    }
}
