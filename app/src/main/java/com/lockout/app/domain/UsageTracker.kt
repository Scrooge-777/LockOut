package com.lockout.app.domain

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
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
 * - Starts a session on ACTIVITY_RESUMED
 * - Stops a session on ACTIVITY_PAUSED / ACTIVITY_STOPPED / SCREEN_NON_INTERACTIVE / DEVICE_SHUTDOWN
 * - Counts one open only when an app comes to the foreground from a different app (or after screen off)
 * - Counts phone unlocks via KEYGUARD_HIDDEN events (plus live USER_PRESENT receiver)
 * - Excludes LockOut and the Home launcher (e.g., One UI Home) from stats and totals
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
            db.openReasonDao().pruneOlderThan(cutoff)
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

        val excludedPackages = resolveExcludedPackages()
        val events = usageStatsManager.queryEvents(startOfDayMs, nowMs)
        val event = UsageEvents.Event()

        val activeStarts = mutableMapOf<String, Long>()
        val totals = mutableMapOf<String, Long>()
        val opens = mutableMapOf<String, Int>()
        var lastForegroundPkg: String? = null
        var lastNonTransientPkgForOpens: String? = null
        var screenInteractive = powerManager.isInteractive
        var keyguardUnlocks = 0

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            val ts = event.timeStamp

            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (pkg !in excludedPackages) {
                        activeStarts[pkg] = ts
                        if (pkg != "com.android.systemui" && pkg != lastNonTransientPkgForOpens) {
                            opens[pkg] = (opens[pkg] ?: 0) + 1
                            lastNonTransientPkgForOpens = pkg
                        }
                    } else if (pkg != "com.android.systemui") {
                        // Returning to launcher resets the previous app so reopening the same app later counts as an open
                        lastNonTransientPkgForOpens = null
                    }
                    lastForegroundPkg = pkg
                }

                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> {
                    val start = activeStarts.remove(pkg)
                    if (start != null && ts > start && pkg !in excludedPackages) {
                        totals[pkg] = (totals[pkg] ?: 0L) + (ts - start)
                    }
                    if (lastForegroundPkg == pkg) {
                        lastForegroundPkg = null
                    }
                }

                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.DEVICE_SHUTDOWN -> {
                    screenInteractive = false
                    for ((activePkg, start) in activeStarts) {
                        if (ts > start && activePkg !in excludedPackages) {
                            totals[activePkg] = (totals[activePkg] ?: 0L) + (ts - start)
                        }
                    }
                    activeStarts.clear()
                    lastForegroundPkg = null
                    lastNonTransientPkgForOpens = null
                }

                UsageEvents.Event.SCREEN_INTERACTIVE -> {
                    screenInteractive = true
                }

                UsageEvents.Event.KEYGUARD_HIDDEN -> {
                    keyguardUnlocks++
                }
            }
        }

        if (screenInteractive) {
            for ((activePkg, start) in activeStarts) {
                if (nowMs > start && activePkg !in excludedPackages) {
                    totals[activePkg] = (totals[activePkg] ?: 0L) + (nowMs - start)
                }
            }
        }

        val pm = context.packageManager
        val entities = totals.entries
            .filter { it.key !in excludedPackages && it.value > 0L }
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

        val existingStats = db.dailyStatsDao().getForDay(epochDay) ?: DailyStatsEntity(epochDay = epochDay)
        val mergedUnlocks = maxOf(existingStats.phoneUnlocks, keyguardUnlocks)
        if (mergedUnlocks != existingStats.phoneUnlocks || db.dailyStatsDao().getForDay(epochDay) == null) {
            db.dailyStatsDao().upsert(existingStats.copy(phoneUnlocks = mergedUnlocks))
        }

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
            phoneUnlocks = mergedUnlocks,
            currentForegroundPackage = if (screenInteractive) lastForegroundPkg else null,
            apps = snapshots
        )
    }

    suspend fun getHourlyUsageToday(): List<Long> = withContext(Dispatchers.IO) {
        val buckets = LongArray(24)
        if (!PermissionChecker.hasUsageStatsPermission(context)) {
            return@withContext buckets.toList()
        }
        val zone = ZoneId.systemDefault()
        val epochDay = clockGuard.currentEpochDay(zoneId = zone)
        val today = LocalDate.ofEpochDay(epochDay)
        val startOfDayMs = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val nowMs = System.currentTimeMillis()
        val excluded = resolveExcludedPackages()

        val events = usageStatsManager.queryEvents(startOfDayMs, nowMs)
        val event = UsageEvents.Event()
        val activeStarts = mutableMapOf<String, Long>()
        var screenInteractive = powerManager.isInteractive

        fun addInterval(startMs: Long, endMs: Long) {
            if (endMs <= startMs) return
            var cursor = startMs
            while (cursor < endMs) {
                val zdt = java.time.Instant.ofEpochMilli(cursor).atZone(zone)
                val hour = zdt.hour.coerceIn(0, 23)
                val nextHourMs = zdt.truncatedTo(java.time.temporal.ChronoUnit.HOURS)
                    .plusHours(1).toInstant().toEpochMilli()
                val segEnd = minOf(endMs, nextHourMs)
                buckets[hour] += (segEnd - cursor).coerceAtLeast(0L)
                cursor = segEnd
            }
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            val ts = event.timeStamp
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (pkg !in excluded) activeStarts[pkg] = ts
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> {
                    val s = activeStarts.remove(pkg)
                    if (s != null && pkg !in excluded) addInterval(s, ts)
                }
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.DEVICE_SHUTDOWN -> {
                    screenInteractive = false
                    for ((p, s) in activeStarts) {
                        if (p !in excluded) addInterval(s, ts)
                    }
                    activeStarts.clear()
                }
                UsageEvents.Event.SCREEN_INTERACTIVE -> {
                    screenInteractive = true
                }
            }
        }
        if (screenInteractive) {
            for ((p, s) in activeStarts) {
                if (p !in excluded) addInterval(s, nowMs)
            }
        }
        buckets.toList()
    }

    suspend fun incrementPhoneUnlock() = withContext(Dispatchers.IO) {
        val epochDay = clockGuard.currentEpochDay()
        val current = db.dailyStatsDao().getForDay(epochDay) ?: DailyStatsEntity(epochDay = epochDay)
        db.dailyStatsDao().upsert(current.copy(phoneUnlocks = current.phoneUnlocks + 1))
    }

    private fun resolveExcludedPackages(): Set<String> {
        val set = mutableSetOf(
            context.packageName,
            "com.lockout.app",
            "com.lockout.app.debug",
            "com.sec.android.app.launcher",
            "com.android.launcher3",
            "com.google.android.apps.nexuslauncher",
            "com.android.systemui"
        )
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val homeResolve = context.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        homeResolve?.activityInfo?.packageName?.let { set.add(it) }
        return set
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
