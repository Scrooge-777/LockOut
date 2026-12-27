package com.lockout.app.service

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lockout.app.LockOutApp
import com.lockout.app.domain.NotificationHelper
import com.lockout.app.domain.StatsCalculator
import java.util.concurrent.TimeUnit

class SummaryReportWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? LockOutApp ?: return Result.success()
        val epochDay = app.clockGuard.currentEpochDay()
        val overview = StatsCalculator.computeOverview(app.database, epochDay)

        val streakLabel = if (overview.currentStreakDays == 1) "1 day" else "${overview.currentStreakDays} days"

        if (app.prefs.lastDailyReportEpochDay != epochDay) {
            val todayUsage = app.database.dailyUsageDao().getForDay(epochDay)
            val totalMin = todayUsage.sumOf { it.foregroundMillis } / 60_000L
            NotificationHelper.showSummaryReport(
                applicationContext,
                title = "LockOut Daily Report",
                body = "Screen time today: ${totalMin}m · Streak: $streakLabel",
                id = 2001
            )
            app.prefs.lastDailyReportEpochDay = epochDay
        }

        if (epochDay - app.prefs.lastWeeklyReportEpochDay >= 7L) {
            val weekMin = overview.weeklyTotalForegroundMillis / 60_000L
            NotificationHelper.showSummaryReport(
                applicationContext,
                title = "LockOut Weekly Report",
                body = "7-day screen time: ${weekMin}m · Unlocks: ${overview.weeklyUnlocks} · Streak: $streakLabel",
                id = 2002
            )
            app.prefs.lastWeeklyReportEpochDay = epochDay
        }

        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<SummaryReportWorker>(12, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "lockout_summary_reports",
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }
    }
}
