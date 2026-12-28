package com.example.smartappscheduler.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM app_schedules ORDER BY hour, minute")
    fun observeAll(): Flow<List<ScheduleEntity>>

    @Query("SELECT * FROM app_schedules WHERE enabled = 1")
    suspend fun getEnabled(): List<ScheduleEntity>

    @Insert
    suspend fun insert(schedule: ScheduleEntity): Long

    @Update
    suspend fun update(schedule: ScheduleEntity)

    @Query("DELETE FROM app_schedules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE app_schedules SET lastTriggeredAt = :time, lastOutcome = :outcome WHERE id = :id")
    suspend fun recordOutcome(id: Long, time: Long, outcome: String)
}
