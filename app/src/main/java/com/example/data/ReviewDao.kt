package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.domain.ReviewStatus
import kotlinx.coroutines.flow.Flow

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
