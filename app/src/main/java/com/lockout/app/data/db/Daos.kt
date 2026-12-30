package com.lockout.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AppRuleDao {
    @Query("SELECT * FROM app_rules ORDER BY appLabel ASC")
    fun observeAll(): Flow<List<AppRuleEntity>>

    @Query("SELECT * FROM app_rules ORDER BY appLabel ASC")
    suspend fun getAll(): List<AppRuleEntity>

    @Query("SELECT * FROM app_rules WHERE packageName = :pkg LIMIT 1")
    suspend fun getByPackage(pkg: String): AppRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: AppRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rules: List<AppRuleEntity>)

    @Query("DELETE FROM app_rules WHERE packageName = :pkg")
    suspend fun deleteByPackage(pkg: String)

    @Query("DELETE FROM app_rules")
    suspend fun deleteAll()
}

@Dao
interface DailyUsageDao {
    @Query("SELECT * FROM daily_usage WHERE epochDay = :epochDay ORDER BY foregroundMillis DESC")
    fun observeForDay(epochDay: Long): Flow<List<DailyUsageEntity>>

    @Query("SELECT * FROM daily_usage WHERE epochDay = :epochDay ORDER BY foregroundMillis DESC")
    suspend fun getForDay(epochDay: Long): List<DailyUsageEntity>

    @Query("SELECT * FROM daily_usage WHERE epochDay >= :fromEpochDay ORDER BY epochDay DESC")
    suspend fun getSince(fromEpochDay: Long): List<DailyUsageEntity>

    @Query("SELECT * FROM daily_usage WHERE epochDay = :epochDay AND packageName = :pkg LIMIT 1")
    suspend fun getForDayAndPackage(epochDay: Long, pkg: String): DailyUsageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<DailyUsageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: DailyUsageEntity)

    @Query("DELETE FROM daily_usage WHERE epochDay = :epochDay")
    suspend fun deleteForDay(epochDay: Long)

    @Query("DELETE FROM daily_usage WHERE epochDay < :cutoffEpochDay")
    suspend fun pruneOlderThan(cutoffEpochDay: Long)
}

@Dao
interface DailyStatsDao {
    @Query("SELECT * FROM daily_stats WHERE epochDay = :epochDay LIMIT 1")
    fun observeForDay(epochDay: Long): Flow<DailyStatsEntity?>

    @Query("SELECT * FROM daily_stats WHERE epochDay = :epochDay LIMIT 1")
    suspend fun getForDay(epochDay: Long): DailyStatsEntity?

    @Query("SELECT * FROM daily_stats WHERE epochDay >= :fromEpochDay ORDER BY epochDay DESC")
    suspend fun getSince(fromEpochDay: Long): List<DailyStatsEntity>

    @Query("SELECT * FROM daily_stats ORDER BY epochDay DESC")
    fun observeAll(): Flow<List<DailyStatsEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(stats: DailyStatsEntity)

    @Query("DELETE FROM daily_stats WHERE epochDay < :cutoffEpochDay")
    suspend fun pruneOlderThan(cutoffEpochDay: Long)
}

@Dao
interface AppGroupDao {
    @Query("SELECT * FROM app_groups ORDER BY name ASC")
    fun observeGroups(): Flow<List<AppGroupEntity>>

    @Query("SELECT * FROM app_groups ORDER BY name ASC")
    suspend fun getGroups(): List<AppGroupEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGroup(group: AppGroupEntity): Long

    @Query("DELETE FROM app_groups WHERE groupId = :groupId")
    suspend fun deleteGroup(groupId: Long)

    @Query("SELECT * FROM app_group_members")
    fun observeAllMembers(): Flow<List<AppGroupMemberCrossRef>>

    @Query("SELECT * FROM app_group_members")
    suspend fun getAllMembers(): List<AppGroupMemberCrossRef>

    @Query("SELECT groupId FROM app_group_members WHERE packageName = :pkg")
    suspend fun getGroupIdsForPackage(pkg: String): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMember(ref: AppGroupMemberCrossRef)

    @Query("DELETE FROM app_group_members WHERE groupId = :groupId")
    suspend fun clearMembersForGroup(groupId: Long)

    @Query("DELETE FROM app_groups")
    suspend fun deleteAllGroups()

    @Query("DELETE FROM app_group_members")
    suspend fun deleteAllMembers()
}

@Dao
interface DailyPassDao {
    @Query("SELECT * FROM daily_passes WHERE epochDay = :epochDay AND packageName = :pkg LIMIT 1")
    suspend fun getPass(epochDay: Long, pkg: String): DailyPassEntity?

    @Query("SELECT * FROM daily_passes WHERE epochDay = :epochDay")
    suspend fun getAllForDay(epochDay: Long): List<DailyPassEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(pass: DailyPassEntity)

    @Query("DELETE FROM daily_passes WHERE epochDay < :cutoffEpochDay")
    suspend fun pruneOlderThan(cutoffEpochDay: Long)
}

@Dao
interface PendingChangeDao {
    @Query("SELECT * FROM pending_rule_changes WHERE effectiveEpochDay <= :epochDay")
    suspend fun getDueRuleChanges(epochDay: Long): List<PendingRuleChangeEntity>

    @Query("SELECT * FROM pending_rule_changes")
    fun observeRuleChanges(): Flow<List<PendingRuleChangeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRuleChange(change: PendingRuleChangeEntity)

    @Query("DELETE FROM pending_rule_changes WHERE packageName = :pkg")
    suspend fun deleteRuleChange(pkg: String)

    @Query("SELECT * FROM pending_group_changes WHERE effectiveEpochDay <= :epochDay")
    suspend fun getDueGroupChanges(epochDay: Long): List<PendingGroupChangeEntity>

    @Query("SELECT * FROM pending_group_changes")
    fun observeGroupChanges(): Flow<List<PendingGroupChangeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGroupChange(change: PendingGroupChangeEntity)

    @Query("DELETE FROM pending_group_changes WHERE groupId = :groupId")
    suspend fun deleteGroupChange(groupId: Long)

    @Query("DELETE FROM pending_rule_changes")
    suspend fun clearAllRuleChanges()

    @Query("DELETE FROM pending_group_changes")
    suspend fun clearAllGroupChanges()
}

@Dao
interface SessionStateDao {
    @Query("SELECT * FROM session_state WHERE packageName = :pkg LIMIT 1")
    suspend fun get(pkg: String): SessionStateEntity?

    @Query("SELECT * FROM session_state")
    suspend fun getAll(): List<SessionStateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: SessionStateEntity)

    @Query("DELETE FROM session_state")
    suspend fun clearAll()
}

@Dao
interface OpenReasonDao {
    @Query("SELECT * FROM open_reasons WHERE epochDay >= :fromEpochDay")
    suspend fun getSince(fromEpochDay: Long): List<OpenReasonEntity>

    @Query("SELECT * FROM open_reasons WHERE epochDay = :epochDay")
    suspend fun getForDay(epochDay: Long): List<OpenReasonEntity>

    @Query("SELECT * FROM open_reasons WHERE epochDay = :epochDay AND reason = :reason LIMIT 1")
    suspend fun getOne(epochDay: Long, reason: String): OpenReasonEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: OpenReasonEntity)

    @Query("DELETE FROM open_reasons WHERE epochDay < :cutoffEpochDay")
    suspend fun pruneOlderThan(cutoffEpochDay: Long)
}

@Dao
interface LimitHistoryDao {
    @Query("SELECT * FROM limit_history WHERE targetType = :type AND targetKey = :key ORDER BY epochDay ASC, id ASC")
    suspend fun getHistory(type: String, key: String): List<LimitHistoryEntity>

    @Query("SELECT * FROM limit_history WHERE targetType = :type AND targetKey = :key ORDER BY epochDay ASC, id ASC")
    fun observeHistory(type: String, key: String): Flow<List<LimitHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: LimitHistoryEntity)
}

@Dao
interface HourlyUsageDao {
    @Query("SELECT * FROM hourly_usage WHERE epochDay = :epochDay")
    suspend fun getForDay(epochDay: Long): List<HourlyUsageEntity>

    @Query("SELECT * FROM hourly_usage WHERE epochDay >= :fromEpochDay AND epochDay <= :toEpochDay")
    suspend fun getRange(fromEpochDay: Long, toEpochDay: Long): List<HourlyUsageEntity>

    @Query("SELECT * FROM hourly_usage WHERE epochDay >= :fromEpochDay")
    suspend fun getSince(fromEpochDay: Long): List<HourlyUsageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<HourlyUsageEntity>)

    @Query("DELETE FROM hourly_usage WHERE epochDay = :epochDay")
    suspend fun deleteForDay(epochDay: Long)

    @Query("DELETE FROM hourly_usage WHERE epochDay < :cutoffEpochDay")
    suspend fun pruneOlderThan(cutoffEpochDay: Long)
}

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM schedules ORDER BY startMinute ASC, name ASC")
    fun observeAll(): Flow<List<ScheduleEntity>>

    @Query("SELECT * FROM schedules ORDER BY startMinute ASC, name ASC")
    suspend fun getAll(): List<ScheduleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(schedule: ScheduleEntity): Long

    @Query("DELETE FROM schedules WHERE scheduleId = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface QuarantinedAppDao {
    @Query("SELECT * FROM quarantined_apps WHERE released = 0 ORDER BY installedEpochDay DESC")
    fun observeActive(): Flow<List<QuarantinedAppEntity>>

    @Query("SELECT * FROM quarantined_apps WHERE released = 0")
    suspend fun getActive(): List<QuarantinedAppEntity>

    @Query("SELECT * FROM quarantined_apps WHERE packageName = :pkg LIMIT 1")
    suspend fun get(pkg: String): QuarantinedAppEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(app: QuarantinedAppEntity)

    @Query("UPDATE quarantined_apps SET released = 1 WHERE packageName = :pkg")
    suspend fun release(pkg: String)

    @Query("UPDATE quarantined_apps SET released = 1 WHERE released = 0 AND releaseEpochDay <= :epochDay")
    suspend fun releaseDue(epochDay: Long)
}

@Dao
interface ReplacementTaskDao {
    @Query("SELECT * FROM replacement_tasks ORDER BY sortOrder ASC, taskId ASC")
    fun observeAll(): Flow<List<ReplacementTaskEntity>>

    @Query("SELECT * FROM replacement_tasks ORDER BY sortOrder ASC, taskId ASC")
    suspend fun getAll(): List<ReplacementTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: ReplacementTaskEntity): Long

    @Query("DELETE FROM replacement_tasks WHERE taskId = :id")
    suspend fun deleteById(id: Long)
}
