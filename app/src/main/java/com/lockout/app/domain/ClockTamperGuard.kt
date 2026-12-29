package com.lockout.app.domain

import android.os.SystemClock
import com.lockout.app.data.prefs.AppPrefs
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

/**
 * Pure clock-tamper logic + Android prefs wrapper so unit tests can verify
 * backward/forward clock changes, timezone changes, and reboots.
 */
object ClockMath {
    private const val DRIFT_TOLERANCE_MS = 120_000L // 2 minutes

    data class AnchorState(
        val effectiveEpochDay: Long,
        val anchorWallMs: Long,
        val anchorElapsedMs: Long,
        val tampered: Boolean = false,
        val spoofOffsetMs: Long = 0L,
        val effectiveWallMs: Long = anchorWallMs
    )

    fun evaluate(
        previous: AnchorState?,
        wallNowMs: Long,
        elapsedNowMs: Long,
        zoneId: ZoneId
    ): AnchorState {
        if (previous == null || previous.effectiveEpochDay < 0L || previous.anchorWallMs < 0L) {
            val day = Instant.ofEpochMilli(wallNowMs).atZone(zoneId).toLocalDate().toEpochDay()
            return AnchorState(day, wallNowMs, elapsedNowMs, tampered = false, spoofOffsetMs = 0L, effectiveWallMs = wallNowMs)
        }

        // Reboot detected (elapsedRealtime reset)
        if (elapsedNowMs < previous.anchorElapsedMs) {
            // If clock was actively spoofed before reboot, subtract persisted spoof offset unless wall time returned near normal
            if (previous.tampered && abs(previous.spoofOffsetMs) > DRIFT_TOLERANCE_MS) {
                val adjustedWallMs = wallNowMs - previous.spoofOffsetMs
                val rawDistFromAnchor = abs(wallNowMs - previous.anchorWallMs)
                val adjDistFromAnchor = abs(adjustedWallMs - previous.anchorWallMs)
                if (adjustedWallMs >= previous.anchorWallMs && adjDistFromAnchor < rawDistFromAnchor) {
                    val adjDay = Instant.ofEpochMilli(adjustedWallMs).atZone(zoneId).toLocalDate().toEpochDay()
                    val safeDay = maxOf(previous.effectiveEpochDay, adjDay)
                    return AnchorState(
                        effectiveEpochDay = safeDay,
                        anchorWallMs = adjustedWallMs,
                        anchorElapsedMs = elapsedNowMs,
                        tampered = true,
                        spoofOffsetMs = previous.spoofOffsetMs,
                        effectiveWallMs = adjustedWallMs
                    )
                }
            }
            val wallDay = Instant.ofEpochMilli(wallNowMs).atZone(zoneId).toLocalDate().toEpochDay()
            val safeDay = maxOf(previous.effectiveEpochDay, wallDay)
            return AnchorState(safeDay, wallNowMs, elapsedNowMs, tampered = false, spoofOffsetMs = 0L, effectiveWallMs = wallNowMs)
        }

        val elapsedDelta = elapsedNowMs - previous.anchorElapsedMs
        val monotonicNowMs = previous.anchorWallMs + elapsedDelta
        val wallDelta = wallNowMs - previous.anchorWallMs
        val drift = abs(wallDelta - elapsedDelta)

        return if (drift > DRIFT_TOLERANCE_MS) {
            // Clock or timezone was manually altered: derive current time monotonically from anchor!
            val monotonicDay = Instant.ofEpochMilli(monotonicNowMs).atZone(zoneId).toLocalDate().toEpochDay()
            val safeDay = maxOf(previous.effectiveEpochDay, monotonicDay)
            AnchorState(
                effectiveEpochDay = safeDay,
                anchorWallMs = previous.anchorWallMs,
                anchorElapsedMs = previous.anchorElapsedMs,
                tampered = true,
                spoofOffsetMs = wallNowMs - monotonicNowMs,
                effectiveWallMs = monotonicNowMs
            )
        } else {
            val wallDay = Instant.ofEpochMilli(wallNowMs).atZone(zoneId).toLocalDate().toEpochDay()
            val safeDay = maxOf(previous.effectiveEpochDay, wallDay)
            AnchorState(safeDay, wallNowMs, elapsedNowMs, tampered = false, spoofOffsetMs = 0L, effectiveWallMs = wallNowMs)
        }
    }
}

class ClockTamperGuard(private val prefs: AppPrefs) {
    fun pinnedZoneId(fallback: ZoneId = ZoneId.systemDefault()): ZoneId {
        val stored = prefs.anchorZoneId
        if (stored.isNullOrBlank()) {
            prefs.anchorZoneId = fallback.id
            return fallback
        }
        return runCatching { ZoneId.of(stored) }.getOrDefault(fallback)
    }

    private fun evalAndPersist(
        wallNowMs: Long = System.currentTimeMillis(),
        elapsedNowMs: Long = SystemClock.elapsedRealtime(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ClockMath.AnchorState {
        val effectiveZone = pinnedZoneId(zoneId)
        val prev = if (prefs.effectiveEpochDay >= 0L && prefs.anchorWallMs >= 0L) {
            ClockMath.AnchorState(
                effectiveEpochDay = prefs.effectiveEpochDay,
                anchorWallMs = prefs.anchorWallMs,
                anchorElapsedMs = prefs.anchorElapsedMs,
                tampered = prefs.clockTampered,
                spoofOffsetMs = prefs.clockSpoofOffsetMs
            )
        } else {
            null
        }
        val next = ClockMath.evaluate(prev, wallNowMs, elapsedNowMs, effectiveZone)
        prefs.effectiveEpochDay = next.effectiveEpochDay
        prefs.anchorWallMs = next.anchorWallMs
        prefs.anchorElapsedMs = next.anchorElapsedMs
        prefs.clockTampered = next.tampered
        prefs.clockSpoofOffsetMs = next.spoofOffsetMs
        return next
    }

    private val devTestingActive: Boolean
        get() = com.lockout.app.BuildConfig.DEBUG || prefs.tempDevMenuUnlocked // TEMP tracked in CLEANUP_LIST.md

    fun currentEpochDay(
        wallNowMs: Long = System.currentTimeMillis(),
        elapsedNowMs: Long = SystemClock.elapsedRealtime(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val base = evalAndPersist(wallNowMs, elapsedNowMs, zoneId).effectiveEpochDay
        return if (devTestingActive) base + prefs.debugDayOffset.toLong() else base
    }

    fun currentEpochMillis(
        wallNowMs: Long = System.currentTimeMillis(),
        elapsedNowMs: Long = SystemClock.elapsedRealtime(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val base = evalAndPersist(wallNowMs, elapsedNowMs, zoneId).effectiveWallMs
        return if (devTestingActive && prefs.debugDayOffset != 0) {
            base + prefs.debugDayOffset.toLong() * 86_400_000L
        } else base
    }

    fun resetDebugClockBypass() {
        if (!devTestingActive) return
        prefs.clockTampered = false
        prefs.clockSpoofOffsetMs = 0L
        prefs.effectiveEpochDay = -1L
        prefs.anchorWallMs = -1L
        prefs.anchorElapsedMs = -1L
        prefs.anchorZoneId = null
        prefs.debugDayOffset = 0
    }

    fun currentMinuteOfDay(
        wallNowMs: Long = System.currentTimeMillis(),
        elapsedNowMs: Long = SystemClock.elapsedRealtime(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Int {
        val effectiveZone = pinnedZoneId(zoneId)
        val effectiveWall = currentEpochMillis(wallNowMs, elapsedNowMs, effectiveZone)
        val time = Instant.ofEpochMilli(effectiveWall).atZone(effectiveZone).toLocalTime()
        return time.hour * 60 + time.minute
    }

    fun currentHourOfDay(
        wallNowMs: Long = System.currentTimeMillis(),
        elapsedNowMs: Long = SystemClock.elapsedRealtime(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Int {
        val effectiveZone = pinnedZoneId(zoneId)
        val effectiveWall = currentEpochMillis(wallNowMs, elapsedNowMs, effectiveZone)
        return Instant.ofEpochMilli(effectiveWall).atZone(effectiveZone).hour.coerceIn(0, 23)
    }

    fun isClockOrTimezoneTampered(
        wallNowMs: Long = System.currentTimeMillis(),
        elapsedNowMs: Long = SystemClock.elapsedRealtime(),
        systemZone: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        val state = evalAndPersist(wallNowMs, elapsedNowMs, systemZone)
        val pinned = pinnedZoneId(systemZone)
        return state.tampered || systemZone.id != pinned.id
    }
}
