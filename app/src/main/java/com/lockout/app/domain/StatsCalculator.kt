package com.lockout.app.domain

import com.lockout.app.data.db.DailyStatsEntity
import com.lockout.app.data.db.LockOutDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class StatsOverview(
    val currentStreakDays: Int,
    val todayTimeSavedMillis: Long,
    val weeklyTotalForegroundMillis: Long,
    val weeklyUnlocks: Int,
    val weeklyTimeSavedMillis: Long,
    val dailyHistory: List<DailyStatsEntity>
)

object StatsCalculator {
    suspend fun computeOverview(db: LockOutDatabase, todayEpochDay: Long): StatsOverview =
        withContext(Dispatchers.IO) {
            val allStats = db.dailyStatsDao().getSince(todayEpochDay - 29L)
            val statsByDay = allStats.associateBy { it.epochDay }

            // Compute streak backwards from today (or yesterday if today not finished)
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
            val weekStats = allStats.filter { it.epochDay >= todayEpochDay - 6L }
            val todayStats = statsByDay[todayEpochDay]

            StatsOverview(
                currentStreakDays = streak,
                todayTimeSavedMillis = todayStats?.estimatedTimeSavedMillis ?: 0L,
                weeklyTotalForegroundMillis = weekUsage.sumOf { it.foregroundMillis },
                weeklyUnlocks = weekStats.sumOf { it.phoneUnlocks },
                weeklyTimeSavedMillis = weekStats.sumOf { it.estimatedTimeSavedMillis },
                dailyHistory = allStats
            )
        }
}
