package com.example.domain

import kotlinx.coroutines.flow.Flow

interface StudyRepository {
    // Subjects & Topics
    fun observeSubjects(includeArchived: Boolean = false): Flow<List<Subject>>
    fun observeTopics(subjectId: Long): Flow<List<Topic>>
    fun observeAllTopics(): Flow<List<Topic>>
    suspend fun saveSubject(subject: Subject): Long
    suspend fun archiveSubject(subjectId: Long, archived: Boolean)
    suspend fun deleteSubject(subjectId: Long)
    suspend fun saveTopic(topic: Topic): Long
    suspend fun updateTopicStatus(topicId: Long, status: TopicStatus)
    suspend fun deleteTopic(topicId: Long)

    // Activity Types (RN012)
    fun observeActivityTypes(onlyActive: Boolean = false): Flow<List<ActivityType>>
    suspend fun saveActivityType(activityType: ActivityType): Long
    suspend fun renameActivityType(id: Long, newName: String)
    suspend fun setActivityTypeActive(id: Long, active: Boolean)
    suspend fun countActivityTypeReferences(id: Long): Int
    suspend fun deleteActivityType(id: Long)

    // Study Cycles
    fun observeCycles(): Flow<List<StudyCycle>>
    fun observeActiveCycle(): Flow<StudyCycle?>
    fun observeCycleItems(cycleId: Long): Flow<List<CycleItem>>
    suspend fun saveCycle(cycle: StudyCycle): Long
    suspend fun setActiveCycle(cycleId: Long)
    suspend fun duplicateCycle(cycleId: Long, newName: String): Long
    suspend fun deleteCycle(cycleId: Long)
    suspend fun saveCycleItem(item: CycleItem): Long
    suspend fun deleteCycleItem(itemId: Long)
    suspend fun moveCycleItem(cycleId: Long, itemId: Long, direction: Int)
    suspend fun advanceCycleProgress(cycleItemId: Long, addedMinutes: Int)

    // Weekly Schedules
    fun observeSchedules(): Flow<List<WeeklySchedule>>
    fun observeActiveSchedule(): Flow<WeeklySchedule?>
    fun observeScheduleBlocks(scheduleId: Long): Flow<List<ScheduleBlock>>
    suspend fun saveSchedule(schedule: WeeklySchedule): Long
    suspend fun setActiveSchedule(scheduleId: Long)
    suspend fun duplicateSchedule(scheduleId: Long, newName: String): Long
    suspend fun deleteSchedule(scheduleId: Long)
    suspend fun saveScheduleBlock(block: ScheduleBlock): Long
    suspend fun deleteScheduleBlock(blockId: Long)

    // Sessions & Metrics
    fun observeSessions(range: DateRange? = null): Flow<List<StudySession>>
    suspend fun getSessionsPage(
        range: DateRange? = null,
        subjectId: Long? = null,
        cursorMillis: Long? = null,
        cursorId: Long? = null,
        limit: Int,
    ): List<StudySession>
    fun observeTodayStats(): Flow<Pair<Int, Int>> // (pomodoros, focusedSeconds)
    fun observePendingPostSummarySession(): Flow<StudySession?>
    suspend fun recordSessionAndAdvance(session: StudySession): Long
    suspend fun recordSessionAndAdvanceIdempotent(session: StudySession): PostSessionResult
    suspend fun markPostSummaryCompleted(sessionId: Long, notes: String?)
    suspend fun dismissPostSummaryPermanently(sessionId: Long)
    suspend fun updateSessionNotes(sessionId: Long, notes: String)
    suspend fun deleteSession(sessionId: Long)
    suspend fun computeMetrics(period: MetricsPeriod): StudyMetrics
    fun observeMetricsInvalidation(): Flow<Unit>

    // Review Tasks (per-topic v5 intervals or manual date)
    fun observeReviewTasks(): Flow<List<ReviewTask>>
    fun observePendingReviewTasks(): Flow<List<ReviewTask>>
    fun observePendingDueDaysForTopic(topicId: Long): Flow<Set<Long>>
    fun observeTopicReviewSummaries(todayEpochDay: Long): Flow<List<TopicReviewSummary>>
    fun observeReviewTasksForTopic(topicId: Long): Flow<List<ReviewTask>>
    fun observePendingReviewsCount(upToEpochDay: Long): Flow<Int>
    suspend fun saveSelectedReviews(
        topicId: Long,
        drafts: List<ScheduledReviewDraft>,
        sourceSessionId: Long? = null,
    ): Int
    suspend fun updateTopicReviewIntervals(topicId: Long, intervals: List<Int>): String
    suspend fun countPendingReviewsForTopic(topicId: Long): Int
    suspend fun backfillEmptyTopicReviewIntervals(effectiveCsv: String): Int
    suspend fun completeReviewTask(taskId: Long)
    suspend fun snoozeReviewTask(taskId: Long, days: Int)
    suspend fun skipReviewTask(taskId: Long)
    suspend fun deleteReviewTask(taskId: Long)
    suspend fun getPendingReviewsCountSync(upToEpochDay: Long): Int

    // Blocker Rules
    fun observeBlockRules(): Flow<List<BlockRule>>
    suspend fun addBlockRule(targetType: BlockTargetType, rawIdentifier: String, label: String): Long
    suspend fun toggleBlockRule(ruleId: Long, enabled: Boolean)
    suspend fun deleteBlockRule(ruleId: Long)
    suspend fun getEnabledBlockRulesSync(): List<BlockRule>
}

interface BlockerCoordinator {
    val permissionStatus: Flow<BlockerPermissionStatus>
    suspend fun refreshStatus()
    suspend fun activateDuringFocus()
    suspend fun deactivate()
    suspend fun setRedirectModeEnabled(enabled: Boolean)
    fun queryLaunchableApps(): List<InstalledAppInfo>
}
