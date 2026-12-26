package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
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
