package com.example.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.example.domain.CycleProgressionCalculator
import com.example.domain.DateRange
import com.example.domain.DateUtils
import com.example.domain.DomainValidationException
import com.example.domain.MetricsPeriod
import com.example.domain.PostSessionResult
import com.example.domain.ReviewSequenceCalculator
import com.example.domain.ReviewStatus
import com.example.domain.ReviewTask
import com.example.domain.ScheduledReviewDraft
import com.example.domain.SessionMode
import com.example.domain.SessionStatus
import com.example.domain.StudyMetrics
import com.example.domain.StudySession
import com.example.domain.SubjectMetric
import com.example.domain.TopicReviewSummary
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

internal class SessionAndReviewRepositoryHelper(
    private val db: AppDatabase,
) {
    private val subjectDao = db.subjectDao()
    private val topicDao = db.topicDao()
    private val cycleDao = db.cycleDao()
    private val reviewDao = db.reviewDao()
    private val sessionDao = db.sessionDao()

    fun observeSessions(range: DateRange?): Flow<List<StudySession>> =
        (if (range == null) {
            sessionDao.observeSessionsAll()
        } else {
            sessionDao.observeSessionsInRange(range.startMillis, range.endMillis)
        }).map { rows -> rows.map { it.toDomain() } }

    suspend fun getSessionsPage(
        range: DateRange?,
        subjectId: Long?,
        cursorMillis: Long?,
        cursorId: Long?,
        limit: Int,
    ): List<StudySession> {
        val safeLimit = limit.coerceAtLeast(1)
        val rows = if (cursorMillis == null || cursorId == null) {
            when {
                subjectId == null && range == null ->
                    sessionDao.getSessionsPageAllFirst(safeLimit)
                subjectId == null && range != null ->
                    sessionDao.getSessionsPageInRangeFirst(range.startMillis, range.endMillis, safeLimit)
                subjectId != null && range == null ->
                    sessionDao.getSessionsPageBySubjectFirst(subjectId, safeLimit)
                subjectId != null && range != null ->
                    sessionDao.getSessionsPageBySubjectInRangeFirst(subjectId, range.startMillis, range.endMillis, safeLimit)
                else -> emptyList()
            }
        } else {
            when {
                subjectId == null && range == null ->
                    sessionDao.getSessionsPageAllAfter(cursorMillis, cursorId, safeLimit)
                subjectId == null && range != null ->
                    sessionDao.getSessionsPageInRangeAfter(range.startMillis, range.endMillis, cursorMillis, cursorId, safeLimit)
                subjectId != null && range == null ->
                    sessionDao.getSessionsPageBySubjectAfter(subjectId, cursorMillis, cursorId, safeLimit)
                subjectId != null && range != null ->
                    sessionDao.getSessionsPageBySubjectInRangeAfter(subjectId, range.startMillis, range.endMillis, cursorMillis, cursorId, safeLimit)
                else -> emptyList()
            }
        }
        return rows.map { it.toDomain() }
    }

    fun observeMetricsInvalidation(): Flow<Unit> =
        combine(
            sessionDao.observeChanged(),
            subjectDao.observeChanged(),
        ) { _, _ -> }

    fun observeTodayStats(): Flow<Pair<Int, Int>> {
        val today = DateUtils.todayEpochDay()
        val start = DateUtils.startOfDayMillis(today)
        val end = DateUtils.endOfDayMillis(today)
        return combine(
            sessionDao.observePomodorosCount(start, end),
            sessionDao.observeFocusedSeconds(start, end),
        ) { pomodoros, seconds -> pomodoros to seconds }
    }

    fun observePendingPostSummarySession(): Flow<StudySession?> =
        sessionDao.observePendingPostSummary().map { it?.toDomain() }

    suspend fun advanceCycleProgressInternal(cycleItemId: Long, addedMinutes: Int) {
        val itemEntity = cycleDao.getItemByIdSync(cycleItemId) ?: return
        val cycle = cycleDao.getCycleByIdSync(itemEntity.cycleId) ?: return
        val domainItems = cycleDao.getItemsSync(cycle.id).map { it.toDomain() }
        val result = CycleProgressionCalculator.calculateNext(
            items = domainItems,
            currentIndex = cycle.currentIndex,
            completedItemId = cycleItemId,
            addedMinutes = addedMinutes,
        ) ?: return
        cycleDao.updateItemAccumulated(result.updatedItemId, result.newAccumulatedMinutes)
        cycleDao.updatePointer(cycle.id, result.nextIndex, result.completedLapIncrement)
    }

    suspend fun recordSessionAndAdvanceIdempotent(session: StudySession): PostSessionResult {
        if (session.durationSeconds < 0) throw DomainValidationException("Duração inválida.")
        return db.withTransaction {
            val uid = session.sessionUid?.takeIf { it.isNotBlank() }
            if (uid != null) {
                val existing = sessionDao.findBySessionUid(uid)
                if (existing != null) {
                    return@withTransaction PostSessionResult(
                        sessionId = existing.id,
                        alreadyRecorded = true,
                    )
                }
            }

            // RN002: Only naturally COMPLETED focus sessions count as Pomodoros
            val effectivePomodoroCount = when {
                session.mode != SessionMode.FOCUS -> 0
                session.status == SessionStatus.COMPLETED -> session.pomodoroCount.coerceAtLeast(1)
                else -> 0
            }

            val insertedId = sessionDao.insertIgnore(
                StudySessionEntity(
                    id = 0L,
                    subjectId = session.subjectId,
                    topicId = session.topicId,
                    activityTypeId = session.activityTypeId,
                    sourceType = session.sourceType,
                    cycleItemId = session.cycleItemId,
                    scheduleBlockId = session.scheduleBlockId,
                    reviewTaskId = session.reviewTaskId,
                    mode = session.mode,
                    status = session.status,
                    startedAtMillis = session.startedAtMillis,
                    endedAtMillis = session.endedAtMillis,
                    durationSeconds = session.durationSeconds,
                    pomodoroCount = effectivePomodoroCount,
                    notes = session.notes.trim(),
                    sessionUid = uid,
                    pendingPostSummary = session.mode == SessionMode.FOCUS &&
                        session.status == SessionStatus.COMPLETED &&
                        session.pendingPostSummary,
                ),
            )

            if (insertedId == -1L && uid != null) {
                val existing = sessionDao.findBySessionUid(uid)
                if (existing != null) {
                    return@withTransaction PostSessionResult(
                        sessionId = existing.id,
                        alreadyRecorded = true,
                    )
                }
            }

            if (session.mode == SessionMode.FOCUS) {
                val minutes = session.durationSeconds / 60
                if (minutes >= 1 &&
                    (session.status == SessionStatus.COMPLETED ||
                        session.status == SessionStatus.MANUAL ||
                        session.status == SessionStatus.INTERRUPTED)
                ) {
                    session.cycleItemId?.let { advanceCycleProgressInternal(it, minutes) }
                }

                if (session.status == SessionStatus.COMPLETED || session.status == SessionStatus.MANUAL) {
                    session.topicId?.let { topicDao.markStudiedNow(it, session.endedAtMillis) }
                }

                if (session.status == SessionStatus.COMPLETED) {
                    session.reviewTaskId?.let { taskId ->
                        val task = reviewDao.getTaskByIdSync(taskId)
                        val updatedRows = reviewDao.completeTaskIfPending(taskId, session.endedAtMillis)
                        if (updatedRows == 1 && task != null) {
                            scheduleNextReviewAfterCompletion(
                                completedTask = task,
                                completedAtMillis = session.endedAtMillis,
                                sourceSessionId = insertedId,
                            )
                        }
                    }
                }
            }

            PostSessionResult(
                sessionId = insertedId,
                alreadyRecorded = false,
            )
        }
    }

    suspend fun markPostSummaryCompleted(sessionId: Long, notes: String?) {
        if (notes != null) {
            sessionDao.completePostSummary(sessionId, notes.trim())
        } else {
            sessionDao.clearPendingPostSummary(sessionId)
        }
    }

    suspend fun dismissPostSummaryPermanently(sessionId: Long) {
        sessionDao.clearPendingPostSummary(sessionId)
    }

    suspend fun updateSessionNotes(sessionId: Long, notes: String) {
        sessionDao.updateNotes(sessionId, notes.trim())
    }

    suspend fun deleteSession(sessionId: Long) {
        sessionDao.deleteById(sessionId)
    }

    suspend fun computeMetrics(period: MetricsPeriod): StudyMetrics {
        val today = DateUtils.todayEpochDay()
        val range: DateRange? = when (period) {
            MetricsPeriod.TODAY -> DateRange(DateUtils.startOfDayMillis(today), DateUtils.endOfDayMillis(today))
            MetricsPeriod.DAYS_7 -> DateRange(DateUtils.startOfDayMillis(today - 6), DateUtils.endOfDayMillis(today))
            MetricsPeriod.DAYS_30 -> DateRange(DateUtils.startOfDayMillis(today - 29), DateUtils.endOfDayMillis(today))
            MetricsPeriod.ALL -> null
        }
        val rows = if (range == null) {
            sessionDao.getSubjectMetricsAll()
        } else {
            sessionDao.getSubjectMetricsInRange(range.startMillis, range.endMillis)
        }
        val totalSeconds = rows.sumOf { it.totalSeconds }
        val totalPomodoros = rows.sumOf { it.pomodoros }

        // RN016: Streak ignores period filter and counts only FOCUS COMPLETED/INTERRUPTED.
        val streak = computeStreak(todayEpochDay = today)

        val bySubject = rows.map { row ->
            val token = row.colorToken ?: if (row.subjectId == null) "secondary" else "primary"
            SubjectMetric(
                subjectId = row.subjectId,
                subjectName = row.subjectName ?: "Sem disciplina",
                colorToken = token,
                totalSeconds = row.totalSeconds,
                pomodoros = row.pomodoros,
                sharePercent = if (totalSeconds > 0) row.totalSeconds.toFloat() / totalSeconds.toFloat() else 0f,
            )
        }

        return StudyMetrics(
            totalFocusedSeconds = totalSeconds,
            totalPomodoros = totalPomodoros,
            currentStreakDays = streak,
            bySubject = bySubject,
        )
    }

    /**
     * RN016: Reads ordered timestamps in progressive keyset batches (no fixed LIMIT cap)
     * until a gap in local calendar days proves the streak has ended or rows are exhausted.
     */
    internal suspend fun computeStreak(
        todayEpochDay: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        batchSize: Int = STREAK_BATCH_SIZE,
    ): Int {
        val safeBatchSize = batchSize.coerceAtLeast(1)
        val cal = Calendar.getInstance(timeZone)
        fun epochDayOf(millis: Long): Long {
            cal.timeInMillis = millis
            return DateUtils.toEpochDay(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH),
            )
        }

        var streak = 0
        var expectedDay = todayEpochDay
        var cursorMillis: Long? = null
        var cursorId = 0L

        while (true) {
            val page = if (cursorMillis == null) {
                sessionDao.getFocusTimestampsFirstPage(safeBatchSize)
            } else {
                sessionDao.getFocusTimestampsAfter(cursorMillis, cursorId, safeBatchSize)
            }
            if (page.isEmpty()) return streak

            for (row in page) {
                val day = epochDayOf(row.startedAtMillis)
                if (day > expectedDay) {
                    continue
                }
                if (day == expectedDay) {
                    streak++
                    expectedDay--
                } else if (streak == 0 && day == todayEpochDay - 1L) {
                    streak = 1
                    expectedDay = todayEpochDay - 2L
                } else {
                    return streak
                }
            }

            if (page.size < safeBatchSize) return streak
            val last = page.last()
            cursorMillis = last.startedAtMillis
            cursorId = last.id
        }
    }

    fun observeReviewTasks(): Flow<List<ReviewTask>> =
        reviewDao.observeTasks().map { rows -> rows.map { it.toDomain() } }

    fun observePendingReviewTasks(): Flow<List<ReviewTask>> =
        reviewDao.observePendingTasks().map { rows -> rows.map { it.toDomain() } }

    fun observePendingDueDaysForTopic(topicId: Long): Flow<Set<Long>> =
        reviewDao.observePendingDueDaysForTopic(topicId).map { it.toSet() }

    fun observeTopicReviewSummaries(todayEpochDay: Long): Flow<List<TopicReviewSummary>> =
        reviewDao.observeTopicReviewSummaries(todayEpochDay).map { rows -> rows.map { it.toDomain() } }

    fun observeReviewTasksForTopic(topicId: Long): Flow<List<ReviewTask>> =
        reviewDao.observeTasksForTopic(topicId).map { rows -> rows.map { it.toDomain() } }

    fun observePendingReviewsCount(upToEpochDay: Long): Flow<Int> =
        reviewDao.observePendingCount(upToEpochDay)

    suspend fun saveSelectedReviews(
        topicId: Long,
        drafts: List<ScheduledReviewDraft>,
        sourceSessionId: Long? = null,
    ): Int = db.withTransaction {
        val topic = topicDao.getByIdSync(topicId)
            ?: throw DomainValidationException("Assunto não encontrado.")
        var inserted = 0
        drafts.forEach { draft ->
            val rowId = reviewDao.insertTaskIgnore(
                ReviewTaskEntity(
                    topicId = topic.id,
                    subjectId = topic.subjectId,
                    dueDateEpochDay = draft.dueDateEpochDay,
                    stageIndex = draft.stageIndex,
                    intervalDays = draft.intervalDays,
                    status = ReviewStatus.PENDING,
                    rationale = draft.rationale,
                    sourceSessionId = sourceSessionId,
                ),
            )
            if (rowId != -1L) inserted++
        }
        inserted
    }

    private suspend fun scheduleNextReviewAfterCompletion(
        completedTask: ReviewTaskEntity,
        completedAtMillis: Long,
        sourceSessionId: Long?,
    ) {
        val topic = topicDao.getByIdSync(completedTask.topicId) ?: return
        if (reviewDao.countPendingForTopic(topic.id) > 0) return
        val nextDraft = ReviewSequenceCalculator.nextDraftAfterCompletion(
            intervalsCsv = topic.reviewIntervalsCsv,
            completedStageIndex = completedTask.stageIndex,
            completionEpochDay = DateUtils.todayEpochDay(completedAtMillis),
        ) ?: return
        reviewDao.insertTaskIgnore(
            ReviewTaskEntity(
                topicId = topic.id,
                subjectId = topic.subjectId,
                dueDateEpochDay = nextDraft.dueDateEpochDay,
                stageIndex = nextDraft.stageIndex,
                intervalDays = nextDraft.intervalDays,
                status = ReviewStatus.PENDING,
                rationale = nextDraft.rationale,
                sourceSessionId = sourceSessionId,
            ),
        )
    }

    suspend fun completeReviewTask(taskId: Long) {
        db.withTransaction {
            val task = reviewDao.getTaskByIdSync(taskId) ?: return@withTransaction
            val now = System.currentTimeMillis()
            val updatedRows = reviewDao.completeTaskIfPending(taskId, now)
            if (updatedRows == 1) {
                scheduleNextReviewAfterCompletion(
                    completedTask = task,
                    completedAtMillis = now,
                    sourceSessionId = null,
                )
            }
        }
    }

    suspend fun countPendingReviewsForTopic(topicId: Long): Int =
        reviewDao.countPendingForTopic(topicId)

    suspend fun snoozeReviewTask(taskId: Long, days: Int) {
        val task = reviewDao.getTaskByIdSync(taskId) ?: return
        val newDue = maxOf(task.dueDateEpochDay, DateUtils.todayEpochDay()) + days.coerceAtLeast(1)
        try {
            reviewDao.updateTaskDueDate(taskId, newDue)
        } catch (_: SQLiteConstraintException) {
            throw DomainValidationException("Já existe uma revisão pendente deste assunto para ${DateUtils.formatDateBr(newDue)}.")
        }
    }

    suspend fun skipReviewTask(taskId: Long) {
        reviewDao.updateTaskStatus(taskId, ReviewStatus.SKIPPED, System.currentTimeMillis())
    }

    suspend fun deleteReviewTask(taskId: Long) {
        reviewDao.deleteTaskById(taskId)
    }

    suspend fun getPendingReviewsCountSync(upToEpochDay: Long): Int =
        reviewDao.getPendingCountSync(upToEpochDay)

    companion object {
        internal const val STREAK_BATCH_SIZE = 256
    }
}
