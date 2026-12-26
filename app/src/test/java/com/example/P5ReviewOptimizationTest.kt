package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.ReviewTaskEntity
import com.example.data.StudyRepositoryImpl
import com.example.domain.DateUtils
import com.example.domain.ReviewStatus
import com.example.domain.ReviewTask
import com.example.domain.ScheduledReviewDraft
import com.example.domain.Subject
import com.example.domain.Topic
import com.example.ui.components.SimpleReviewSheet
import com.example.ui.components.TopicReviewDetailSheet
import com.example.ui.theme.EditalFocoTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class P5ReviewOptimizationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repo: StudyRepositoryImpl

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = AppDatabase.build(context, inMemory = true)
        repo = StudyRepositoryImpl(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun explainPlan(sql: String, args: Array<Any> = emptyArray()): String {
        val sb = StringBuilder()
        db.openHelper.readableDatabase.query("EXPLAIN QUERY PLAN $sql", args).use { c ->
            while (c.moveToNext()) {
                sb.appendLine(c.getString(c.getColumnIndexOrThrow("detail")))
            }
        }
        return sb.toString()
    }

    @Test
    fun `P5_1 observePendingReviewTasks filters PENDING only and preserves exact sort order`() = runTest {
        val subId = repo.saveSubject(Subject(name = "Direito", colorToken = "#1565C0"))
        val tBeta = repo.saveTopic(Topic(subjectId = subId, title = "Beta"))
        val tAlfa = repo.saveTopic(Topic(subjectId = subId, title = "Alfa"))
        val today = DateUtils.todayEpochDay()

        val taskDone = db.reviewDao().insertTaskIgnore(
            ReviewTaskEntity(topicId = tAlfa, subjectId = subId, dueDateEpochDay = today - 5, stageIndex = 0, intervalDays = 1, status = ReviewStatus.COMPLETED, completedAtMillis = System.currentTimeMillis()),
        )
        val taskSkipped = db.reviewDao().insertTaskIgnore(
            ReviewTaskEntity(topicId = tAlfa, subjectId = subId, dueDateEpochDay = today - 4, stageIndex = 1, intervalDays = 3, status = ReviewStatus.SKIPPED, completedAtMillis = System.currentTimeMillis()),
        )
        val taskLater = db.reviewDao().insertTaskIgnore(
            ReviewTaskEntity(topicId = tAlfa, subjectId = subId, dueDateEpochDay = today + 2, stageIndex = 0, intervalDays = 2, status = ReviewStatus.PENDING),
        )
        val taskSameDayStage1 = db.reviewDao().insertTaskIgnore(
            ReviewTaskEntity(topicId = tAlfa, subjectId = subId, dueDateEpochDay = today, stageIndex = 1, intervalDays = 7, status = ReviewStatus.PENDING),
        )
        val taskSameDayBetaStage0 = db.reviewDao().insertTaskIgnore(
            ReviewTaskEntity(topicId = tBeta, subjectId = subId, dueDateEpochDay = today, stageIndex = 0, intervalDays = 1, status = ReviewStatus.PENDING),
        )
        val taskSameDayAlfaStage0 = db.reviewDao().insertTaskIgnore(
            ReviewTaskEntity(topicId = tAlfa, subjectId = subId, dueDateEpochDay = today - 1, stageIndex = 0, intervalDays = 1, status = ReviewStatus.PENDING),
        )
        val taskSameDayAlfaSecond = db.reviewDao().insertTaskIgnore(
            ReviewTaskEntity(topicId = tAlfa, subjectId = subId, dueDateEpochDay = today, stageIndex = 0, intervalDays = 1, status = ReviewStatus.PENDING),
        )
        assertTrue(taskDone > 0 && taskSkipped > 0 && taskSameDayStage1 > 0)
        // Unique partial index prevents two PENDING on same (topicId, dueDateEpochDay)
        assertEquals(-1L, taskSameDayAlfaSecond)

        // Update taskSameDayStage1 to stageIndex=1 on today, insert Beta stage 0 on today already done
        val pending = repo.observePendingReviewTasks().first()
        assertEquals(listOf(taskSameDayAlfaStage0, taskSameDayBetaStage0, taskSameDayStage1, taskLater), pending.map { it.id })
        assertTrue(pending.all { it.status == ReviewStatus.PENDING })
    }

    @Test
    fun `P5_2 observePendingDueDaysForTopic isolates topic and SimpleReviewSheet detects duplicates on demand`() = runTest {
        val subId = repo.saveSubject(Subject(name = "Matemática"))
        val t1 = repo.saveTopic(Topic(subjectId = subId, title = "Funções", reviewIntervalsCsv = "1,7"))
        val t2 = repo.saveTopic(Topic(subjectId = subId, title = "Logaritmos", reviewIntervalsCsv = "1,7"))
        val today = DateUtils.todayEpochDay()

        repo.saveSelectedReviews(
            topicId = t1,
            drafts = listOf(
                ScheduledReviewDraft(stageIndex = 0, intervalDays = 1, dueDateEpochDay = today + 1, rationale = "Auto"),
            ),
        )
        // Completed task on t1 at today + 2 must NOT block scheduling today + 2
        db.reviewDao().insertTaskIgnore(
            ReviewTaskEntity(topicId = t1, subjectId = subId, dueDateEpochDay = today + 2, stageIndex = 1, intervalDays = 2, status = ReviewStatus.COMPLETED, completedAtMillis = System.currentTimeMillis()),
        )
        // Pending on t2 at today + 10 must NOT affect t1
        repo.saveSelectedReviews(
            topicId = t2,
            drafts = listOf(
                ScheduledReviewDraft(stageIndex = 0, intervalDays = 10, dueDateEpochDay = today + 10, rationale = "Auto"),
            ),
        )

        assertEquals(setOf(today + 1), repo.observePendingDueDaysForTopic(t1).first())
        assertEquals(setOf(today + 10), repo.observePendingDueDaysForTopic(t2).first())

        val queriedTopics = mutableListOf<Long>()
        val subject = Subject(id = subId, name = "Matemática")
        val topic1 = Topic(id = t1, subjectId = subId, title = "Funções", reviewIntervalsCsv = "1,7")
        val topic2 = Topic(id = t2, subjectId = subId, title = "Logaritmos", reviewIntervalsCsv = "1,7")

        composeRule.setContent {
            EditalFocoTheme {
                SimpleReviewSheet(
                    subjects = listOf(subject),
                    topics = listOf(topic1, topic2),
                    observePendingDueDays = { tid ->
                        queriedTopics.add(tid)
                        if (tid == t1) flowOf(setOf(today + 1)) else flowOf(setOf(today + 10))
                    },
                    initialSubjectId = subId,
                    initialTopicId = null,
                    onConfirmSave = { _, _ -> },
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        assertTrue(queriedTopics.isEmpty())

        // Select t1 -> auto due is today + 1, which is already pending -> Save disabled
        composeRule.onNodeWithTag("simple_review_topic_$t1").performClick()
        composeRule.waitForIdle()
        assertTrue(t1 in queriedTopics)
        composeRule.onNodeWithTag("simple_review_save_button").performScrollTo().assertIsNotEnabled()

        // Manual mode defaults to today + 1 -> also blocked for t1
        composeRule.onNodeWithTag("simple_review_mode_manual").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("simple_review_save_button").performScrollTo().assertIsNotEnabled()

        // Switch to t2 -> today + 1 is free -> Save enabled
        composeRule.onNodeWithTag("simple_review_topic_$t2").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(t2 in queriedTopics)
        composeRule.onNodeWithTag("simple_review_save_button").performScrollTo().assertIsEnabled()
    }

    @Test
    fun `P5_3 observeTopicReviewSummaries matches filter and counter rules including dual pending and today rollover`() = runTest {
        val activeSub = repo.saveSubject(Subject(name = "Português", colorToken = "#2E7D32"))
        val archivedSub = repo.saveSubject(Subject(name = "Arquivada", colorToken = "#000000"))
        repo.archiveSubject(archivedSub, true)

        val tBoth = repo.saveTopic(Topic(subjectId = activeSub, title = "Crase", reviewIntervalsCsv = "1,7"))
        val tToday = repo.saveTopic(Topic(subjectId = activeSub, title = "Concordância", reviewIntervalsCsv = "3,7"))
        val tFuture = repo.saveTopic(Topic(subjectId = activeSub, title = "Regência", reviewIntervalsCsv = "7"))
        val tEmpty = repo.saveTopic(Topic(subjectId = activeSub, title = "Pontuação", reviewIntervalsCsv = ""))
        val tArchivedSubTopic = repo.saveTopic(Topic(subjectId = archivedSub, title = "Oculto"))
        val tArchivedTopic = repo.saveTopic(Topic(subjectId = activeSub, title = "Arquivado"))
        db.topicDao().update(db.topicDao().getByIdSync(tArchivedTopic)!!.copy(isArchived = true))

        val day0 = DateUtils.todayEpochDay()
        // tBoth has BOTH an overdue task (day0 - 2) AND a today task (day0), plus 2 completed and 1 skipped
        db.reviewDao().insertTaskIgnore(ReviewTaskEntity(topicId = tBoth, subjectId = activeSub, dueDateEpochDay = day0 - 2, stageIndex = 0, intervalDays = 1, status = ReviewStatus.PENDING))
        db.reviewDao().insertTaskIgnore(ReviewTaskEntity(topicId = tBoth, subjectId = activeSub, dueDateEpochDay = day0, stageIndex = 1, intervalDays = 7, status = ReviewStatus.PENDING))
        db.reviewDao().insertTaskIgnore(ReviewTaskEntity(topicId = tBoth, subjectId = activeSub, dueDateEpochDay = day0 - 10, stageIndex = 0, intervalDays = 1, status = ReviewStatus.COMPLETED, completedAtMillis = System.currentTimeMillis()))
        db.reviewDao().insertTaskIgnore(ReviewTaskEntity(topicId = tBoth, subjectId = activeSub, dueDateEpochDay = day0 - 5, stageIndex = 1, intervalDays = 7, status = ReviewStatus.COMPLETED, completedAtMillis = System.currentTimeMillis()))
        db.reviewDao().insertTaskIgnore(ReviewTaskEntity(topicId = tBoth, subjectId = activeSub, dueDateEpochDay = day0 - 3, stageIndex = 2, intervalDays = 14, status = ReviewStatus.SKIPPED, completedAtMillis = System.currentTimeMillis()))

        db.reviewDao().insertTaskIgnore(ReviewTaskEntity(topicId = tToday, subjectId = activeSub, dueDateEpochDay = day0, stageIndex = 0, intervalDays = 3, status = ReviewStatus.PENDING))
        db.reviewDao().insertTaskIgnore(ReviewTaskEntity(topicId = tFuture, subjectId = activeSub, dueDateEpochDay = day0 + 1, stageIndex = 0, intervalDays = 7, status = ReviewStatus.PENDING))
        db.reviewDao().insertTaskIgnore(ReviewTaskEntity(topicId = tArchivedSubTopic, subjectId = archivedSub, dueDateEpochDay = day0 - 1, stageIndex = 0, intervalDays = 1, status = ReviewStatus.PENDING))

        val summariesDay0 = repo.observeTopicReviewSummaries(day0).first().associateBy { it.topicId }
        assertEquals(setOf(tBoth, tToday, tFuture, tEmpty), summariesDay0.keys)

        val both = summariesDay0[tBoth]!!
        assertEquals(day0 - 2, both.nextPendingDueDay)
        assertTrue(both.hasOverdue)
        assertTrue(both.hasToday)
        assertEquals(2, both.completedCount)

        val todayItem = summariesDay0[tToday]!!
        assertFalse(todayItem.hasOverdue)
        assertTrue(todayItem.hasToday)
        assertEquals(0, todayItem.completedCount)

        val futureItem = summariesDay0[tFuture]!!
        assertFalse(futureItem.hasOverdue)
        assertFalse(futureItem.hasToday)
        assertEquals(day0 + 1, futureItem.nextPendingDueDay)

        val emptyItem = summariesDay0[tEmpty]!!
        assertNull(emptyItem.nextPendingDueDay)
        assertFalse(emptyItem.hasOverdue)
        assertFalse(emptyItem.hasToday)
        assertEquals(0, emptyItem.completedCount)

        // Rollover to next day: tToday becomes overdue, tFuture becomes today
        val summariesDay1 = repo.observeTopicReviewSummaries(day0 + 1).first().associateBy { it.topicId }
        assertTrue(summariesDay1[tToday]!!.hasOverdue)
        assertFalse(summariesDay1[tToday]!!.hasToday)
        assertFalse(summariesDay1[tFuture]!!.hasOverdue)
        assertTrue(summariesDay1[tFuture]!!.hasToday)
    }

    @Test
    fun `P5_4 observeReviewTasksForTopic isolates topic and TopicReviewDetailSheet virtualizes history via LazyColumn`() = runTest {
        val subId = repo.saveSubject(Subject(name = "História"))
        val t1 = repo.saveTopic(Topic(subjectId = subId, title = "Império", reviewIntervalsCsv = "1,7"))
        val t2 = repo.saveTopic(Topic(subjectId = subId, title = "República", reviewIntervalsCsv = "1,7"))
        val today = DateUtils.todayEpochDay()

        db.reviewDao().insertTaskIgnore(ReviewTaskEntity(topicId = t1, subjectId = subId, dueDateEpochDay = today, stageIndex = 0, intervalDays = 1, status = ReviewStatus.PENDING))
        db.reviewDao().insertTaskIgnore(ReviewTaskEntity(topicId = t2, subjectId = subId, dueDateEpochDay = today, stageIndex = 0, intervalDays = 1, status = ReviewStatus.PENDING))
        val onlyT1 = repo.observeReviewTasksForTopic(t1).first()
        assertEquals(1, onlyT1.size)
        assertEquals(t1, onlyT1.single().topicId)

        // 1,000 history items: LazyColumn must compose only a small visible slice, not all 1,000 nodes
        val now = System.currentTimeMillis()
        val tasks = buildList {
            add(
                ReviewTask(
                    id = 1L,
                    topicId = t1,
                    subjectId = subId,
                    dueDateEpochDay = today,
                    stageIndex = 0,
                    intervalDays = 1,
                    status = ReviewStatus.PENDING,
                    topicTitle = "Império",
                    subjectName = "História",
                ),
            )
            for (i in 2..1001) {
                add(
                    ReviewTask(
                        id = i.toLong(),
                        topicId = t1,
                        subjectId = subId,
                        dueDateEpochDay = today - i,
                        stageIndex = i,
                        intervalDays = 7,
                        status = ReviewStatus.COMPLETED,
                        completedAtMillis = now - i * 86_400_000L,
                        topicTitle = "Império",
                        subjectName = "História",
                    ),
                )
            }
        }
        var completedId: Long? = null
        composeRule.setContent {
            EditalFocoTheme {
                TopicReviewDetailSheet(
                    topic = Topic(id = t1, subjectId = subId, title = "Império", reviewIntervalsCsv = "1,7"),
                    subject = Subject(id = subId, name = "História"),
                    tasks = tasks,
                    todayEpochDay = today,
                    onSaveIntervals = {},
                    onScheduleReview = {},
                    onCompleteTask = { completedId = it },
                    onSnoozeTask = { _, _ -> },
                    onSkipTask = {},
                    onDeleteTask = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("topic_review_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("topic_detail_complete_task_1").performScrollTo().performClick()
        assertEquals(1L, completedId)
        // Oldest item (id=1001) is far off-screen and must NOT be composed in LazyColumn viewport
        assertTrue(composeRule.onAllNodesWithTag("topic_detail_history_task_1001").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `P5_5 EXPLAIN QUERY PLAN verifies index usage for pending dueDays and topic detail`() {
        val pendingPlan = explainPlan(
            """
            SELECT rt.id, rt.topic_id, rt.subject_id, rt.due_date_epoch_day, rt.stage_index,
                   rt.interval_days, rt.status, rt.rationale, rt.completed_at_millis,
                   rt.source_session_id,
                   t.title AS topic_title, s.name AS subject_name, s.color_token AS subject_color_token
            FROM review_tasks rt
            INNER JOIN topics t ON t.id = rt.topic_id
            INNER JOIN subjects s ON s.id = rt.subject_id
            WHERE rt.status = 'PENDING'
            ORDER BY rt.due_date_epoch_day ASC, rt.stage_index ASC, t.title ASC
            """.trimIndent(),
        )
        assertTrue("Pending query must use status/due_date index, got:\n$pendingPlan", pendingPlan.contains("index_review_tasks_status_due_date_epoch_day"))

        val dueDaysPlan = explainPlan(
            "SELECT due_date_epoch_day FROM review_tasks WHERE topic_id = ? AND status = 'PENDING'",
            arrayOf(1L),
        )
        assertTrue(
            "Due days query must use partial unique or topic_id index, got:\n$dueDaysPlan",
            dueDaysPlan.contains("idx_review_tasks_unique_pending") || dueDaysPlan.contains("index_review_tasks_topic_id"),
        )

        val topicPlan = explainPlan(
            """
            SELECT rt.id, rt.topic_id, rt.subject_id, rt.due_date_epoch_day, rt.stage_index,
                   rt.interval_days, rt.status, rt.rationale, rt.completed_at_millis,
                   rt.source_session_id,
                   t.title AS topic_title, s.name AS subject_name, s.color_token AS subject_color_token
            FROM review_tasks rt
            INNER JOIN topics t ON t.id = rt.topic_id
            INNER JOIN subjects s ON s.id = rt.subject_id
            WHERE rt.topic_id = ?
            ORDER BY CASE WHEN rt.status = 'PENDING' THEN 0 ELSE 1 END,
                     rt.due_date_epoch_day ASC, rt.stage_index ASC
            """.trimIndent(),
            arrayOf(1L),
        )
        assertTrue("Topic detail query must use topic_id index, got:\n$topicPlan", topicPlan.contains("index_review_tasks_topic_id"))
    }
}
