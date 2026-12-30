package com.lockout.app.domain

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class ReplayEventType {
    RESUMED,
    PAUSED_OR_STOPPED,
    SCREEN_OFF_OR_SHUTDOWN,
    KEYGUARD_SHOWN,
    SCREEN_ON,
    KEYGUARD_HIDDEN
}

data class RawUsageEvent(
    val packageName: String,
    val timestampMs: Long,
    val type: ReplayEventType,
    val isTransientOverlay: Boolean = false,
    val className: String = ""
)

data class ReplayResult(
    val dailyMillisByPkg: Map<String, Long>,
    val hourlyMillisByPkg: Map<Pair<Int, String>, Long>, // (hour 0..23, packageName) -> ms
    val openCountsByPkg: Map<String, Int>,
    val keyguardUnlocks: Int,
    val lastForegroundPackage: String?
)

/**
 * Pure, unit-testable UsageEvents replayer synced 1:1 with Android/Digital Wellbeing:
 * - Queries may include events shortly before windowStartMs so cross-midnight sessions (e.g. 23:50 -> 00:25)
 *   are clipped cleanly at 00:00:00 instead of losing time or miscounting opens.
 * - Closes active sessions on PAUSED/STOPPED, SCREEN_NON_INTERACTIVE, DEVICE_SHUTDOWN, and KEYGUARD_SHOWN.
 * - Merges multiple activities in the same package into one foreground session.
 * - Produces both daily totals AND exact per-app hourly buckets (0..23).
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
        val activeClasses = mutableMapOf<String, MutableSet<String>>()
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

        val sortedEvents = events.sortedBy { it.timestampMs }
        for (ev in sortedEvents) {
            val rawTs = ev.timestampMs
            if (rawTs > windowEndMs) continue
            val inWindow = rawTs >= windowStartMs
            val pkg = ev.packageName
            val actKey = ev.className.ifBlank { "*" }

            when (ev.type) {
                ReplayEventType.RESUMED -> {
                    if (pkg !in excludedPackages && !ev.isTransientOverlay) {
                        val stale = activeStarts.keys.filter { it != pkg }
                        for (other in stale) {
                            val s = activeStarts.remove(other)
                            activeClasses.remove(other)
                            if (s != null) addInterval(other, s, rawTs)
                            if (inWindow) openTracker.onAppLeft(other, rawTs)
                        }
                        activeClasses.getOrPut(pkg) { mutableSetOf() }.add(actKey)
                        if (pkg !in activeStarts) {
                            activeStarts[pkg] = rawTs
                        }
                        if (inWindow) {
                            openTracker.onAppResumed(pkg, rawTs, false)
                        }
                        lastForegroundPkg = pkg
                    } else if (pkg !in excludedPackages && ev.isTransientOverlay) {
                        if (inWindow) openTracker.onAppResumed(pkg, rawTs, true)
                    } else if (!ev.isTransientOverlay) {
                        for ((activePkg, s) in activeStarts) {
                            addInterval(activePkg, s, rawTs)
                        }
                        activeStarts.clear()
                        activeClasses.clear()
                        if (inWindow) openTracker.onExcludedHomeOrLockOut(rawTs)
                        lastForegroundPkg = pkg
                    }
                }

                ReplayEventType.PAUSED_OR_STOPPED -> {
                    val classes = activeClasses[pkg]
                    if (classes != null) {
                        if (actKey == "*") {
                            classes.clear()
                        } else {
                            classes.remove(actKey)
                        }
                        if (classes.isEmpty()) {
                            activeClasses.remove(pkg)
                            val s = activeStarts.remove(pkg)
                            if (s != null) addInterval(pkg, s, rawTs)
                            if (inWindow && !ev.isTransientOverlay) {
                                openTracker.onAppLeft(pkg, rawTs)
                            }
                            if (lastForegroundPkg == pkg) lastForegroundPkg = null
                        }
                    }
                }

                ReplayEventType.SCREEN_OFF_OR_SHUTDOWN,
                ReplayEventType.KEYGUARD_SHOWN -> {
                    screenInteractive = false
                    for ((activePkg, s) in activeStarts) {
                        addInterval(activePkg, s, rawTs)
                    }
                    activeStarts.clear()
                    activeClasses.clear()
                    lastForegroundPkg = null
                    if (inWindow) openTracker.onScreenOff(rawTs)
                }

                ReplayEventType.SCREEN_ON -> {
                    screenInteractive = true
                }

                ReplayEventType.KEYGUARD_HIDDEN -> {
                    screenInteractive = true
                    if (inWindow) keyguardUnlocks++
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
