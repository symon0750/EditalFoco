package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.domain.ReviewStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface CycleDao {
    @Query("SELECT * FROM study_cycles ORDER BY is_active DESC, name ASC")
    fun observeCycles(): Flow<List<StudyCycleEntity>>

    @Query("SELECT * FROM study_cycles WHERE is_active = 1 LIMIT 1")
    fun observeActiveCycle(): Flow<StudyCycleEntity?>

    @Query("SELECT * FROM study_cycles WHERE id = :id LIMIT 1")
    suspend fun getCycleByIdSync(id: Long): StudyCycleEntity?

    @Query(
        """
        SELECT ci.id, ci.cycle_id, ci.subject_id, ci.target_minutes, ci.accumulated_minutes, ci.sort_order,
               s.name AS subject_name, s.color_token AS subject_color_token
        FROM cycle_items ci
        INNER JOIN subjects s ON s.id = ci.subject_id
        WHERE ci.cycle_id = :cycleId
        ORDER BY ci.sort_order ASC, ci.id ASC
        """
    )
    fun observeItems(cycleId: Long): Flow<List<CycleItemRow>>

    @Query(
        """
        SELECT ci.id, ci.cycle_id, ci.subject_id, ci.target_minutes, ci.accumulated_minutes, ci.sort_order,
               s.name AS subject_name, s.color_token AS subject_color_token
        FROM cycle_items ci
        INNER JOIN subjects s ON s.id = ci.subject_id
        WHERE ci.cycle_id = :cycleId
        ORDER BY ci.sort_order ASC, ci.id ASC
        """
    )
    suspend fun getItemsSync(cycleId: Long): List<CycleItemRow>

    @Query("SELECT * FROM cycle_items WHERE id = :id LIMIT 1")
    suspend fun getItemByIdSync(id: Long): CycleItemEntity?

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM cycle_items WHERE cycle_id = :cycleId")
    suspend fun nextSortOrder(cycleId: Long): Int

    @Insert
    suspend fun insertCycle(entity: StudyCycleEntity): Long

    @Update
    suspend fun updateCycle(entity: StudyCycleEntity)

    @Query("UPDATE study_cycles SET is_active = 0")
    suspend fun deactivateAllCycles()

    @Query("UPDATE study_cycles SET is_active = 1 WHERE id = :cycleId")
    suspend fun activateCycle(cycleId: Long)

    @Query("UPDATE study_cycles SET current_index = :index, completed_laps = completed_laps + :lapIncrement WHERE id = :cycleId")
    suspend fun updatePointer(cycleId: Long, index: Int, lapIncrement: Int)

    @Query("DELETE FROM study_cycles WHERE id = :id")
    suspend fun deleteCycle(id: Long)

    @Insert
    suspend fun insertItem(entity: CycleItemEntity): Long

    @Update
    suspend fun updateItem(entity: CycleItemEntity)

    @Query("UPDATE cycle_items SET accumulated_minutes = :minutes WHERE id = :itemId")
    suspend fun updateItemAccumulated(itemId: Long, minutes: Int)

    @Query("UPDATE cycle_items SET sort_order = :order WHERE id = :itemId")
    suspend fun updateItemOrder(itemId: Long, order: Int)

    @Query("DELETE FROM cycle_items WHERE id = :itemId")
    suspend fun deleteItem(itemId: Long)
}

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM weekly_schedules ORDER BY is_active DESC, name ASC")
    fun observeSchedules(): Flow<List<WeeklyScheduleEntity>>

    @Query("SELECT * FROM weekly_schedules WHERE is_active = 1 LIMIT 1")
    fun observeActiveSchedule(): Flow<WeeklyScheduleEntity?>

    @Query("SELECT * FROM weekly_schedules WHERE id = :id LIMIT 1")
    suspend fun getScheduleByIdSync(id: Long): WeeklyScheduleEntity?

    @Query(
        """
        SELECT sb.id, sb.schedule_id, sb.day_of_week, sb.subject_id, sb.target_minutes,
               sb.start_time_minutes, sb.sort_order, sb.topic_id,
               s.name AS subject_name, s.color_token AS subject_color_token
        FROM schedule_blocks sb
        INNER JOIN subjects s ON s.id = sb.subject_id
        WHERE sb.schedule_id = :scheduleId
        ORDER BY sb.day_of_week ASC,
                 CASE WHEN sb.start_time_minutes IS NULL THEN 1 ELSE 0 END,
                 sb.start_time_minutes ASC,
                 sb.sort_order ASC,
                 sb.id ASC
        """
    )
    suspend fun getBlocksSync(scheduleId: Long): List<ScheduleBlockRow>

    @Query(
        """
        SELECT sb.id, sb.schedule_id, sb.day_of_week, sb.subject_id, sb.target_minutes,
               sb.start_time_minutes, sb.sort_order, sb.topic_id,
               s.name AS subject_name, s.color_token AS subject_color_token
        FROM schedule_blocks sb
        INNER JOIN subjects s ON s.id = sb.subject_id
        WHERE sb.schedule_id = :scheduleId
        ORDER BY sb.day_of_week ASC,
                 CASE WHEN sb.start_time_minutes IS NULL THEN 1 ELSE 0 END,
                 sb.start_time_minutes ASC,
                 sb.sort_order ASC,
                 sb.id ASC
        """
    )
    fun observeBlocks(scheduleId: Long): Flow<List<ScheduleBlockRow>>

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM schedule_blocks WHERE schedule_id = :scheduleId AND day_of_week = :dayOfWeek")
    suspend fun nextSortOrder(scheduleId: Long, dayOfWeek: Int): Int

    @Insert
    suspend fun insertSchedule(entity: WeeklyScheduleEntity): Long

    @Update
    suspend fun updateSchedule(entity: WeeklyScheduleEntity)

    @Query("UPDATE weekly_schedules SET is_active = 0")
    suspend fun deactivateAllSchedules()

    @Query("UPDATE weekly_schedules SET is_active = 1 WHERE id = :scheduleId")
    suspend fun activateSchedule(scheduleId: Long)

    @Query("DELETE FROM weekly_schedules WHERE id = :id")
    suspend fun deleteSchedule(id: Long)

    @Insert
    suspend fun insertBlock(entity: ScheduleBlockEntity): Long

    @Update
    suspend fun updateBlock(entity: ScheduleBlockEntity)

    @Query("DELETE FROM schedule_blocks WHERE id = :blockId")
    suspend fun deleteBlock(blockId: Long)
}

@Dao
interface ReviewDao {
    @Query(
        """
        SELECT rt.id, rt.topic_id, rt.subject_id, rt.due_date_epoch_day, rt.stage_index,
               rt.interval_days, rt.status, rt.rationale, rt.completed_at_millis,
               rt.source_session_id,
               t.title AS topic_title, s.name AS subject_name, s.color_token AS subject_color_token
        FROM review_tasks rt
        INNER JOIN topics t ON t.id = rt.topic_id
        INNER JOIN subjects s ON s.id = rt.subject_id
        ORDER BY CASE WHEN rt.status = 'PENDING' THEN 0 ELSE 1 END,
                 rt.due_date_epoch_day ASC,
                 rt.stage_index ASC
        """
    )
    fun observeTasks(): Flow<List<ReviewTaskRow>>

    @Query(
        """
        SELECT rt.id, rt.topic_id, rt.subject_id, rt.due_date_epoch_day, rt.stage_index,
               rt.interval_days, rt.status, rt.rationale, rt.completed_at_millis,
               rt.source_session_id,
               t.title AS topic_title, s.name AS subject_name, s.color_token AS subject_color_token
        FROM review_tasks rt
        INNER JOIN topics t ON t.id = rt.topic_id
        INNER JOIN subjects s ON s.id = rt.subject_id
        WHERE rt.status = 'PENDING'
        ORDER BY rt.due_date_epoch_day ASC,
                 rt.stage_index ASC,
                 t.title ASC
        """
    )
    fun observePendingTasks(): Flow<List<ReviewTaskRow>>

    @Query(
        """
        SELECT due_date_epoch_day
        FROM review_tasks
        WHERE topic_id = :topicId AND status = 'PENDING'
        """
    )
    fun observePendingDueDaysForTopic(topicId: Long): Flow<List<Long>>

    @Query(
        """
        SELECT t.id AS topic_id,
               t.subject_id,
               s.name AS subject_name,
               s.color_token AS subject_color_token,
               t.title AS topic_title,
               t.review_intervals_csv,
               MIN(CASE WHEN rt.status = 'PENDING' THEN rt.due_date_epoch_day END) AS next_pending_due_day,
               MAX(CASE WHEN rt.status = 'PENDING' AND rt.due_date_epoch_day < :todayEpochDay THEN 1 ELSE 0 END) AS has_overdue,
               MAX(CASE WHEN rt.status = 'PENDING' AND rt.due_date_epoch_day = :todayEpochDay THEN 1 ELSE 0 END) AS has_today,
               SUM(CASE WHEN rt.status = 'COMPLETED' THEN 1 ELSE 0 END) AS completed_count
        FROM topics t
        INNER JOIN subjects s ON s.id = t.subject_id
        LEFT JOIN review_tasks rt ON rt.topic_id = t.id
        WHERE t.is_archived = 0 AND s.is_archived = 0
        GROUP BY t.id
        ORDER BY s.name ASC, t.title ASC, t.id ASC
        """
    )
    fun observeTopicReviewSummaries(todayEpochDay: Long): Flow<List<TopicReviewSummaryRow>>

    @Query(
        """
        SELECT rt.id, rt.topic_id, rt.subject_id, rt.due_date_epoch_day, rt.stage_index,
               rt.interval_days, rt.status, rt.rationale, rt.completed_at_millis,
               rt.source_session_id,
               t.title AS topic_title, s.name AS subject_name, s.color_token AS subject_color_token
        FROM review_tasks rt
        INNER JOIN topics t ON t.id = rt.topic_id
        INNER JOIN subjects s ON s.id = rt.subject_id
        WHERE rt.topic_id = :topicId
        ORDER BY CASE WHEN rt.status = 'PENDING' THEN 0 ELSE 1 END,
                 rt.due_date_epoch_day ASC,
                 rt.stage_index ASC
        """
    )
    fun observeTasksForTopic(topicId: Long): Flow<List<ReviewTaskRow>>

    @Query("SELECT COUNT(*) FROM review_tasks WHERE status = 'PENDING' AND due_date_epoch_day <= :upToEpochDay")
    fun observePendingCount(upToEpochDay: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM review_tasks WHERE status = 'PENDING' AND due_date_epoch_day <= :upToEpochDay")
    suspend fun getPendingCountSync(upToEpochDay: Long): Int

    @Query("SELECT COUNT(*) FROM review_tasks WHERE topic_id = :topicId AND status = 'PENDING'")
    suspend fun countPendingForTopic(topicId: Long): Int

    @Query("SELECT * FROM review_tasks WHERE id = :id LIMIT 1")
    suspend fun getTaskByIdSync(id: Long): ReviewTaskEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTaskIgnore(entity: ReviewTaskEntity): Long

    @Query("UPDATE review_tasks SET status = :status, completed_at_millis = :completedAt WHERE id = :id")
    suspend fun updateTaskStatus(id: Long, status: ReviewStatus, completedAt: Long?)

    @Query("UPDATE review_tasks SET status = 'COMPLETED', completed_at_millis = :completedAt WHERE id = :id AND status = 'PENDING'")
    suspend fun completeTaskIfPending(id: Long, completedAt: Long): Int

    @Query("UPDATE review_tasks SET due_date_epoch_day = :newDueDay WHERE id = :id")
    suspend fun updateTaskDueDate(id: Long, newDueDay: Long)

    @Query("DELETE FROM review_tasks WHERE id = :id")
    suspend fun deleteTaskById(id: Long)
}

@Dao
interface SessionDao {
    @Query(
        """
        SELECT ss.id, ss.subject_id, ss.topic_id, ss.activity_type_id, ss.source_type,
               ss.cycle_item_id, ss.schedule_block_id, ss.review_task_id,
               ss.mode, ss.status, ss.started_at_millis, ss.ended_at_millis,
               ss.duration_seconds, ss.pomodoro_count, ss.notes,
               ss.session_uid, ss.pending_post_summary,
               s.name AS subject_name, t.title AS topic_title, a.name AS activity_type_name
        FROM study_sessions ss
        LEFT JOIN subjects s ON s.id = ss.subject_id
        LEFT JOIN topics t ON t.id = ss.topic_id
        LEFT JOIN activity_types a ON a.id = ss.activity_type_id
        ORDER BY ss.started_at_millis DESC, ss.id DESC
        """
    )
    fun observeSessionsAll(): Flow<List<StudySessionRow>>

    @Query(
        """
        SELECT ss.id, ss.subject_id, ss.topic_id, ss.activity_type_id, ss.source_type,
               ss.cycle_item_id, ss.schedule_block_id, ss.review_task_id,
               ss.mode, ss.status, ss.started_at_millis, ss.ended_at_millis,
               ss.duration_seconds, ss.pomodoro_count, ss.notes,
               ss.session_uid, ss.pending_post_summary,
               s.name AS subject_name, t.title AS topic_title, a.name AS activity_type_name
        FROM study_sessions ss
        LEFT JOIN subjects s ON s.id = ss.subject_id
        LEFT JOIN topics t ON t.id = ss.topic_id
        LEFT JOIN activity_types a ON a.id = ss.activity_type_id
        WHERE ss.started_at_millis >= :startMillis
          AND ss.started_at_millis <= :endMillis
        ORDER BY ss.started_at_millis DESC, ss.id DESC
        """
    )
    fun observeSessionsInRange(startMillis: Long, endMillis: Long): Flow<List<StudySessionRow>>

    @Query("SELECT 1 FROM study_sessions LIMIT 1")
    fun observeChanged(): Flow<Int?>

    // P4: Explicit keyset pagination queries (4 filter combinations x first/after).
    // No OFFSET, no IS NULL OR, and always bounded by started_at_millis <= :cursorMillis.
    @Query(
        """
        SELECT ss.id, ss.subject_id, ss.topic_id, ss.activity_type_id, ss.source_type,
               ss.cycle_item_id, ss.schedule_block_id, ss.review_task_id,
               ss.mode, ss.status, ss.started_at_millis, ss.ended_at_millis,
               ss.duration_seconds, ss.pomodoro_count, ss.notes,
               ss.session_uid, ss.pending_post_summary,
               s.name AS subject_name, t.title AS topic_title, a.name AS activity_type_name
        FROM study_sessions ss
        LEFT JOIN subjects s ON s.id = ss.subject_id
        LEFT JOIN topics t ON t.id = ss.topic_id
        LEFT JOIN activity_types a ON a.id = ss.activity_type_id
        ORDER BY ss.started_at_millis DESC, ss.id DESC
        LIMIT :limit
        """
    )
    suspend fun getSessionsPageAllFirst(limit: Int): List<StudySessionRow>

    @Query(
        """
        SELECT ss.id, ss.subject_id, ss.topic_id, ss.activity_type_id, ss.source_type,
               ss.cycle_item_id, ss.schedule_block_id, ss.review_task_id,
               ss.mode, ss.status, ss.started_at_millis, ss.ended_at_millis,
               ss.duration_seconds, ss.pomodoro_count, ss.notes,
               ss.session_uid, ss.pending_post_summary,
               s.name AS subject_name, t.title AS topic_title, a.name AS activity_type_name
        FROM study_sessions ss
        LEFT JOIN subjects s ON s.id = ss.subject_id
        LEFT JOIN topics t ON t.id = ss.topic_id
        LEFT JOIN activity_types a ON a.id = ss.activity_type_id
        WHERE ss.started_at_millis <= :cursorMillis
          AND (ss.started_at_millis < :cursorMillis OR ss.id < :cursorId)
        ORDER BY ss.started_at_millis DESC, ss.id DESC
        LIMIT :limit
        """
    )
    suspend fun getSessionsPageAllAfter(cursorMillis: Long, cursorId: Long, limit: Int): List<StudySessionRow>

    @Query(
        """
        SELECT ss.id, ss.subject_id, ss.topic_id, ss.activity_type_id, ss.source_type,
               ss.cycle_item_id, ss.schedule_block_id, ss.review_task_id,
               ss.mode, ss.status, ss.started_at_millis, ss.ended_at_millis,
               ss.duration_seconds, ss.pomodoro_count, ss.notes,
               ss.session_uid, ss.pending_post_summary,
               s.name AS subject_name, t.title AS topic_title, a.name AS activity_type_name
        FROM study_sessions ss
        LEFT JOIN subjects s ON s.id = ss.subject_id
        LEFT JOIN topics t ON t.id = ss.topic_id
        LEFT JOIN activity_types a ON a.id = ss.activity_type_id
        WHERE ss.started_at_millis >= :startMillis
          AND ss.started_at_millis <= :endMillis
        ORDER BY ss.started_at_millis DESC, ss.id DESC
        LIMIT :limit
        """
    )
    suspend fun getSessionsPageInRangeFirst(startMillis: Long, endMillis: Long, limit: Int): List<StudySessionRow>

    @Query(
        """
        SELECT ss.id, ss.subject_id, ss.topic_id, ss.activity_type_id, ss.source_type,
               ss.cycle_item_id, ss.schedule_block_id, ss.review_task_id,
               ss.mode, ss.status, ss.started_at_millis, ss.ended_at_millis,
               ss.duration_seconds, ss.pomodoro_count, ss.notes,
               ss.session_uid, ss.pending_post_summary,
               s.name AS subject_name, t.title AS topic_title, a.name AS activity_type_name
        FROM study_sessions ss
        LEFT JOIN subjects s ON s.id = ss.subject_id
        LEFT JOIN topics t ON t.id = ss.topic_id
        LEFT JOIN activity_types a ON a.id = ss.activity_type_id
        WHERE ss.started_at_millis >= :startMillis
          AND ss.started_at_millis <= :endMillis
          AND ss.started_at_millis <= :cursorMillis
          AND (ss.started_at_millis < :cursorMillis OR ss.id < :cursorId)
        ORDER BY ss.started_at_millis DESC, ss.id DESC
        LIMIT :limit
        """
    )
    suspend fun getSessionsPageInRangeAfter(
        startMillis: Long,
        endMillis: Long,
        cursorMillis: Long,
        cursorId: Long,
        limit: Int,
    ): List<StudySessionRow>

    @Query(
        """
        SELECT ss.id, ss.subject_id, ss.topic_id, ss.activity_type_id, ss.source_type,
               ss.cycle_item_id, ss.schedule_block_id, ss.review_task_id,
               ss.mode, ss.status, ss.started_at_millis, ss.ended_at_millis,
               ss.duration_seconds, ss.pomodoro_count, ss.notes,
               ss.session_uid, ss.pending_post_summary,
               s.name AS subject_name, t.title AS topic_title, a.name AS activity_type_name
        FROM study_sessions ss
        LEFT JOIN subjects s ON s.id = ss.subject_id
        LEFT JOIN topics t ON t.id = ss.topic_id
        LEFT JOIN activity_types a ON a.id = ss.activity_type_id
        WHERE ss.subject_id = :subjectId
        ORDER BY ss.started_at_millis DESC, ss.id DESC
        LIMIT :limit
        """
    )
    suspend fun getSessionsPageBySubjectFirst(subjectId: Long, limit: Int): List<StudySessionRow>

    @Query(
        """
        SELECT ss.id, ss.subject_id, ss.topic_id, ss.activity_type_id, ss.source_type,
               ss.cycle_item_id, ss.schedule_block_id, ss.review_task_id,
               ss.mode, ss.status, ss.started_at_millis, ss.ended_at_millis,
               ss.duration_seconds, ss.pomodoro_count, ss.notes,
               ss.session_uid, ss.pending_post_summary,
               s.name AS subject_name, t.title AS topic_title, a.name AS activity_type_name
        FROM study_sessions ss
        LEFT JOIN subjects s ON s.id = ss.subject_id
        LEFT JOIN topics t ON t.id = ss.topic_id
        LEFT JOIN activity_types a ON a.id = ss.activity_type_id
        WHERE ss.subject_id = :subjectId
          AND ss.started_at_millis <= :cursorMillis
          AND (ss.started_at_millis < :cursorMillis OR ss.id < :cursorId)
        ORDER BY ss.started_at_millis DESC, ss.id DESC
        LIMIT :limit
        """
    )
    suspend fun getSessionsPageBySubjectAfter(
        subjectId: Long,
        cursorMillis: Long,
        cursorId: Long,
        limit: Int,
    ): List<StudySessionRow>

    @Query(
        """
        SELECT ss.id, ss.subject_id, ss.topic_id, ss.activity_type_id, ss.source_type,
               ss.cycle_item_id, ss.schedule_block_id, ss.review_task_id,
               ss.mode, ss.status, ss.started_at_millis, ss.ended_at_millis,
               ss.duration_seconds, ss.pomodoro_count, ss.notes,
               ss.session_uid, ss.pending_post_summary,
               s.name AS subject_name, t.title AS topic_title, a.name AS activity_type_name
        FROM study_sessions ss
        LEFT JOIN subjects s ON s.id = ss.subject_id
        LEFT JOIN topics t ON t.id = ss.topic_id
        LEFT JOIN activity_types a ON a.id = ss.activity_type_id
        WHERE ss.subject_id = :subjectId
          AND ss.started_at_millis >= :startMillis
          AND ss.started_at_millis <= :endMillis
        ORDER BY ss.started_at_millis DESC, ss.id DESC
        LIMIT :limit
        """
    )
    suspend fun getSessionsPageBySubjectInRangeFirst(
        subjectId: Long,
        startMillis: Long,
        endMillis: Long,
        limit: Int,
    ): List<StudySessionRow>

    @Query(
        """
        SELECT ss.id, ss.subject_id, ss.topic_id, ss.activity_type_id, ss.source_type,
               ss.cycle_item_id, ss.schedule_block_id, ss.review_task_id,
               ss.mode, ss.status, ss.started_at_millis, ss.ended_at_millis,
               ss.duration_seconds, ss.pomodoro_count, ss.notes,
               ss.session_uid, ss.pending_post_summary,
               s.name AS subject_name, t.title AS topic_title, a.name AS activity_type_name
        FROM study_sessions ss
        LEFT JOIN subjects s ON s.id = ss.subject_id
        LEFT JOIN topics t ON t.id = ss.topic_id
        LEFT JOIN activity_types a ON a.id = ss.activity_type_id
        WHERE ss.subject_id = :subjectId
          AND ss.started_at_millis >= :startMillis
          AND ss.started_at_millis <= :endMillis
          AND ss.started_at_millis <= :cursorMillis
          AND (ss.started_at_millis < :cursorMillis OR ss.id < :cursorId)
        ORDER BY ss.started_at_millis DESC, ss.id DESC
        LIMIT :limit
        """
    )
    suspend fun getSessionsPageBySubjectInRangeAfter(
        subjectId: Long,
        startMillis: Long,
        endMillis: Long,
        cursorMillis: Long,
        cursorId: Long,
        limit: Int,
    ): List<StudySessionRow>

    @Query(
        """
        SELECT ss.subject_id AS subject_id,
               s.name AS subject_name,
               s.color_token AS color_token,
               COALESCE(SUM(ss.duration_seconds), 0) AS total_seconds,
               COALESCE(SUM(ss.pomodoro_count), 0) AS pomodoros
        FROM study_sessions ss
        LEFT JOIN subjects s ON s.id = ss.subject_id
        WHERE ss.mode = 'FOCUS'
          AND ss.status IN ('COMPLETED', 'MANUAL', 'INTERRUPTED')
        GROUP BY ss.subject_id
        ORDER BY total_seconds DESC, ss.subject_id ASC
        """
    )
    suspend fun getSubjectMetricsAll(): List<SubjectMetricRow>

    @Query(
        """
        SELECT ss.subject_id AS subject_id,
               s.name AS subject_name,
               s.color_token AS color_token,
               COALESCE(SUM(ss.duration_seconds), 0) AS total_seconds,
               COALESCE(SUM(ss.pomodoro_count), 0) AS pomodoros
        FROM study_sessions ss
        LEFT JOIN subjects s ON s.id = ss.subject_id
        WHERE ss.mode = 'FOCUS'
          AND ss.status IN ('COMPLETED', 'MANUAL', 'INTERRUPTED')
          AND ss.started_at_millis >= :startMillis
          AND ss.started_at_millis <= :endMillis
        GROUP BY ss.subject_id
        ORDER BY total_seconds DESC, ss.subject_id ASC
        """
    )
    suspend fun getSubjectMetricsInRange(startMillis: Long, endMillis: Long): List<SubjectMetricRow>

    /**
     * RN016: Streak counts only FOCUS sessions with status COMPLETED or INTERRUPTED
     * (breaks and legacy MANUAL sessions are excluded).
     * Read in ordered batches with keyset continuation (no fixed max LIMIT).
     */
    @Query(
        """
        SELECT id, started_at_millis
        FROM study_sessions
        WHERE mode = 'FOCUS'
          AND status IN ('COMPLETED', 'INTERRUPTED')
        ORDER BY started_at_millis DESC, id DESC
        LIMIT :limit
        """
    )
    suspend fun getFocusTimestampsFirstPage(limit: Int): List<SessionTimestampRow>

    @Query(
        """
        SELECT id, started_at_millis
        FROM study_sessions
        WHERE mode = 'FOCUS'
          AND status IN ('COMPLETED', 'INTERRUPTED')
          AND started_at_millis <= :cursorMillis
          AND (started_at_millis < :cursorMillis OR id < :cursorId)
        ORDER BY started_at_millis DESC, id DESC
        LIMIT :limit
        """
    )
    suspend fun getFocusTimestampsAfter(cursorMillis: Long, cursorId: Long, limit: Int): List<SessionTimestampRow>

    @Query(
        """
        SELECT ss.id, ss.subject_id, ss.topic_id, ss.activity_type_id, ss.source_type,
               ss.cycle_item_id, ss.schedule_block_id, ss.review_task_id,
               ss.mode, ss.status, ss.started_at_millis, ss.ended_at_millis,
               ss.duration_seconds, ss.pomodoro_count, ss.notes,
               ss.session_uid, ss.pending_post_summary,
               s.name AS subject_name, t.title AS topic_title, a.name AS activity_type_name
        FROM study_sessions ss
        LEFT JOIN subjects s ON s.id = ss.subject_id
        LEFT JOIN topics t ON t.id = ss.topic_id
        LEFT JOIN activity_types a ON a.id = ss.activity_type_id
        WHERE ss.pending_post_summary = 1
        ORDER BY ss.ended_at_millis DESC, ss.id DESC
        LIMIT 1
        """
    )
    fun observePendingPostSummary(): Flow<StudySessionRow?>

    @Query("SELECT * FROM study_sessions WHERE session_uid = :sessionUid LIMIT 1")
    suspend fun findBySessionUid(sessionUid: String): StudySessionEntity?

    @Query(
        """
        SELECT COALESCE(SUM(pomodoro_count), 0)
        FROM study_sessions
        WHERE mode = 'FOCUS' AND status = 'COMPLETED'
          AND started_at_millis >= :startMillis AND started_at_millis <= :endMillis
        """
    )
    fun observePomodorosCount(startMillis: Long, endMillis: Long): Flow<Int>

    @Query(
        """
        SELECT COALESCE(SUM(duration_seconds), 0)
        FROM study_sessions
        WHERE mode = 'FOCUS' AND status IN ('COMPLETED', 'MANUAL', 'INTERRUPTED')
          AND started_at_millis >= :startMillis AND started_at_millis <= :endMillis
        """
    )
    fun observeFocusedSeconds(startMillis: Long, endMillis: Long): Flow<Int>

    @Insert
    suspend fun insert(entity: StudySessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: StudySessionEntity): Long

    @Query("UPDATE study_sessions SET notes = :notes, pending_post_summary = 0 WHERE id = :id")
    suspend fun completePostSummary(id: Long, notes: String)

    @Query("UPDATE study_sessions SET pending_post_summary = 0 WHERE id = :id")
    suspend fun clearPendingPostSummary(id: Long)

    @Query("UPDATE study_sessions SET notes = :notes WHERE id = :id")
    suspend fun updateNotes(id: Long, notes: String)

    @Query("DELETE FROM study_sessions WHERE id = :id")
    suspend fun deleteById(id: Long)
}
