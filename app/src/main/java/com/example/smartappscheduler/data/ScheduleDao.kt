package com.example.smartappscheduler.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM app_schedules ORDER BY enabled DESC, hour ASC, minute ASC")
    fun observeAll(): Flow<List<ScheduleEntity>>

    @Query("SELECT * FROM app_schedules WHERE enabled = 1")
    suspend fun getEnabled(): List<ScheduleEntity>

    @Query("SELECT * FROM app_schedules WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ScheduleEntity?

    @Insert
    suspend fun insert(schedule: ScheduleEntity): Long

    @Update
    suspend fun update(schedule: ScheduleEntity)

    @Query("DELETE FROM app_schedules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query(
        "UPDATE app_schedules SET lastTriggeredAt = :time, lastOutcome = :outcome, nextTriggerAt = :nextTriggerAt, enabled = :enabled WHERE id = :id"
    )
    suspend fun updateAfterTrigger(
        id: Long,
        time: Long,
        outcome: String,
        nextTriggerAt: Long?,
        enabled: Boolean
    )

    @Query("UPDATE app_schedules SET nextTriggerAt = :nextTriggerAt WHERE id = :id")
    suspend fun updateNextTrigger(id: Long, nextTriggerAt: Long?)

    // History queries
    @Query("SELECT * FROM execution_history ORDER BY triggeredAt DESC LIMIT 100")
    fun observeHistory(): Flow<List<ExecutionHistoryEntity>>

    @Insert
    suspend fun insertHistory(entry: ExecutionHistoryEntity): Long

    @Query("DELETE FROM execution_history")
    suspend fun clearHistory()
}
