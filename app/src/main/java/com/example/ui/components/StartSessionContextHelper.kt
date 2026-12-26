package com.example.ui.components

import com.example.domain.ActivityType
import com.example.domain.CycleItem
import com.example.domain.ReviewTask
import com.example.domain.ScheduleBlock
import com.example.domain.SessionContext
import com.example.domain.SessionSourceType
import com.example.domain.Subject
import com.example.domain.Topic

data class StartSessionDraft(
    val sourceType: SessionSourceType,
    val selectedSubjectId: Long?,
    val selectedTopicId: Long?,
    val selectedCycleItemId: Long?,
    val selectedScheduleBlockId: Long?,
    val selectedReviewTaskId: Long?,
    val selectedActivityId: Long?,
    val notes: String,
    val requestReview: Boolean,
)

object StartSessionContextHelper {

    fun isLockedReview(initialContext: SessionContext): Boolean =
        initialContext.sourceType == SessionSourceType.REVIEW && initialContext.reviewTaskId != null

    fun initialDraft(initialContext: SessionContext): StartSessionDraft = StartSessionDraft(
        sourceType = if (isLockedReview(initialContext)) SessionSourceType.REVIEW else initialContext.sourceType,
        selectedSubjectId = initialContext.subjectId,
        selectedTopicId = initialContext.topicId,
        selectedCycleItemId = initialContext.cycleItemId,
        selectedScheduleBlockId = initialContext.scheduleBlockId,
        selectedReviewTaskId = initialContext.reviewTaskId,
        selectedActivityId = initialContext.activityTypeId,
        notes = initialContext.initialNotes,
        requestReview = initialContext.requestReviewAfterSession,
    )

    fun canConfirm(isReviewOriginSelected: Boolean, selectedReviewTask: ReviewTask?): Boolean =
        !isReviewOriginSelected || selectedReviewTask != null

    fun selectOrigin(
        draft: StartSessionDraft,
        origin: SessionSourceType,
        activeCycleItems: List<CycleItem>,
        todayScheduleBlocks: List<ScheduleBlock>,
        pendingReviewTasks: List<ReviewTask>,
    ): StartSessionDraft = when (origin) {
        SessionSourceType.CYCLE -> {
            val first = activeCycleItems.firstOrNull()
            if (first != null && draft.selectedCycleItemId == null) {
                draft.copy(
                    sourceType = origin,
                    selectedCycleItemId = first.id,
                    selectedSubjectId = first.subjectId,
                    selectedTopicId = null,
                    selectedScheduleBlockId = null,
                    selectedReviewTaskId = null,
                )
            } else {
                draft.copy(
                    sourceType = origin,
                    selectedScheduleBlockId = null,
                    selectedReviewTaskId = null,
                )
            }
        }
        SessionSourceType.WEEKLY_SCHEDULE -> {
            val first = todayScheduleBlocks.firstOrNull()
            if (first != null && draft.selectedScheduleBlockId == null) {
                draft.copy(
                    sourceType = origin,
                    selectedScheduleBlockId = first.id,
                    selectedSubjectId = first.subjectId,
                    selectedTopicId = null,
                    selectedCycleItemId = null,
                    selectedReviewTaskId = null,
                )
            } else {
                draft.copy(
                    sourceType = origin,
                    selectedCycleItemId = null,
                    selectedReviewTaskId = null,
                )
            }
        }
        SessionSourceType.REVIEW -> {
            val first = pendingReviewTasks.firstOrNull()
            if (first != null && pendingReviewTasks.none { it.id == draft.selectedReviewTaskId }) {
                draft.copy(
                    sourceType = origin,
                    selectedCycleItemId = null,
                    selectedScheduleBlockId = null,
                    requestReview = false,
                    selectedReviewTaskId = first.id,
                    selectedSubjectId = first.subjectId,
                    selectedTopicId = first.topicId,
                )
            } else {
                draft.copy(
                    sourceType = origin,
                    selectedCycleItemId = null,
                    selectedScheduleBlockId = null,
                    requestReview = false,
                )
            }
        }
        SessionSourceType.FREE -> draft.copy(
            sourceType = origin,
            selectedCycleItemId = null,
            selectedScheduleBlockId = null,
            selectedReviewTaskId = null,
        )
    }

    fun selectCycleItem(
        draft: StartSessionDraft,
        item: CycleItem,
        topics: List<Topic>,
    ): StartSessionDraft = draft.copy(
        selectedCycleItemId = item.id,
        selectedSubjectId = item.subjectId,
        selectedTopicId = keepTopicIfBelongsToSubject(draft.selectedTopicId, item.subjectId, topics),
    )

    fun selectScheduleBlock(
        draft: StartSessionDraft,
        block: ScheduleBlock,
        topics: List<Topic>,
    ): StartSessionDraft = draft.copy(
        selectedScheduleBlockId = block.id,
        selectedSubjectId = block.subjectId,
        selectedTopicId = keepTopicIfBelongsToSubject(draft.selectedTopicId, block.subjectId, topics),
    )

    fun selectReviewTask(
        draft: StartSessionDraft,
        task: ReviewTask,
    ): StartSessionDraft = draft.copy(
        selectedReviewTaskId = task.id,
        selectedSubjectId = task.subjectId,
        selectedTopicId = task.topicId,
        requestReview = false,
    )

    fun selectFreeSubject(draft: StartSessionDraft): StartSessionDraft = draft.copy(
        selectedSubjectId = null,
        selectedTopicId = null,
        selectedCycleItemId = null,
        selectedScheduleBlockId = null,
        sourceType = SessionSourceType.FREE,
        requestReview = false,
    )

    fun selectSubject(
        draft: StartSessionDraft,
        subjectId: Long,
        topics: List<Topic>,
        activeCycleItems: List<CycleItem>,
        todayScheduleBlocks: List<ScheduleBlock>,
    ): StartSessionDraft {
        val clearTopic = draft.selectedTopicId != null &&
            topics.none { it.id == draft.selectedTopicId && it.subjectId == subjectId }
        val dropCycle = draft.sourceType == SessionSourceType.CYCLE &&
            activeCycleItems.none { it.id == draft.selectedCycleItemId && it.subjectId == subjectId }
        val dropSchedule = draft.sourceType == SessionSourceType.WEEKLY_SCHEDULE &&
            todayScheduleBlocks.none { it.id == draft.selectedScheduleBlockId && it.subjectId == subjectId }

        return draft.copy(
            selectedSubjectId = subjectId,
            selectedTopicId = if (clearTopic) null else draft.selectedTopicId,
            requestReview = if (clearTopic) false else draft.requestReview,
            selectedCycleItemId = if (dropCycle) null else draft.selectedCycleItemId,
            selectedScheduleBlockId = if (dropSchedule) null else draft.selectedScheduleBlockId,
            sourceType = if (dropCycle || dropSchedule) SessionSourceType.FREE else draft.sourceType,
        )
    }

    fun selectGeneralTopic(draft: StartSessionDraft): StartSessionDraft = draft.copy(
        selectedTopicId = null,
        requestReview = false,
    )

    fun toggleActivity(draft: StartSessionDraft, activityId: Long): StartSessionDraft = draft.copy(
        selectedActivityId = if (draft.selectedActivityId == activityId) null else activityId,
    )

    fun buildContext(
        draft: StartSessionDraft,
        initialContext: SessionContext,
        activeSubjects: List<Subject>,
        filteredTopics: List<Topic>,
        activeActivities: List<ActivityType>,
        selectedReviewTask: ReviewTask?,
    ): SessionContext {
        val lockedReview = isLockedReview(initialContext)
        val isReviewOriginSelected = !lockedReview && draft.sourceType == SessionSourceType.REVIEW
        val activity = activeActivities.find { it.id == draft.selectedActivityId }

        if (isReviewOriginSelected && selectedReviewTask != null) {
            return SessionContext(
                sourceType = SessionSourceType.REVIEW,
                subjectId = selectedReviewTask.subjectId,
                subjectName = selectedReviewTask.subjectName,
                topicId = selectedReviewTask.topicId,
                topicTitle = selectedReviewTask.topicTitle,
                activityTypeId = activity?.id,
                activityTypeName = activity?.name,
                reviewTaskId = selectedReviewTask.id,
                initialNotes = draft.notes,
                requestReviewAfterSession = false,
            )
        }

        val subject = activeSubjects.find { it.id == draft.selectedSubjectId }
        val topic = filteredTopics.find { it.id == draft.selectedTopicId }

        // Preserves existing rule: CYCLE/WEEKLY_SCHEDULE without selected item/block fall back to FREE.
        val effectiveSource = when {
            lockedReview -> SessionSourceType.REVIEW
            draft.sourceType == SessionSourceType.CYCLE && draft.selectedCycleItemId != null -> SessionSourceType.CYCLE
            draft.sourceType == SessionSourceType.WEEKLY_SCHEDULE && draft.selectedScheduleBlockId != null -> SessionSourceType.WEEKLY_SCHEDULE
            else -> SessionSourceType.FREE
        }
        val finalTopicId = topic?.id ?: if (lockedReview) initialContext.topicId else null

        return SessionContext(
            sourceType = effectiveSource,
            subjectId = subject?.id ?: if (lockedReview) initialContext.subjectId else null,
            subjectName = subject?.name ?: if (lockedReview) initialContext.subjectName else null,
            topicId = finalTopicId,
            topicTitle = topic?.title ?: if (lockedReview) initialContext.topicTitle else null,
            activityTypeId = activity?.id,
            activityTypeName = activity?.name,
            cycleItemId = if (effectiveSource == SessionSourceType.CYCLE) draft.selectedCycleItemId else null,
            scheduleBlockId = if (effectiveSource == SessionSourceType.WEEKLY_SCHEDULE) draft.selectedScheduleBlockId else null,
            reviewTaskId = if (lockedReview) initialContext.reviewTaskId else null,
            initialNotes = draft.notes,
            requestReviewAfterSession = !lockedReview && finalTopicId != null && draft.requestReview,
        )
    }

    private fun keepTopicIfBelongsToSubject(
        selectedTopicId: Long?,
        subjectId: Long,
        topics: List<Topic>,
    ): Long? = if (topics.none { it.id == selectedTopicId && it.subjectId == subjectId }) {
        null
    } else {
        selectedTopicId
    }
}
