package com.example.smartappscheduler.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ScheduleEntity::class, ExecutionHistoryEntity::class],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun scheduleDao(): ScheduleDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE app_schedules ADD COLUMN daysOfWeekMask INTEGER NOT NULL DEFAULT 127")
                db.execSQL("ALTER TABLE app_schedules ADD COLUMN startDateEpochDay INTEGER")
                db.execSQL("ALTER TABLE app_schedules ADD COLUMN endDateEpochDay INTEGER")
                db.execSQL("ALTER TABLE app_schedules ADD COLUMN ringtoneUri TEXT")
                db.execSQL("ALTER TABLE app_schedules ADD COLUMN ringtoneTitle TEXT NOT NULL DEFAULT 'Default alarm tone'")
                db.execSQL("ALTER TABLE app_schedules ADD COLUMN playRingtone INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE app_schedules ADD COLUMN vibrate INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE app_schedules ADD COLUMN ringDurationSeconds INTEGER NOT NULL DEFAULT 30")
                db.execSQL("ALTER TABLE app_schedules ADD COLUMN nextTriggerAt INTEGER")
                db.execSQL("ALTER TABLE app_schedules ADD COLUMN note TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS execution_history (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        scheduleId INTEGER NOT NULL,
                        appName TEXT NOT NULL,
                        packageName TEXT NOT NULL,
                        triggeredAt INTEGER NOT NULL,
                        outcome TEXT NOT NULL,
                        ringtonePlayed INTEGER NOT NULL,
                        ringtoneTitle TEXT NOT NULL,
                        eventType TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE app_schedules ADD COLUMN autoLaunch INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE app_schedules ADD COLUMN autoCloseSeconds INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun get(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "smart_scheduler.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
