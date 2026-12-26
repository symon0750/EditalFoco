package com.example.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.domain.ReviewStatus
import com.example.domain.SessionMode
import com.example.domain.SessionSourceType
import com.example.domain.SessionStatus
import com.example.domain.TopicStatus
import kotlinx.coroutines.flow.Flow

data class SubjectWithStatsRow(
    val id: Long,
    val name: String,
    @ColumnInfo(name = "color_token") val colorToken: String,
    @ColumnInfo(name = "is_archived") val isArchived: Boolean,
    @ColumnInfo(name = "topic_count") val topicCount: Int,
    @ColumnInfo(name = "studied_topic_count") val studiedTopicCount: Int,
)

data class CycleItemRow(
    val id: Long,
    @ColumnInfo(name = "cycle_id") val cycleId: Long,
    @ColumnInfo(name = "subject_id") val subjectId: Long,
    @ColumnInfo(name = "target_minutes") val targetMinutes: Int,
    @ColumnInfo(name = "accumulated_minutes") val accumulatedMinutes: Int,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "subject_name") val subjectName: String,
    @ColumnInfo(name = "subject_color_token") val subjectColorToken: String,
)

data class ScheduleBlockRow(
    val id: Long,
    @ColumnInfo(name = "schedule_id") val scheduleId: Long,
    @ColumnInfo(name = "day_of_week") val dayOfWeek: Int,
    @ColumnInfo(name = "subject_id") val subjectId: Long,
    @ColumnInfo(name = "target_minutes") val targetMinutes: Int,
    @ColumnInfo(name = "start_time_minutes") val startTimeMinutes: Int?,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "topic_id") val topicId: Long?,
    @ColumnInfo(name = "subject_name") val subjectName: String,
    @ColumnInfo(name = "subject_color_token") val subjectColorToken: String,
)

data class ReviewTaskRow(
    val id: Long,
    @ColumnInfo(name = "topic_id") val topicId: Long,
    @ColumnInfo(name = "subject_id") val subjectId: Long,
    @ColumnInfo(name = "due_date_epoch_day") val dueDateEpochDay: Long,
    @ColumnInfo(name = "stage_index") val stageIndex: Int,
    @ColumnInfo(name = "interval_days") val intervalDays: Int,
    val status: ReviewStatus,
    val rationale: String,
    @ColumnInfo(name = "completed_at_millis") val completedAtMillis: Long?,
    @ColumnInfo(name = "source_session_id") val sourceSessionId: Long?,
    @ColumnInfo(name = "topic_title") val topicTitle: String,
    @ColumnInfo(name = "subject_name") val subjectName: String,
    @ColumnInfo(name = "subject_color_token") val subjectColorToken: String,
)

data class TopicReviewSummaryRow(
    @ColumnInfo(name = "topic_id") val topicId: Long,
    @ColumnInfo(name = "subject_id") val subjectId: Long,
    @ColumnInfo(name = "subject_name") val subjectName: String,
    @ColumnInfo(name = "subject_color_token") val subjectColorToken: String,
    @ColumnInfo(name = "topic_title") val topicTitle: String,
    @ColumnInfo(name = "review_intervals_csv") val reviewIntervalsCsv: String,
    @ColumnInfo(name = "next_pending_due_day") val nextPendingDueDay: Long?,
    @ColumnInfo(name = "has_overdue") val hasOverdue: Boolean,
    @ColumnInfo(name = "has_today") val hasToday: Boolean,
    @ColumnInfo(name = "completed_count") val completedCount: Int,
)

data class StudySessionRow(
    val id: Long,
    @ColumnInfo(name = "subject_id") val subjectId: Long?,
    @ColumnInfo(name = "topic_id") val topicId: Long?,
    @ColumnInfo(name = "activity_type_id") val activityTypeId: Long?,
    @ColumnInfo(name = "source_type") val sourceType: SessionSourceType,
    @ColumnInfo(name = "cycle_item_id") val cycleItemId: Long?,
    @ColumnInfo(name = "schedule_block_id") val scheduleBlockId: Long?,
    @ColumnInfo(name = "review_task_id") val reviewTaskId: Long?,
    val mode: SessionMode,
    val status: SessionStatus,
    @ColumnInfo(name = "started_at_millis") val startedAtMillis: Long,
    @ColumnInfo(name = "ended_at_millis") val endedAtMillis: Long,
    @ColumnInfo(name = "duration_seconds") val durationSeconds: Int,
    @ColumnInfo(name = "pomodoro_count") val pomodoroCount: Int,
    val notes: String,
    @ColumnInfo(name = "session_uid") val sessionUid: String?,
    @ColumnInfo(name = "pending_post_summary") val pendingPostSummary: Boolean,
    @ColumnInfo(name = "subject_name") val subjectName: String?,
    @ColumnInfo(name = "topic_title") val topicTitle: String?,
    @ColumnInfo(name = "activity_type_name") val activityTypeName: String?,
)

data class SubjectMetricRow(
    @ColumnInfo(name = "subject_id") val subjectId: Long?,
    @ColumnInfo(name = "subject_name") val subjectName: String?,
    @ColumnInfo(name = "color_token") val colorToken: String?,
    @ColumnInfo(name = "total_seconds") val totalSeconds: Int,
    val pomodoros: Int,
)

data class SessionTimestampRow(
    val id: Long,
    @ColumnInfo(name = "started_at_millis") val startedAtMillis: Long,
)

@Dao
interface SubjectDao {
    @Query(
        """
        SELECT s.id, s.name, s.color_token, s.is_archived,
               (SELECT COUNT(*) FROM topics t WHERE t.subject_id = s.id AND t.is_archived = 0) AS topic_count,
               (SELECT COUNT(*) FROM topics t WHERE t.subject_id = s.id AND t.is_archived = 0 AND t.status IN ('STUDIED', 'MASTERED')) AS studied_topic_count
        FROM subjects s
        WHERE (:includeArchived = 1 OR s.is_archived = 0)
        ORDER BY s.is_archived ASC, s.name ASC
        """
    )
    fun observeSubjectsWithStats(includeArchived: Boolean): Flow<List<SubjectWithStatsRow>>

    @Query("SELECT 1 FROM subjects LIMIT 1")
    fun observeChanged(): Flow<Int?>

    @Query("SELECT * FROM subjects WHERE id = :id LIMIT 1")
    suspend fun getByIdSync(id: Long): SubjectEntity?

    @Query("SELECT COUNT(*) FROM subjects WHERE name_key = :nameKey AND is_archived = 0 AND id != :excludeId")
    suspend fun countActiveByNameKey(nameKey: String, excludeId: Long): Int

    @Insert
    suspend fun insert(entity: SubjectEntity): Long

    @Update
    suspend fun update(entity: SubjectEntity)

    @Query("UPDATE subjects SET is_archived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean)

    @Query("SELECT COUNT(*) FROM cycle_items WHERE subject_id = :id")
    suspend fun countCycleReferences(id: Long): Int

    @Query("SELECT COUNT(*) FROM schedule_blocks WHERE subject_id = :id")
    suspend fun countScheduleReferences(id: Long): Int

    @Query("DELETE FROM subjects WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface TopicDao {
    @Query("SELECT * FROM topics WHERE subject_id = :subjectId AND is_archived = 0 ORDER BY sort_order ASC, id ASC")
    fun observeBySubject(subjectId: Long): Flow<List<TopicEntity>>

    @Query("SELECT * FROM topics WHERE is_archived = 0 ORDER BY title ASC")
    fun observeAll(): Flow<List<TopicEntity>>

    @Query("SELECT * FROM topics WHERE id = :id LIMIT 1")
    suspend fun getByIdSync(id: Long): TopicEntity?

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM topics WHERE subject_id = :subjectId")
    suspend fun nextSortOrder(subjectId: Long): Int

    @Insert
    suspend fun insert(entity: TopicEntity): Long

    @Update
    suspend fun update(entity: TopicEntity)

    @Query("UPDATE topics SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: TopicStatus)

    @Query("UPDATE topics SET review_intervals_csv = :intervalsCsv WHERE id = :id")
    suspend fun updateReviewIntervals(id: Long, intervalsCsv: String)

    @Query("UPDATE topics SET review_intervals_csv = :effectiveCsv WHERE review_intervals_csv = ''")
    suspend fun backfillEmptyReviewIntervals(effectiveCsv: String): Int

    @Query("UPDATE topics SET last_studied_at_millis = :millis, status = CASE WHEN status = 'NOT_STARTED' THEN 'IN_PROGRESS' ELSE status END WHERE id = :id")
    suspend fun markStudiedNow(id: Long, millis: Long)

    @Query("DELETE FROM topics WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ActivityTypeDao {
    @Query("SELECT * FROM activity_types WHERE (:onlyActive = 0 OR is_active = 1) ORDER BY is_default DESC, name ASC")
    fun observeAll(onlyActive: Boolean): Flow<List<ActivityTypeEntity>>

    @Query("SELECT COUNT(*) FROM activity_types WHERE name_key = :nameKey AND id != :excludeId")
    suspend fun countByNameKey(nameKey: String, excludeId: Long): Int

    @Query("SELECT * FROM activity_types WHERE id = :id LIMIT 1")
    suspend fun getByIdSync(id: Long): ActivityTypeEntity?

    @Query("SELECT COUNT(*) FROM activity_types WHERE is_active = 1 AND id != :excludeId")
    suspend fun countActiveExcluding(excludeId: Long): Int

    @Query("SELECT COUNT(*) FROM study_sessions WHERE activity_type_id = :id")
    suspend fun countSessionReferences(id: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: ActivityTypeEntity): Long

    @Insert
    suspend fun insert(entity: ActivityTypeEntity): Long

    @Update
    suspend fun update(entity: ActivityTypeEntity)

    @Query("UPDATE activity_types SET name = :name, name_key = :nameKey WHERE id = :id")
    suspend fun rename(id: Long, name: String, nameKey: String)

    @Query("UPDATE activity_types SET is_active = :active WHERE id = :id")
    suspend fun setActive(id: Long, active: Boolean)

    @Query("DELETE FROM activity_types WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface BlockRuleDao {
    @Query("SELECT * FROM block_rules ORDER BY target_type ASC, display_label ASC")
    fun observeAll(): Flow<List<BlockRuleEntity>>

    @Query("SELECT * FROM block_rules WHERE is_enabled = 1 ORDER BY target_type ASC, display_label ASC")
    suspend fun getEnabledSync(): List<BlockRuleEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: BlockRuleEntity): Long

    @Query("UPDATE block_rules SET is_enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM block_rules WHERE id = :id")
    suspend fun deleteById(id: Long)
}
