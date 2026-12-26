package com.example

import com.example.domain.ActivityType
import com.example.domain.CycleItem
import com.example.domain.ReviewStatus
import com.example.domain.ReviewTask
import com.example.domain.ScheduleBlock
import com.example.domain.SessionContext
import com.example.domain.SessionSourceType
import com.example.domain.Subject
import com.example.domain.Topic
import com.example.ui.components.StartSessionContextHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StartSessionContextHelperTest {

    private val subjectA = Subject(id = 1L, name = "Constitucional")
    private val subjectB = Subject(id = 2L, name = "Administrativo")
    private val topicA = Topic(id = 10L, subjectId = 1L, title = "Art. 5º")
    private val topicB = Topic(id = 20L, subjectId = 2L, title = "Licitações")
    private val activity = ActivityType(id = 100L, name = "Questões", iconName = "quiz", isActive = true)
    private val cycleA = CycleItem(id = 50L, cycleId = 1L, subjectId = 1L, subjectName = "Constitucional", targetMinutes = 60)
    private val blockB = ScheduleBlock(id = 60L, scheduleId = 1L, dayOfWeek = 1, subjectId = 2L, subjectName = "Administrativo", targetMinutes = 45)
    private val reviewB = ReviewTask(
        id = 70L,
        topicId = 20L,
        topicTitle = "Licitações",
        subjectId = 2L,
        subjectName = "Administrativo",
        dueDateEpochDay = 20_000L,
        stageIndex = 0,
        intervalDays = 1,
        status = ReviewStatus.PENDING,
    )

    @Test
    fun `pure helper transitions origins and builds exact context including FREE fallback`() {
        val initial = SessionContext(sourceType = SessionSourceType.FREE)
        var draft = StartSessionContextHelper.initialDraft(initial)

        draft = StartSessionContextHelper.selectOrigin(draft, SessionSourceType.CYCLE, emptyList(), emptyList(), emptyList())
        val fallbackCtx = StartSessionContextHelper.buildContext(draft, initial, listOf(subjectA), emptyList(), listOf(activity), null)
        assertEquals(SessionSourceType.FREE, fallbackCtx.sourceType)
        assertNull(fallbackCtx.cycleItemId)

        draft = StartSessionContextHelper.selectOrigin(draft, SessionSourceType.CYCLE, listOf(cycleA), listOf(blockB), listOf(reviewB))
        assertEquals(50L, draft.selectedCycleItemId)
        assertEquals(1L, draft.selectedSubjectId)
        assertNull(draft.selectedTopicId)

        draft = draft.copy(selectedTopicId = 10L, requestReview = true, selectedActivityId = 100L, notes = "Foco total")
        val cycleCtx = StartSessionContextHelper.buildContext(draft, initial, listOf(subjectA), listOf(topicA), listOf(activity), null)
        assertEquals(SessionSourceType.CYCLE, cycleCtx.sourceType)
        assertEquals(50L, cycleCtx.cycleItemId)
        assertEquals(10L, cycleCtx.topicId)
        assertEquals(100L, cycleCtx.activityTypeId)
        assertEquals("Questões", cycleCtx.activityTypeName)
        assertEquals("Foco total", cycleCtx.initialNotes)
        assertTrue(cycleCtx.requestReviewAfterSession)

        // Switching to compatible cycle item keeps topic; switching to incompatible schedule block clears topic
        draft = StartSessionContextHelper.selectCycleItem(draft, cycleA, listOf(topicA, topicB))
        assertEquals(10L, draft.selectedTopicId)
        draft = StartSessionContextHelper.selectScheduleBlock(draft, blockB, listOf(topicA, topicB))
        assertNull(draft.selectedTopicId)
        assertEquals(60L, draft.selectedScheduleBlockId)

        // Switching to REVIEW auto-selects first pending task and disables requestReview
        draft = StartSessionContextHelper.selectOrigin(draft, SessionSourceType.REVIEW, listOf(cycleA), listOf(blockB), listOf(reviewB))
        assertEquals(70L, draft.selectedReviewTaskId)
        assertFalse(draft.requestReview)
        assertTrue(StartSessionContextHelper.canConfirm(isReviewOriginSelected = true, selectedReviewTask = reviewB))
        assertFalse(StartSessionContextHelper.canConfirm(isReviewOriginSelected = true, selectedReviewTask = null))
        val revCtx = StartSessionContextHelper.buildContext(draft, initial, listOf(subjectA, subjectB), listOf(topicB), listOf(activity), reviewB)
        assertEquals(SessionSourceType.REVIEW, revCtx.sourceType)
        assertEquals(70L, revCtx.reviewTaskId)
        assertFalse(revCtx.requestReviewAfterSession)
    }

    @Test
    fun `pure helper clears incompatible state on subject topic activity and Livre transitions`() {
        val initial = SessionContext(
            sourceType = SessionSourceType.WEEKLY_SCHEDULE,
            subjectId = 2L,
            topicId = 20L,
            scheduleBlockId = 60L,
            activityTypeId = 100L,
            requestReviewAfterSession = true,
        )
        var draft = StartSessionContextHelper.initialDraft(initial)

        draft = StartSessionContextHelper.toggleActivity(draft, 100L)
        assertNull(draft.selectedActivityId)
        draft = StartSessionContextHelper.toggleActivity(draft, 100L)
        assertEquals(100L, draft.selectedActivityId)

        // Selecting subjectA clears incompatible topicB, requestReview, and scheduleBlock -> FREE
        draft = StartSessionContextHelper.selectSubject(draft, 1L, listOf(topicA, topicB), emptyList(), listOf(blockB))
        assertEquals(1L, draft.selectedSubjectId)
        assertNull(draft.selectedTopicId)
        assertFalse(draft.requestReview)
        assertNull(draft.selectedScheduleBlockId)
        assertEquals(SessionSourceType.FREE, draft.sourceType)

        draft = draft.copy(selectedTopicId = 10L, requestReview = true)
        draft = StartSessionContextHelper.selectGeneralTopic(draft)
        assertNull(draft.selectedTopicId)
        assertFalse(draft.requestReview)

        draft = draft.copy(selectedTopicId = 10L, requestReview = true, selectedCycleItemId = 50L, sourceType = SessionSourceType.CYCLE)
        draft = StartSessionContextHelper.selectFreeSubject(draft)
        assertNull(draft.selectedSubjectId)
        assertNull(draft.selectedTopicId)
        assertNull(draft.selectedCycleItemId)
        assertNull(draft.selectedScheduleBlockId)
        assertEquals(SessionSourceType.FREE, draft.sourceType)
        assertFalse(draft.requestReview)
    }
}
