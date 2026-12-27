package com.lockout.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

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
        OpenReasonEntity::class
    ],
    version = 3,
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

    companion object {
        @Volatile
        private var INSTANCE: LockOutDatabase? = null

        fun getInstance(context: Context): LockOutDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LockOutDatabase::class.java,
                    "lockout.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
