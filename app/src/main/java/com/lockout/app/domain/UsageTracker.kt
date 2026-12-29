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

        val lookbackStartMs = startOfDayMs - PRE_MIDNIGHT_LOOKBACK_MS
        val excludedPackages = resolveExcludedPackages()
        if (!isClockTampered) {
            syncPastDaysWithOsEvents(epochDay, zone, excludedPackages, nowMs)
        } else {
            prefs.clockTamperedEpochDay = epochDay
        }
        val existingDbRows = db.dailyUsageDao().getForDay(epochDay).associateBy { it.packageName }
        val existingHourlyRows = db.hourlyUsageDao().getForDay(epochDay).associateBy { it.hour to it.packageName }

        // If clock/timezone is actively tampered, UsageEvents carry spoofed wall timestamps and cannot be trusted cleanly;
        // preserve high-water Room rows (updated second-by-second by accrueMonotonicDelta) without losing or resetting usage.
        val rawEvents = if (isClockTampered) null else queryRawEvents(lookbackStartMs, clampedEndMs)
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

        // Sync 1:1 with OS UsageEvents during normal operation; preserve maxOf only if clock tampering happened today
        val preserveHighWater = prefs.clockTamperedEpochDay == epochDay
        val pm = context.packageManager
        val allPkgs = if (preserveHighWater) {
            (totals.keys + existingDbRows.keys).filter { it !in excludedPackages }
        } else {
            totals.keys.filter { it !in excludedPackages }
        }
        val entities = allPkgs.mapNotNull { pkg ->
            val prev = existingDbRows[pkg]
            val mergedMs = if (preserveHighWater) maxOf(prev?.foregroundMillis ?: 0L, totals[pkg] ?: 0L) else (totals[pkg] ?: 0L)
            val mergedOpens = if (preserveHighWater) maxOf(prev?.openCount ?: 0, opens[pkg] ?: 0) else (opens[pkg] ?: 0)
            if (mergedMs <= 0L) null else DailyUsageEntity(
                epochDay = epochDay,
                packageName = pkg,
                foregroundMillis = mergedMs,
                openCount = mergedOpens,
                lastUpdatedEpochMs = nowMs
            )
        }
        // Always keep today's Room table aligned with fresh replay when clock wasn't tampered
        if (!preserveHighWater) {
            db.dailyUsageDao().deleteForDay(epochDay)
        }
        if (entities.isNotEmpty()) {
            db.dailyUsageDao().upsertAll(entities)
        }

        // Persist exact per-app hourly buckets (0..23)
        val hourlyEntities = if (preserveHighWater) {
            (replay.hourlyMillisByPkg.keys + existingHourlyRows.keys).mapNotNull { key ->
                val mergedMs = maxOf(existingHourlyRows[key]?.foregroundMillis ?: 0L, replay.hourlyMillisByPkg[key] ?: 0L)
                if (mergedMs <= 0L) null else HourlyUsageEntity(epochDay, key.first, key.second, mergedMs)
            }
        } else {
            replay.hourlyMillisByPkg.entries.mapNotNull { (key, ms) ->
                if (ms <= 0L) null else HourlyUsageEntity(epochDay, key.first, key.second, ms)
            }
        }
        if (!preserveHighWater) {
            db.hourlyUsageDao().deleteForDay(epochDay)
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
                18 -> ReplayEventType.KEYGUARD_SHOWN // UsageEvents.Event.KEYGUARD_SHOWN (API 28+)
                UsageEvents.Event.SCREEN_INTERACTIVE -> ReplayEventType.SCREEN_ON
                UsageEvents.Event.KEYGUARD_HIDDEN -> ReplayEventType.KEYGUARD_HIDDEN
                else -> continue
            }
            out.add(RawUsageEvent(pkg, ev.timeStamp, mapped, isTransientOverlayPackage(pkg)))
        }
        return out
    }

    suspend fun syncPastDaysNow() = withContext(Dispatchers.IO) {
        if (!PermissionChecker.hasUsageStatsPermission(context) || clockGuard.isClockOrTimezoneTampered()) return@withContext
        val zone = clockGuard.pinnedZoneId()
        val epochDay = clockGuard.currentEpochDay(zoneId = zone)
        syncPastDaysWithOsEvents(epochDay, zone, resolveExcludedPackages(), clockGuard.currentEpochMillis(zoneId = zone), force = true)
    }

    /**
     * Re-syncs recent days (past 7 days) cleanly from Android's raw UsageEvents so BOTH daily totals AND
     * hourly buckets (for 7x24 heatmap & per-day details) stay 1:1 with the phone's own UsageStats / Digital Wellbeing.
     */
    private suspend fun syncPastDaysWithOsEvents(
        todayEpochDay: Long,
        zone: ZoneId,
        excludedPackages: Set<String>,
        nowMs: Long,
        force: Boolean = false
    ) {
        val existingHourlyDays = db.hourlyUsageDao().getSince(todayEpochDay - 7L)
            .map { it.epochDay }.toSet()

        for (offset in 1L..7L) {
            val day = todayEpochDay - offset
            if (!force && day in existingHourlyDays) continue
            val localDate = LocalDate.ofEpochDay(day)
            val startMs = localDate.atStartOfDay(zone).toInstant().toEpochMilli()
            val endMs = localDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val rawEvents = queryRawEvents(startMs - PRE_MIDNIGHT_LOOKBACK_MS, endMs) ?: continue
            if (rawEvents.none { it.timestampMs in startMs until endMs }) continue

            val replay = UsageEventReplayer.replay(
                events = rawEvents,
                excludedPackages = excludedPackages,
                windowStartMs = startMs,
                windowEndMs = endMs,
                isInteractiveNow = false,
                zoneId = zone
            )
            if (replay.dailyMillisByPkg.isEmpty()) continue

            val dayEntities = replay.dailyMillisByPkg.entries
                .filter { it.key !in excludedPackages && it.value > 0L }
                .map { (pkg, ms) ->
                    DailyUsageEntity(
                        epochDay = day,
                        packageName = pkg,
                        foregroundMillis = ms,
                        openCount = replay.openCountsByPkg[pkg] ?: 0,
                        lastUpdatedEpochMs = nowMs
                    )
                }
            if (dayEntities.isNotEmpty()) {
                db.dailyUsageDao().deleteForDay(day)
                db.dailyUsageDao().upsertAll(dayEntities)
            }
            val hourlyEntities = replay.hourlyMillisByPkg.entries
                .filter { it.value > 0L }
                .map { (key, ms) ->
                    HourlyUsageEntity(
                        epochDay = day,
                        hour = key.first,
                        packageName = key.second,
                        foregroundMillis = ms
                    )
                }
            if (hourlyEntities.isNotEmpty()) {
                db.hourlyUsageDao().deleteForDay(day)
                db.hourlyUsageDao().upsertAll(hourlyEntities)
            }
            if (replay.keyguardUnlocks > 0) {
                val curStats = db.dailyStatsDao().getForDay(day) ?: DailyStatsEntity(epochDay = day)
                if (replay.keyguardUnlocks > curStats.phoneUnlocks) {
                    db.dailyStatsDao().upsert(curStats.copy(phoneUnlocks = replay.keyguardUnlocks))
                }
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
            "com.android.systemui",
            // System overlays / lockscreens / AOD / system dialogs that Digital Wellbeing excludes
            "com.samsung.android.app.aodservice",
            "com.samsung.android.app.cocktailbarservice",
            "com.samsung.android.app.appsedge",
            "com.samsung.android.biometrics.app.setting",
            "com.samsung.android.app.telephonyui",
            "com.android.intentresolver",
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.samsung.android.permissioncontroller"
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

    companion object {
        private const val PRE_MIDNIGHT_LOOKBACK_MS = 6L * 3_600_000L
    }
}
