package com.lockout.app.domain

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import com.lockout.app.data.db.DailyStatsEntity
import com.lockout.app.data.db.DailyUsageEntity
import com.lockout.app.data.db.LockOutDatabase
import com.lockout.app.data.prefs.AppPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

data class AppUsageSnapshot(
    val packageName: String,
    val appLabel: String,
    val foregroundMillis: Long,
    val openCount: Int,
    val isNeverLock: Boolean
)

data class TodayUsageSummary(
    val epochDay: Long,
    val totalForegroundMillis: Long,
    val phoneUnlocks: Int,
    val currentForegroundPackage: String?,
    val apps: List<AppUsageSnapshot>
)

/**
 * Computes strictly on-screen foreground time from UsageEvents:
 * - Starts a session on ACTIVITY_RESUMED (or MOVE_TO_FOREGROUND on older APIs)
 * - Stops a session on ACTIVITY_PAUSED / ACTIVITY_STOPPED / SCREEN_NON_INTERACTIVE / DEVICE_SHUTDOWN
 * - Ignores background audio/playback when screen is off or app is not in foreground.
 */
class UsageTracker(
    private val context: Context,
    private val db: LockOutDatabase,
    private val prefs: AppPrefs,
    private val clockGuard: ClockTamperGuard
) {
    private val usageStatsManager =
        context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    private val powerManager =
        context.getSystemService(Context.POWER_SERVICE) as PowerManager

    suspend fun refreshTodayUsage(): TodayUsageSummary = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        val epochDay = clockGuard.currentEpochDay(zoneId = zone)
        val today = LocalDate.ofEpochDay(epochDay)
        val startOfDayMs = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val nowMs = System.currentTimeMillis()

        // Prune history older than 30 days once per day
        if (prefs.lastPruneEpochDay != epochDay) {
            val cutoff = epochDay - 30L
            db.dailyUsageDao().pruneOlderThan(cutoff)
            db.dailyStatsDao().pruneOlderThan(cutoff)
            db.dailyPassDao().pruneOlderThan(cutoff)
            prefs.lastPruneEpochDay = epochDay
        }

        if (!PermissionChecker.hasUsageStatsPermission(context)) {
            return@withContext TodayUsageSummary(
                epochDay = epochDay,
                totalForegroundMillis = 0L,
                phoneUnlocks = db.dailyStatsDao().getForDay(epochDay)?.phoneUnlocks ?: 0,
                currentForegroundPackage = null,
                apps = emptyList()
            )
        }

        val events = usageStatsManager.queryEvents(startOfDayMs, nowMs)
        val event = UsageEvents.Event()

        val activeStarts = mutableMapOf<String, Long>()
        val totals = mutableMapOf<String, Long>()
        val opens = mutableMapOf<String, Int>()
        var lastForegroundPkg: String? = null
        var screenInteractive = powerManager.isInteractive

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            val ts = event.timeStamp

            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    activeStarts[pkg] = ts
                    opens[pkg] = (opens[pkg] ?: 0) + 1
                    lastForegroundPkg = pkg
                }

                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> {
                    val start = activeStarts.remove(pkg)
                    if (start != null && ts > start) {
                        totals[pkg] = (totals[pkg] ?: 0L) + (ts - start)
                    }
                    if (lastForegroundPkg == pkg) {
                        lastForegroundPkg = null
                    }
                }

                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.DEVICE_SHUTDOWN -> {
                    screenInteractive = false
                    // Close all active foreground sessions immediately when screen turns off
                    for ((activePkg, start) in activeStarts) {
                        if (ts > start) {
                            totals[activePkg] = (totals[activePkg] ?: 0L) + (ts - start)
                        }
                    }
                    activeStarts.clear()
                    lastForegroundPkg = null
                }

                UsageEvents.Event.SCREEN_INTERACTIVE -> {
                    screenInteractive = true
                }
            }
        }

        // Add still-active foreground session only if screen is currently on
        if (screenInteractive) {
            for ((activePkg, start) in activeStarts) {
                if (nowMs > start) {
                    totals[activePkg] = (totals[activePkg] ?: 0L) + (nowMs - start)
                }
            }
        }

        val pm = context.packageManager
        val entities = totals.entries
            .filter { it.value > 0L }
            .map { (pkg, ms) ->
                DailyUsageEntity(
                    epochDay = epochDay,
                    packageName = pkg,
                    foregroundMillis = ms,
                    openCount = opens[pkg] ?: 0,
                    lastUpdatedEpochMs = nowMs
                )
            }
        db.dailyUsageDao().upsertAll(entities)

        val stats = db.dailyStatsDao().getForDay(epochDay)
            ?: DailyStatsEntity(epochDay = epochDay).also { db.dailyStatsDao().upsert(it) }

        val snapshots = entities
            .sortedByDescending { it.foregroundMillis }
            .map { item ->
                AppUsageSnapshot(
                    packageName = item.packageName,
                    appLabel = resolveAppLabel(pm, item.packageName),
                    foregroundMillis = item.foregroundMillis,
                    openCount = item.openCount,
                    isNeverLock = NeverLockAllowlist.isNeverLock(context, item.packageName)
                )
            }

        TodayUsageSummary(
            epochDay = epochDay,
            totalForegroundMillis = snapshots.sumOf { it.foregroundMillis },
            phoneUnlocks = stats.phoneUnlocks,
            currentForegroundPackage = if (screenInteractive) lastForegroundPkg else null,
            apps = snapshots
        )
    }

    suspend fun incrementPhoneUnlock() = withContext(Dispatchers.IO) {
        val epochDay = clockGuard.currentEpochDay()
        val current = db.dailyStatsDao().getForDay(epochDay) ?: DailyStatsEntity(epochDay = epochDay)
        db.dailyStatsDao().upsert(current.copy(phoneUnlocks = current.phoneUnlocks + 1))
    }

    private fun resolveAppLabel(pm: PackageManager, packageName: String): String {
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)
    }
}
