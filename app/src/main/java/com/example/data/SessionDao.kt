package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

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
