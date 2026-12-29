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
import com.lockout.app.data.db.HourlyUsageEntity
import com.lockout.app.data.db.LockOutDatabase
import com.lockout.app.data.prefs.AppPrefs
import android.os.SystemClock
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
    val apps: List<AppUsageSnapshot>,
    val dataUnavailable: Boolean = false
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
    private val labelCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    @Volatile
    private var cachedExcludedPackages: Set<String>? = null
    @Volatile
    private var cachedExcludedAtMs: Long = 0L
    @Volatile
    private var lastKnownSummary: TodayUsageSummary? = null

    suspend fun refreshTodayUsage(): TodayUsageSummary = withContext(Dispatchers.IO) {
        val zone = clockGuard.pinnedZoneId()
        val epochDay = clockGuard.currentEpochDay(zoneId = zone)
        val today = LocalDate.ofEpochDay(epochDay)
        val startOfDayMs = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val endOfDayMs = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val nowMs = clockGuard.currentEpochMillis(zoneId = zone)
        val isClockTampered = clockGuard.isClockOrTimezoneTampered()
        val clampedEndMs = minOf(nowMs, endOfDayMs)

        // R2: Retain daily totals for 13 months (~395 days); retain hourly & detail tables for 30 days
        if (prefs.lastPruneEpochDay != epochDay) {
            val dailyCutoff = epochDay - 395L
            val detailCutoff = epochDay - 30L
            db.dailyUsageDao().pruneOlderThan(dailyCutoff)
            db.dailyStatsDao().pruneOlderThan(dailyCutoff)
            db.hourlyUsageDao().pruneOlderThan(detailCutoff)
            db.dailyPassDao().pruneOlderThan(detailCutoff)
            db.openReasonDao().pruneOlderThan(detailCutoff)
            prefs.lastPruneEpochDay = epochDay
        }

        // R3: Handle missing Usage Access without overwriting DB or resetting limits
        if (!PermissionChecker.hasUsageStatsPermission(context)) {
            val fallback = lastKnownSummary?.takeIf { it.epochDay == epochDay }
            if (fallback != null) {
                return@withContext fallback.copy(dataUnavailable = true)
            }
            val savedRows = db.dailyUsageDao().getForDay(epochDay)
            val pm = context.packageManager
            val savedSnaps = savedRows.sortedByDescending { it.foregroundMillis }.map { item ->
                AppUsageSnapshot(
                    packageName = item.packageName,
                    appLabel = resolveAppLabel(pm, item.packageName),
                    foregroundMillis = item.foregroundMillis,
                    openCount = item.openCount,
                    isNeverLock = NeverLockAllowlist.isNeverLock(context, item.packageName)
                )
            }
            return@withContext TodayUsageSummary(
                epochDay = epochDay,
                totalForegroundMillis = savedSnaps.sumOf { it.foregroundMillis },
                phoneUnlocks = db.dailyStatsDao().getForDay(epochDay)?.phoneUnlocks ?: 0,
                currentForegroundPackage = null,
                apps = savedSnaps,
                dataUnavailable = true
            )
        }

        val excludedPackages = resolveExcludedPackages()
        if (!isClockTampered) {
            backfillPast6DaysIfNeeded(epochDay, zone, excludedPackages, nowMs)
        }
        val existingDbRows = db.dailyUsageDao().getForDay(epochDay).associateBy { it.packageName }
        val existingHourlyRows = db.hourlyUsageDao().getForDay(epochDay).associateBy { it.hour to it.packageName }

        // If clock/timezone is actively tampered, UsageEvents carry spoofed wall timestamps and cannot be trusted cleanly;
        // preserve high-water Room rows (updated second-by-second by accrueMonotonicDelta) without losing or resetting usage.
        val rawEvents = if (isClockTampered) null else queryRawEvents(startOfDayMs, clampedEndMs)
        if (rawEvents == null && existingDbRows.isNotEmpty()) {
            val pm = context.packageManager
            val snapshots = existingDbRows.values
                .filter { it.packageName !in excludedPackages && it.foregroundMillis > 0L }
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
            val summary = TodayUsageSummary(
                epochDay = epochDay,
                totalForegroundMillis = snapshots.sumOf { it.foregroundMillis },
                phoneUnlocks = db.dailyStatsDao().getForDay(epochDay)?.phoneUnlocks ?: 0,
                currentForegroundPackage = null,
                apps = snapshots,
                dataUnavailable = !isClockTampered
            )
            lastKnownSummary = summary
            return@withContext summary
        }
        if (rawEvents == null) {
            val fallback = lastKnownSummary?.takeIf { it.epochDay == epochDay }
            if (fallback != null) return@withContext fallback.copy(dataUnavailable = !isClockTampered)
            return@withContext TodayUsageSummary(
                epochDay = epochDay,
                totalForegroundMillis = 0L,
                phoneUnlocks = db.dailyStatsDao().getForDay(epochDay)?.phoneUnlocks ?: 0,
                currentForegroundPackage = null,
                apps = emptyList(),
                dataUnavailable = !isClockTampered
            )
        }

        val replay = UsageEventReplayer.replay(
            events = rawEvents,
            excludedPackages = excludedPackages,
            windowStartMs = startOfDayMs,
            windowEndMs = clampedEndMs,
            isInteractiveNow = powerManager.isInteractive,
            zoneId = zone
        )

        val totals = replay.dailyMillisByPkg
        val opens = replay.openCountsByPkg
        val keyguardUnlocks = replay.keyguardUnlocks
        val lastForegroundPkg = replay.lastForegroundPackage

        // Monotonic high-water merge: clock changes can NEVER shrink previously recorded usage or opens
        val pm = context.packageManager
        val allPkgs = (totals.keys + existingDbRows.keys).filter { it !in excludedPackages }
        val entities = allPkgs.mapNotNull { pkg ->
            val prev = existingDbRows[pkg]
            val mergedMs = maxOf(prev?.foregroundMillis ?: 0L, totals[pkg] ?: 0L)
            val mergedOpens = maxOf(prev?.openCount ?: 0, opens[pkg] ?: 0)
            if (mergedMs <= 0L) null else DailyUsageEntity(
                epochDay = epochDay,
                packageName = pkg,
                foregroundMillis = mergedMs,
                openCount = mergedOpens,
                lastUpdatedEpochMs = nowMs
            )
        }
        if (entities.isNotEmpty()) {
            db.dailyUsageDao().upsertAll(entities)
        }

        // R2: Persist per-app hourly buckets (monotonic maxOf merge)
        val allHourKeys = replay.hourlyMillisByPkg.keys + existingHourlyRows.keys
        val hourlyEntities = allHourKeys.mapNotNull { key ->
            val mergedMs = maxOf(existingHourlyRows[key]?.foregroundMillis ?: 0L, replay.hourlyMillisByPkg[key] ?: 0L)
            if (mergedMs <= 0L) null else HourlyUsageEntity(
                epochDay = epochDay,
                hour = key.first,
                packageName = key.second,
                foregroundMillis = mergedMs
            )
        }
        if (hourlyEntities.isNotEmpty()) {
            db.hourlyUsageDao().upsertAll(hourlyEntities)
        }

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

        val summary = TodayUsageSummary(
            epochDay = epochDay,
            totalForegroundMillis = snapshots.sumOf { it.foregroundMillis },
            phoneUnlocks = mergedUnlocks,
            currentForegroundPackage = lastForegroundPkg,
            apps = snapshots,
            dataUnavailable = false
        )
        lastKnownSummary = summary
        summary
    }

    /**
     * Accrues elapsed foreground milliseconds directly using monotonic elapsedRealtime
     * while the device wall clock or timezone has been manually altered.
     */
    suspend fun accrueMonotonicDelta(packageName: String, deltaMs: Long) = withContext(Dispatchers.IO) {
        if (deltaMs <= 0L) return@withContext
        val excluded = resolveExcludedPackages()
        if (packageName in excluded) return@withContext
        val zone = clockGuard.pinnedZoneId()
        val epochDay = clockGuard.currentEpochDay(zoneId = zone)
        val hour = clockGuard.currentHourOfDay(zoneId = zone)
        val nowMs = clockGuard.currentEpochMillis(zoneId = zone)

        val prevDaily = db.dailyUsageDao().getForDayAndPackage(epochDay, packageName)
        db.dailyUsageDao().upsert(
            DailyUsageEntity(
                epochDay = epochDay,
                packageName = packageName,
                foregroundMillis = (prevDaily?.foregroundMillis ?: 0L) + deltaMs,
                openCount = prevDaily?.openCount ?: 0,
                lastUpdatedEpochMs = nowMs
            )
        )
        val prevHourly = db.hourlyUsageDao().getForDay(epochDay)
            .firstOrNull { it.hour == hour && it.packageName == packageName }
        db.hourlyUsageDao().upsertAll(
            listOf(
                HourlyUsageEntity(
                    epochDay = epochDay,
                    hour = hour,
                    packageName = packageName,
                    foregroundMillis = (prevHourly?.foregroundMillis ?: 0L) + deltaMs
                )
            )
        )
    }

    private fun queryRawEvents(startMs: Long, endMs: Long): List<RawUsageEvent>? {
        val events = runCatching { usageStatsManager.queryEvents(startMs, endMs) }.getOrNull() ?: return null
        val out = mutableListOf<RawUsageEvent>()
        val ev = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            val pkg = ev.packageName ?: continue
            val mapped = when (ev.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> ReplayEventType.RESUMED
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> ReplayEventType.PAUSED_OR_STOPPED
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.DEVICE_SHUTDOWN -> ReplayEventType.SCREEN_OFF_OR_SHUTDOWN
                UsageEvents.Event.SCREEN_INTERACTIVE -> ReplayEventType.SCREEN_ON
                UsageEvents.Event.KEYGUARD_HIDDEN -> ReplayEventType.KEYGUARD_HIDDEN
                else -> continue
            }
            out.add(RawUsageEvent(pkg, ev.timeStamp, mapped, isTransientOverlayPackage(pkg)))
        }
        return out
    }

    private suspend fun backfillPast6DaysIfNeeded(
        todayEpochDay: Long,
        zone: ZoneId,
        excludedPackages: Set<String>,
        nowMs: Long
    ) {
        val existingDays = db.dailyUsageDao().getSince(todayEpochDay - 6L)
            .map { it.epochDay }
            .toSet()

        for (offset in 1L..6L) {
            val day = todayEpochDay - offset
            if (day in existingDays) continue
            val localDate = LocalDate.ofEpochDay(day)
            val startMs = localDate.atStartOfDay(zone).toInstant().toEpochMilli()
            val endMs = localDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

            val events = usageStatsManager.queryEvents(startMs, endMs)
            val ev = UsageEvents.Event()
            val active = mutableMapOf<String, Long>()
            val totals = mutableMapOf<String, Long>()
            val opens = mutableMapOf<String, Int>()
            var lastPkg: String? = null

            while (events.hasNextEvent()) {
                events.getNextEvent(ev)
                val pkg = ev.packageName ?: continue
                val ts = ev.timeStamp
                when (ev.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> {
                        if (pkg !in excludedPackages) {
                            val stale = active.keys.filter { it != pkg }
                            for (other in stale) {
                                val s = active.remove(other)
                                if (s != null && ts > s) totals[other] = (totals[other] ?: 0L) + (ts - s)
                            }
                            if (pkg !in active) active[pkg] = ts
                            if (pkg != "com.android.systemui" && pkg != lastPkg) {
                                opens[pkg] = (opens[pkg] ?: 0) + 1
                                lastPkg = pkg
                            }
                        } else if (pkg != "com.android.systemui") {
                            for ((p, s) in active) if (ts > s) totals[p] = (totals[p] ?: 0L) + (ts - s)
                            active.clear()
                            lastPkg = null
                        }
                    }
                    UsageEvents.Event.ACTIVITY_PAUSED,
                    UsageEvents.Event.ACTIVITY_STOPPED -> {
                        val s = active.remove(pkg)
                        if (s != null && ts > s && pkg !in excludedPackages) {
                            totals[pkg] = (totals[pkg] ?: 0L) + (ts - s)
                        }
                    }
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                    UsageEvents.Event.DEVICE_SHUTDOWN -> {
                        for ((p, s) in active) if (ts > s && p !in excludedPackages) totals[p] = (totals[p] ?: 0L) + (ts - s)
                        active.clear()
                        lastPkg = null
                    }
                }
            }

            val dayEntities = totals.entries
                .filter { it.key !in excludedPackages && it.value > 0L }
                .map { (pkg, ms) ->
                    DailyUsageEntity(
                        epochDay = day,
                        packageName = pkg,
                        foregroundMillis = ms,
                        openCount = opens[pkg] ?: 0,
                        lastUpdatedEpochMs = nowMs
                    )
                }
            if (dayEntities.isNotEmpty()) {
                db.dailyUsageDao().upsertAll(dayEntities)
            }
        }
    }

    suspend fun getHourlyUsageToday(): List<Long> = withContext(Dispatchers.IO) {
        val buckets = LongArray(24)
        val zone = clockGuard.pinnedZoneId()
        val epochDay = clockGuard.currentEpochDay(zoneId = zone)
        val saved = db.hourlyUsageDao().getForDay(epochDay)
        if (saved.isNotEmpty()) {
            for (row in saved) {
                if (row.hour in 0..23) buckets[row.hour] += row.foregroundMillis
            }
            return@withContext buckets.toList()
        }
        if (!PermissionChecker.hasUsageStatsPermission(context) || clockGuard.isClockOrTimezoneTampered()) {
            return@withContext buckets.toList()
        }
        val today = LocalDate.ofEpochDay(epochDay)
        val startOfDayMs = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val endOfDayMs = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val effectiveNowMs = clockGuard.currentEpochMillis(zoneId = zone)
        val rawEvents = queryRawEvents(startOfDayMs, minOf(effectiveNowMs, endOfDayMs)) ?: return@withContext buckets.toList()
        val replay = UsageEventReplayer.replay(
            events = rawEvents,
            excludedPackages = resolveExcludedPackages(),
            windowStartMs = startOfDayMs,
            windowEndMs = minOf(effectiveNowMs, endOfDayMs),
            isInteractiveNow = powerManager.isInteractive,
            zoneId = zone
        )
        for ((key, ms) in replay.hourlyMillisByPkg) {
            if (key.first in 0..23) buckets[key.first] += ms
        }
        buckets.toList()
    }

    /**
     * P2 Home redesign: computes yesterday's total foreground usage strictly up to
     * the same time of day as right now, excluding LockOut and the default launcher.
     */
    suspend fun getYesterdaySameTimeOfDayMillis(): Long = withContext(Dispatchers.IO) {
        if (!PermissionChecker.hasUsageStatsPermission(context) || clockGuard.isClockOrTimezoneTampered()) return@withContext 0L
        val zone = clockGuard.pinnedZoneId()
        val epochDay = clockGuard.currentEpochDay(zoneId = zone)
        val today = LocalDate.ofEpochDay(epochDay)
        val yesterday = today.minusDays(1)
        val nowMs = clockGuard.currentEpochMillis(zoneId = zone)
        val todayStartMs = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val elapsedTodayMs = (nowMs - todayStartMs).coerceAtLeast(0L)
        val yStartMs = yesterday.atStartOfDay(zone).toInstant().toEpochMilli()
        val yEndMs = minOf(yStartMs + elapsedTodayMs, todayStartMs)
        if (yEndMs <= yStartMs) return@withContext 0L

        val excluded = resolveExcludedPackages()
        val events = usageStatsManager.queryEvents(yStartMs, yEndMs)
        val event = UsageEvents.Event()
        val activeStarts = mutableMapOf<String, Long>()
        var totalMs = 0L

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
                    if (s != null && ts > s && pkg !in excluded) {
                        totalMs += (ts - s)
                    }
                }
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.DEVICE_SHUTDOWN -> {
                    for ((p, s) in activeStarts) {
                        if (ts > s && p !in excluded) totalMs += (ts - s)
                    }
                    activeStarts.clear()
                }
            }
        }
        for ((p, s) in activeStarts) {
            if (yEndMs > s && p !in excluded) totalMs += (yEndMs - s)
        }
        totalMs
    }

    suspend fun incrementPhoneUnlock() = withContext(Dispatchers.IO) {
        val epochDay = clockGuard.currentEpochDay()
        val current = db.dailyStatsDao().getForDay(epochDay) ?: DailyStatsEntity(epochDay = epochDay)
        db.dailyStatsDao().upsert(current.copy(phoneUnlocks = current.phoneUnlocks + 1))
    }

    private fun resolveExcludedPackages(): Set<String> {
        val now = System.currentTimeMillis()
        val existing = cachedExcludedPackages
        if (existing != null && now - cachedExcludedAtMs < 5 * 60_000L) {
            return existing
        }
        val set = mutableSetOf(
            context.packageName,
            "com.lockout.app",
            "com.lockout.app.debug",
            "com.sec.android.app.launcher",
            "com.android.launcher3",
            "com.google.android.apps.nexuslauncher",
            "com.miui.home",
            "com.mi.android.globallauncher",
            "com.oppo.launcher",
            "com.realme.launcher",
            "net.oneplus.launcher",
            "com.oneplus.launcher",
            "com.bbk.launcher2",
            "com.vivo.launcher",
            "com.huawei.android.launcher",
            "com.hihonor.android.launcher",
            "com.motorola.launcher3",
            "com.nothing.launcher",
            "com.android.systemui"
        )
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val homeResolve = context.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        homeResolve?.activityInfo?.packageName?.let { set.add(it) }
        cachedExcludedPackages = set
        cachedExcludedAtMs = now
        return set
    }

    private fun resolveAppLabel(pm: PackageManager, packageName: String): String {
        labelCache[packageName]?.let { return it }
        val resolved = runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)
        labelCache[packageName] = resolved
        return resolved
    }

    private fun isTransientOverlayPackage(pkg: String): Boolean {
        val lower = pkg.lowercase()
        val defaultImePkg = runCatching {
            android.provider.Settings.Secure.getString(
                context.contentResolver,
                android.provider.Settings.Secure.DEFAULT_INPUT_METHOD
            )?.substringBefore('/')?.lowercase()
        }.getOrNull()
        return (defaultImePkg != null && lower == defaultImePkg) ||
            lower == "com.android.systemui" ||
            lower.contains("inputmethod") ||
            lower.contains("honeyboard") ||
            lower.contains("gboard") ||
            lower.contains("swiftkey") ||
            lower.contains("permissioncontroller") ||
            lower == "android"
    }
}
