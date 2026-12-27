package com.lockout.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AppRuleEntity::class,
        DailyUsageEntity::class,
        DailyStatsEntity::class,
        AppGroupEntity::class,
        AppGroupMemberCrossRef::class,
        DailyPassEntity::class,
        PendingRuleChangeEntity::class,
        PendingGroupChangeEntity::class,
        SessionStateEntity::class,
        OpenReasonEntity::class,
        LimitHistoryEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class LockOutDatabase : RoomDatabase() {
    abstract fun appRuleDao(): AppRuleDao
    abstract fun dailyUsageDao(): DailyUsageDao
    abstract fun dailyStatsDao(): DailyStatsDao
    abstract fun appGroupDao(): AppGroupDao
    abstract fun dailyPassDao(): DailyPassDao
    abstract fun pendingChangeDao(): PendingChangeDao
    abstract fun sessionStateDao(): SessionStateDao
    abstract fun openReasonDao(): OpenReasonDao
    abstract fun limitHistoryDao(): LimitHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: LockOutDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pending_group_changes (
                        groupId INTEGER NOT NULL PRIMARY KEY,
                        newSharedDailyLimitMinutes INTEGER NOT NULL,
                        newIsEnabled INTEGER NOT NULL,
                        deleteGroup INTEGER NOT NULL DEFAULT 0,
                        effectiveEpochDay INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS session_state (
                        packageName TEXT NOT NULL PRIMARY KEY,
                        epochDay INTEGER NOT NULL,
                        sittingStartElapsedMs INTEGER NOT NULL DEFAULT 0,
                        accumulatedSittingMs INTEGER NOT NULL DEFAULT 0,
                        cooldownUntilElapsedMs INTEGER NOT NULL DEFAULT 0,
                        lastWarningMinutesSent INTEGER NOT NULL DEFAULT 999
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS open_reasons (
                        epochDay INTEGER NOT NULL,
                        reason TEXT NOT NULL,
                        count INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(epochDay, reason)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Non-destructive columns for Auto Reduce on app_rules
                db.execSQL("ALTER TABLE app_rules ADD COLUMN autoReduceEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE app_rules ADD COLUMN autoReduceStepMinutes INTEGER NOT NULL DEFAULT 5")
                db.execSQL("ALTER TABLE app_rules ADD COLUMN autoReduceFrequency TEXT NOT NULL DEFAULT 'WEEKLY'")
                db.execSQL("ALTER TABLE app_rules ADD COLUMN autoReduceMinMinutes INTEGER NOT NULL DEFAULT 15")
                db.execSQL("ALTER TABLE app_rules ADD COLUMN autoReduceNextEpochDay INTEGER")
                db.execSQL("ALTER TABLE app_rules ADD COLUMN autoReduceNotifiedEpochDay INTEGER")

                // Non-destructive columns for Auto Reduce on app_groups
                db.execSQL("ALTER TABLE app_groups ADD COLUMN autoReduceEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE app_groups ADD COLUMN autoReduceStepMinutes INTEGER NOT NULL DEFAULT 5")
                db.execSQL("ALTER TABLE app_groups ADD COLUMN autoReduceFrequency TEXT NOT NULL DEFAULT 'WEEKLY'")
                db.execSQL("ALTER TABLE app_groups ADD COLUMN autoReduceMinMinutes INTEGER NOT NULL DEFAULT 15")
                db.execSQL("ALTER TABLE app_groups ADD COLUMN autoReduceNextEpochDay INTEGER")
                db.execSQL("ALTER TABLE app_groups ADD COLUMN autoReduceNotifiedEpochDay INTEGER")

                // History table for Auto Reduce & manual limit graphs
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS limit_history (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        targetType TEXT NOT NULL,
                        targetKey TEXT NOT NULL,
                        epochDay INTEGER NOT NULL,
                        limitMinutes INTEGER NOT NULL,
                        source TEXT NOT NULL DEFAULT 'AUTO_REDUCE'
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): LockOutDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LockOutDatabase::class.java,
                    "lockout.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
