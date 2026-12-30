package com.lockout.app.domain

import com.lockout.app.data.db.AppGroupEntity
import com.lockout.app.data.db.AppGroupMemberCrossRef
import com.lockout.app.data.db.AppRuleEntity
import com.lockout.app.data.db.DailyStatsEntity
import com.lockout.app.data.db.DailyUsageEntity
import com.lockout.app.data.db.LockOutDatabase
import com.lockout.app.data.db.OpenReasonEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DailyBarPoint(
    val epochDay: Long,
    val totalForegroundMillis: Long
)

data class StatsOverview(
    val currentStreakDays: Int,
    val todayTimeSavedMillis: Long,
    val yesterdayTotalForegroundMillis: Long,
    val weeklyTotalForegroundMillis: Long,
    val weeklyUnlocks: Int,
    val weeklyTimeSavedMillis: Long,
    val weeklyBars: List<DailyBarPoint>,
    val dailyHistory: List<DailyStatsEntity>,
    val openReasonsToday: Map<String, Int>,
    val openReasonsWeek: Map<String, Int>,
    val weeklyUsageByPkg: Map<String, Pair<Long, Int>> = emptyMap()
)

object StatsCalculator {

    /**
     * Pure helper: computes time saved (ms) for a day by comparing actual usage of limited apps
     * against their 7-day prior baseline average (only counting savings >= 0).
     */
    fun computeTimeSavedMillis(
        limitedPackages: Set<String>,
        dayUsage: Map<String, Long>,
        baselineAverageByPkg: Map<String, Long>
    ): Long {
        var saved = 0L
        for (pkg in limitedPackages) {
            val baseline = baselineAverageByPkg[pkg] ?: continue
            if (baseline <= 0L) continue
            val actual = dayUsage[pkg] ?: 0L
            if (baseline > actual) {
                saved += (baseline - actual)
            }
        }
        return saved
    }

    /**
     * Pure helper: returns true if all active app limits and group limits were stayed within on a day.
     */
    fun isDayWithinLimits(
        rules: List<AppRuleEntity>,
        groups: List<AppGroupEntity>,
        members: List<AppGroupMemberCrossRef>,
        dayUsageList: List<DailyUsageEntity>
    ): Boolean {
        val usageByPkg = dayUsageList.associateBy { it.packageName }
        for (rule in rules) {
            if (!rule.isEnabled) continue
            val u = usageByPkg[rule.packageName]
            if (rule.dailyLimitMinutes != null && u != null) {
                if (u.foregroundMillis > rule.dailyLimitMinutes * 60_000L + 5_000L) return false
            }
            if (rule.dailyOpenLimit != null && u != null) {
                if (u.openCount > rule.dailyOpenLimit) return false
            }
        }
        val membersByGroup = members.groupBy { it.groupId }
        for (grp in groups) {
            if (!grp.isEnabled) continue
            val sumMs = membersByGroup[grp.groupId].orEmpty().sumOf { usageByPkg[it.packageName]?.foregroundMillis ?: 0L }
            if (sumMs > grp.sharedDailyLimitMinutes * 60_000L + 5_000L) return false
        }
        return true
    }

    suspend fun computeOverview(db: LockOutDatabase, todayEpochDay: Long): StatsOverview =
        withContext(Dispatchers.IO) {
            val rules = db.appRuleDao().getAll()
            val groups = db.appGroupDao().getGroups()
            val members = db.appGroupDao().getAllMembers()
            val groupLimitedPkgs = groups
                .filter { it.isEnabled }
                .flatMap { grp -> members.filter { it.groupId == grp.groupId }.map { it.packageName } }
                .toSet()
            val limitedPkgs = rules
                .filter { it.isEnabled && (it.dailyLimitMinutes != null || it.packageName in groupLimitedPkgs) }
                .map { it.packageName }
                .toSet() + groupLimitedPkgs
            val hasAnyActiveLimit = limitedPkgs.isNotEmpty() || rules.any { it.isEnabled } || groups.any { it.isEnabled }

            val allUsage = db.dailyUsageDao().getSince(todayEpochDay - 14L)
            val usageByDay = allUsage.groupBy { it.epochDay }

            // Compute prior 7-day baseline average per package
            val priorUsage = allUsage.filter { it.epochDay in (todayEpochDay - 7L) until todayEpochDay }
            val baselineAvgByPkg = priorUsage.groupBy { it.packageName }.mapValues { (_, list) ->
                if (list.isEmpty()) 0L else list.sumOf { it.foregroundMillis } / list.size
            }

            // Refresh estimatedTimeSavedMillis & withinLimits for the last 7 days + today
            val existingStatsMap = db.dailyStatsDao().getSince(todayEpochDay - 29L).associateBy { it.epochDay }.toMutableMap()
            for (day in (todayEpochDay - 6L)..todayEpochDay) {
                val dayList = usageByDay[day].orEmpty()
                val dayMap = dayList.associate { it.packageName to it.foregroundMillis }
                val within = isDayWithinLimits(rules, groups, members, dayList)
                val saved = computeTimeSavedMillis(limitedPkgs, dayMap, baselineAvgByPkg)
                val existing = existingStatsMap[day]
                val updated = (existing ?: DailyStatsEntity(epochDay = day)).copy(
                    estimatedTimeSavedMillis = saved,
                    withinLimits = within
                )
                if (existing == null || existing.withinLimits != updated.withinLimits || existing.estimatedTimeSavedMillis != updated.estimatedTimeSavedMillis) {
                    db.dailyStatsDao().upsert(updated)
                    existingStatsMap[day] = updated
                }
            }

            val allStats = existingStatsMap.values.sortedByDescending { it.epochDay }
            val statsByDay = existingStatsMap

            // Compute streak backwards from today
            var streak = 0
            var cursor = todayEpochDay
            while (true) {
                val entry = statsByDay[cursor]
                if (entry != null && entry.withinLimits) {
                    // Only count past days with activity or today if user has active limits/usage
                    val hasActivity = usageByDay[cursor].orEmpty().isNotEmpty() || hasAnyActiveLimit
                    if (hasActivity) {
                        streak++
                        cursor--
                    } else {
                        break
                    }
                } else {
                    break
                }
            }

            val weekUsage = allUsage.filter { it.epochDay >= todayEpochDay - 6L }
            val weeklyBars = ((todayEpochDay - 6L)..todayEpochDay).map { day ->
                DailyBarPoint(
                    epochDay = day,
                    totalForegroundMillis = usageByDay[day].orEmpty().sumOf { it.foregroundMillis }
                )
            }

            val weekStats = allStats.filter { it.epochDay >= todayEpochDay - 6L }
            val todayStats = statsByDay[todayEpochDay]
            val yesterdayTotal = usageByDay[todayEpochDay - 1L].orEmpty().sumOf { it.foregroundMillis }

            val weekReasons = db.openReasonDao().getSince(todayEpochDay - 6L)
            val reasonsTodayMap = weekReasons
                .filter { it.epochDay == todayEpochDay }
                .associate { it.reason to it.count }
            val reasonsWeekMap = weekReasons
                .groupBy { it.reason }
                .mapValues { (_, items) -> items.sumOf { it.count } }

            val weeklyUsageByPkg = weekUsage
                .groupBy { it.packageName }
                .mapValues { (_, list) ->
                    list.sumOf { it.foregroundMillis } to list.sumOf { it.openCount }
                }

            StatsOverview(
                currentStreakDays = streak,
                todayTimeSavedMillis = todayStats?.estimatedTimeSavedMillis ?: 0L,
                yesterdayTotalForegroundMillis = yesterdayTotal,
                weeklyTotalForegroundMillis = weekUsage.sumOf { it.foregroundMillis },
                weeklyUnlocks = weekStats.sumOf { it.phoneUnlocks },
                weeklyTimeSavedMillis = weekStats.sumOf { it.estimatedTimeSavedMillis },
                weeklyBars = weeklyBars,
                dailyHistory = allStats,
                openReasonsToday = reasonsTodayMap,
                openReasonsWeek = reasonsWeekMap,
                weeklyUsageByPkg = weeklyUsageByPkg
            )
        }

    suspend fun recordOpenReason(db: LockOutDatabase, epochDay: Long, reason: String) =
        withContext(Dispatchers.IO) {
            val existing = db.openReasonDao().getOne(epochDay, reason)
            val nextCount = (existing?.count ?: 0) + 1
            db.openReasonDao().upsert(OpenReasonEntity(epochDay = epochDay, reason = reason, count = nextCount))
        }

    suspend fun getApp7DayBars(
        db: LockOutDatabase,
        packageName: String,
        todayEpochDay: Long
    ): List<DailyBarPoint> = withContext(Dispatchers.IO) {
        val rows = db.dailyUsageDao().getSince(todayEpochDay - 6L)
            .filter { it.packageName == packageName }
            .associateBy { it.epochDay }
        ((todayEpochDay - 6L)..todayEpochDay).map { day ->
            DailyBarPoint(
                epochDay = day,
                totalForegroundMillis = rows[day]?.foregroundMillis ?: 0L
            )
        }
    }
}
