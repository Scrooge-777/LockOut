package com.lockout.app.domain

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class ReplayEventType {
    RESUMED,
    PAUSED_OR_STOPPED,
    SCREEN_OFF_OR_SHUTDOWN,
    SCREEN_ON,
    KEYGUARD_HIDDEN
}

data class RawUsageEvent(
    val packageName: String,
    val timestampMs: Long,
    val type: ReplayEventType,
    val isTransientOverlay: Boolean = false
)

data class ReplayResult(
    val dailyMillisByPkg: Map<String, Long>,
    val hourlyMillisByPkg: Map<Pair<Int, String>, Long>, // (hour 0..23, packageName) -> ms
    val openCountsByPkg: Map<String, Int>,
    val keyguardUnlocks: Int,
    val lastForegroundPackage: String?
)

/**
 * Pure, unit-testable UsageEvents replayer (R1, R2, R3):
 * - Strictly clips all sessions to [windowStartMs, windowEndMs] (local midnight bounds)
 * - Merges multiple activities in the same package into one foreground session
 * - Closes stale un-paused apps when another non-transient app resumes
 * - Adds live active session using monotonic elapsed duration when provided
 * - Produces both daily totals AND exact per-app hourly buckets (0..23)
 */
object UsageEventReplayer {

    fun replay(
        events: List<RawUsageEvent>,
        excludedPackages: Set<String>,
        windowStartMs: Long,
        windowEndMs: Long,
        isInteractiveNow: Boolean,
        liveSessionElapsedOverrideMs: Long? = null,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ReplayResult {
        if (windowEndMs <= windowStartMs) {
            return ReplayResult(emptyMap(), emptyMap(), emptyMap(), 0, null)
        }

        val activeStarts = mutableMapOf<String, Long>()
        val dailyTotals = mutableMapOf<String, Long>()
        val hourlyTotals = mutableMapOf<Pair<Int, String>, Long>()
        val openTracker = OpenCountTracker(mergeWindowMs = 3_000L)
        var lastForegroundPkg: String? = null
        var screenInteractive = isInteractiveNow
        var keyguardUnlocks = 0

        fun addInterval(pkg: String, rawStart: Long, rawEnd: Long) {
            if (pkg in excludedPackages) return
            val s = maxOf(rawStart, windowStartMs)
            val e = minOf(rawEnd, windowEndMs)
            if (e <= s) return

            dailyTotals[pkg] = (dailyTotals[pkg] ?: 0L) + (e - s)

            var cursor = s
            while (cursor < e) {
                val zdt = Instant.ofEpochMilli(cursor).atZone(zoneId)
                val hour = zdt.hour.coerceIn(0, 23)
                val nextHourMs = zdt.truncatedTo(ChronoUnit.HOURS)
                    .plusHours(1)
                    .toInstant()
                    .toEpochMilli()
                val segEnd = minOf(e, nextHourMs)
                if (segEnd > cursor) {
                    val key = hour to pkg
                    hourlyTotals[key] = (hourlyTotals[key] ?: 0L) + (segEnd - cursor)
                    cursor = segEnd
                } else {
                    break
                }
            }
        }

        for (ev in events) {
            val pkg = ev.packageName
            val ts = ev.timestampMs.coerceIn(windowStartMs, windowEndMs)
            when (ev.type) {
                ReplayEventType.RESUMED -> {
                    if (pkg !in excludedPackages && !ev.isTransientOverlay) {
                        val stale = activeStarts.keys.filter { it != pkg }
                        for (other in stale) {
                            val s = activeStarts.remove(other)
                            if (s != null) addInterval(other, s, ts)
                            openTracker.onAppLeft(other, ts)
                        }
                        if (pkg !in activeStarts) {
                            activeStarts[pkg] = ts
                        }
                        openTracker.onAppResumed(pkg, ts, false)
                        lastForegroundPkg = pkg
                    } else if (pkg !in excludedPackages && ev.isTransientOverlay) {
                        openTracker.onAppResumed(pkg, ts, true)
                    } else if (!ev.isTransientOverlay) {
                        // Home / LockOut came to foreground: close all active app sessions
                        for ((activePkg, s) in activeStarts) {
                            addInterval(activePkg, s, ts)
                        }
                        activeStarts.clear()
                        openTracker.onExcludedHomeOrLockOut(ts)
                        lastForegroundPkg = pkg
                    }
                }

                ReplayEventType.PAUSED_OR_STOPPED -> {
                    val s = activeStarts.remove(pkg)
                    if (s != null) addInterval(pkg, s, ts)
                    if (!ev.isTransientOverlay) {
                        openTracker.onAppLeft(pkg, ts)
                    }
                    if (lastForegroundPkg == pkg) lastForegroundPkg = null
                }

                ReplayEventType.SCREEN_OFF_OR_SHUTDOWN -> {
                    screenInteractive = false
                    for ((activePkg, s) in activeStarts) {
                        addInterval(activePkg, s, ts)
                    }
                    activeStarts.clear()
                    lastForegroundPkg = null
                    openTracker.onScreenOff(ts)
                }

                ReplayEventType.SCREEN_ON -> {
                    screenInteractive = true
                }

                ReplayEventType.KEYGUARD_HIDDEN -> {
                    keyguardUnlocks++
                }
            }
        }

        // Close any still-open foreground session using monotonic elapsed override if available
        if (screenInteractive && activeStarts.isNotEmpty()) {
            for ((activePkg, s) in activeStarts) {
                val endMs = if (liveSessionElapsedOverrideMs != null && liveSessionElapsedOverrideMs >= 0L) {
                    minOf(windowEndMs, s + liveSessionElapsedOverrideMs)
                } else {
                    windowEndMs
                }
                addInterval(activePkg, s, endMs)
            }
        }

        return ReplayResult(
            dailyMillisByPkg = dailyTotals.filterValues { it > 0L },
            hourlyMillisByPkg = hourlyTotals.filterValues { it > 0L },
            openCountsByPkg = openTracker.counts,
            keyguardUnlocks = keyguardUnlocks,
            lastForegroundPackage = if (screenInteractive) lastForegroundPkg else null
        )
    }
}
