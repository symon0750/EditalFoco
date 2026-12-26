package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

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
