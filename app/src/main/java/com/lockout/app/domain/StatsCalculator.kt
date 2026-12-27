package com.lockout.app.domain

import com.lockout.app.data.db.DailyStatsEntity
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
    val openReasonsWeek: Map<String, Int>
)

object StatsCalculator {
    suspend fun computeOverview(db: LockOutDatabase, todayEpochDay: Long): StatsOverview =
        withContext(Dispatchers.IO) {
            val allStats = db.dailyStatsDao().getSince(todayEpochDay - 29L)
            val statsByDay = allStats.associateBy { it.epochDay }

            var streak = 0
            var cursor = todayEpochDay
            while (true) {
                val entry = statsByDay[cursor]
                if (entry != null && entry.withinLimits) {
                    streak++
                    cursor--
                } else if (cursor == todayEpochDay && entry == null) {
                    cursor--
                } else {
                    break
                }
            }

            val weekUsage = db.dailyUsageDao().getSince(todayEpochDay - 6L)
            val usageByDay = weekUsage.groupBy { it.epochDay }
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
                openReasonsWeek = reasonsWeekMap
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
