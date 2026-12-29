package com.example.smartappscheduler.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "execution_history")
data class ExecutionHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scheduleId: Long,
    val appName: String,
    val packageName: String,
    val triggeredAt: Long = System.currentTimeMillis(),
    val outcome: String,
    val ringtonePlayed: Boolean,
    val ringtoneTitle: String,
    val eventType: String // TRIGGERED, TEST, SNOOZED, EXPIRED, OPENED, STOPPED
)
