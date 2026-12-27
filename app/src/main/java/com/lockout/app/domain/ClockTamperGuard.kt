package com.lockout.app.domain

import com.lockout.app.data.prefs.AppPrefs
import java.time.Instant
import java.time.LocalDate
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
        val anchorElapsedMs: Long
    )

    fun evaluate(
        previous: AnchorState?,
        wallNowMs: Long,
        elapsedNowMs: Long,
        zoneId: ZoneId
    ): AnchorState {
        if (previous == null || previous.effectiveEpochDay < 0L || previous.anchorWallMs < 0L) {
            val day = Instant.ofEpochMilli(wallNowMs).atZone(zoneId).toLocalDate().toEpochDay()
            return AnchorState(day, wallNowMs, elapsedNowMs)
        }

        // Reboot detected (elapsedRealtime reset)
        if (elapsedNowMs < previous.anchorElapsedMs) {
            val wallDay = Instant.ofEpochMilli(wallNowMs).atZone(zoneId).toLocalDate().toEpochDay()
            // Never allow epochDay to move backward across reboot
            val safeDay = maxOf(previous.effectiveEpochDay, wallDay)
            return AnchorState(safeDay, wallNowMs, elapsedNowMs)
        }

        val elapsedDelta = elapsedNowMs - previous.anchorElapsedMs
        val wallDelta = wallNowMs - previous.anchorWallMs
        val drift = abs(wallDelta - elapsedDelta)

        return if (drift > DRIFT_TOLERANCE_MS) {
            // Clock or timezone was manually altered: derive current time monotonically from anchor!
            val monotonicNowMs = previous.anchorWallMs + elapsedDelta
            val monotonicDay = Instant.ofEpochMilli(monotonicNowMs).atZone(zoneId).toLocalDate().toEpochDay()
            val safeDay = maxOf(previous.effectiveEpochDay, monotonicDay)
            AnchorState(
                effectiveEpochDay = safeDay,
                anchorWallMs = previous.anchorWallMs,
                anchorElapsedMs = previous.anchorElapsedMs
            )
        } else {
            val wallDay = Instant.ofEpochMilli(wallNowMs).atZone(zoneId).toLocalDate().toEpochDay()
            val safeDay = maxOf(previous.effectiveEpochDay, wallDay)
            AnchorState(safeDay, wallNowMs, elapsedNowMs)
        }
    }
}

class ClockTamperGuard(private val prefs: AppPrefs) {
    private fun pinnedZone(fallback: ZoneId): ZoneId {
        val stored = prefs.anchorZoneId
        if (stored.isNullOrBlank()) {
            prefs.anchorZoneId = fallback.id
            return fallback
        }
        return runCatching { ZoneId.of(stored) }.getOrDefault(fallback)
    }

    fun currentEpochDay(
        wallNowMs: Long = System.currentTimeMillis(),
        elapsedNowMs: Long = android.os.SystemClock.elapsedRealtime(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val effectiveZone = pinnedZone(zoneId)
        val prev = if (prefs.effectiveEpochDay >= 0L) {
            ClockMath.AnchorState(
                effectiveEpochDay = prefs.effectiveEpochDay,
                anchorWallMs = prefs.anchorWallMs,
                anchorElapsedMs = prefs.anchorElapsedMs
            )
        } else {
            null
        }
        val next = ClockMath.evaluate(prev, wallNowMs, elapsedNowMs, effectiveZone)
        prefs.effectiveEpochDay = next.effectiveEpochDay
        prefs.anchorWallMs = next.anchorWallMs
        prefs.anchorElapsedMs = next.anchorElapsedMs
        return next.effectiveEpochDay
    }

    fun currentMinuteOfDay(
        wallNowMs: Long = System.currentTimeMillis(),
        elapsedNowMs: Long = android.os.SystemClock.elapsedRealtime(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Int {
        val effectiveZone = pinnedZone(zoneId)
        // Use monotonic time if clock drifted
        val prevElapsed = prefs.anchorElapsedMs
        val prevWall = prefs.anchorWallMs
        val effectiveWall = if (prevElapsed >= 0L && prevWall >= 0L && elapsedNowMs >= prevElapsed) {
            val elapsedDelta = elapsedNowMs - prevElapsed
            val wallDelta = wallNowMs - prevWall
            if (abs(wallDelta - elapsedDelta) > 120_000L) prevWall + elapsedDelta else wallNowMs
        } else {
            wallNowMs
        }
        val time = Instant.ofEpochMilli(effectiveWall).atZone(effectiveZone).toLocalTime()
        return time.hour * 60 + time.minute
    }
}
