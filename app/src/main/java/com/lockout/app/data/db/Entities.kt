package com.lockout.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "app_rules")
data class AppRuleEntity(
    @PrimaryKey val packageName: String,
    val appLabel: String,
    val dailyLimitMinutes: Int? = null,
    val dailyOpenLimit: Int? = null,
    val sessionLimitMinutes: Int? = null,
    val sessionCooldownMinutes: Int? = null,
    val bedtimeEnabled: Boolean = false,
    val blockedDomainsCsv: String = "",
    val isEnabled: Boolean = true,
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
    // Phase 2: Auto Reduce
    val autoReduceEnabled: Boolean = false,
    val autoReduceStepMinutes: Int = 5,
    val autoReduceFrequency: String = "WEEKLY",
    val autoReduceMinMinutes: Int = 15,
    val autoReduceNextEpochDay: Long? = null,
    val autoReduceNotifiedEpochDay: Long? = null
)

@Entity(
    tableName = "daily_usage",
    primaryKeys = ["epochDay", "packageName"]
)
data class DailyUsageEntity(
    val epochDay: Long,
    val packageName: String,
    val foregroundMillis: Long = 0L,
    val openCount: Int = 0,
    val lastUpdatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "daily_stats")
data class DailyStatsEntity(
    @PrimaryKey val epochDay: Long,
    val phoneUnlocks: Int = 0,
    val estimatedTimeSavedMillis: Long = 0L,
    val withinLimits: Boolean = true
)

@Entity(tableName = "app_groups")
data class AppGroupEntity(
    @PrimaryKey(autoGenerate = true) val groupId: Long = 0L,
    val name: String,
    val sharedDailyLimitMinutes: Int,
    val isEnabled: Boolean = true,
    // Phase 2: Auto Reduce
    val autoReduceEnabled: Boolean = false,
    val autoReduceStepMinutes: Int = 5,
    val autoReduceFrequency: String = "WEEKLY",
    val autoReduceMinMinutes: Int = 15,
    val autoReduceNextEpochDay: Long? = null,
    val autoReduceNotifiedEpochDay: Long? = null
)

@Entity(
    tableName = "app_group_members",
    primaryKeys = ["groupId", "packageName"]
)
data class AppGroupMemberCrossRef(
    val groupId: Long,
    val packageName: String
)

@Entity(
    tableName = "daily_passes",
    primaryKeys = ["epochDay", "packageName"]
)
data class DailyPassEntity(
    val epochDay: Long,
    val packageName: String,
    val grantedAtElapsedMs: Long,
    val expiresAtElapsedMs: Long
)

@Entity(tableName = "pending_rule_changes")
data class PendingRuleChangeEntity(
    @PrimaryKey val packageName: String,
    val newDailyLimitMinutes: Int?,
    val newDailyOpenLimit: Int?,
    val newSessionLimitMinutes: Int?,
    val newSessionCooldownMinutes: Int?,
    val newBedtimeEnabled: Boolean,
    val newIsEnabled: Boolean,
    val effectiveEpochDay: Long
)

@Entity(tableName = "pending_group_changes")
data class PendingGroupChangeEntity(
    @PrimaryKey val groupId: Long,
    val newSharedDailyLimitMinutes: Int,
    val newIsEnabled: Boolean,
    val deleteGroup: Boolean = false,
    val effectiveEpochDay: Long
)

@Entity(tableName = "session_state")
data class SessionStateEntity(
    @PrimaryKey val packageName: String,
    val epochDay: Long,
    val sittingStartElapsedMs: Long = 0L,
    val accumulatedSittingMs: Long = 0L,
    val cooldownUntilElapsedMs: Long = 0L,
    val lastWarningMinutesSent: Int = 999
)

@Entity(
    tableName = "open_reasons",
    primaryKeys = ["epochDay", "reason"]
)
data class OpenReasonEntity(
    val epochDay: Long,
    val reason: String, // Bored, Reply, Work, Other
    val count: Int = 0
)

@Entity(tableName = "limit_history")
data class LimitHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val targetType: String, // "APP" or "GROUP"
    val targetKey: String,  // packageName or groupId.toString()
    val epochDay: Long,
    val limitMinutes: Int,
    val source: String = "AUTO_REDUCE" // "MANUAL" or "AUTO_REDUCE"
)
