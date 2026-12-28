package com.lockout.app.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Pure, unit-testable math for live HH:MM:SS timers across Today cards,
 * the app sheet, lock screen, and debug unlock countdown.
 */
object LiveTimerMath {

    fun formatHms(millis: Long): String {
        val totalSec = (millis.coerceAtLeast(0L)) / 1000L
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return String.format("%02d:%02d:%02d", h, m, s)
    }

    fun formatMmSs(millis: Long): String {
        val totalSec = (millis.coerceAtLeast(0L)) / 1000L
        val m = totalSec / 60L
        val s = totalSec % 60L
        return String.format("%02d:%02d", m, s)
    }

    /**
     * Advances displayed usage ONLY when the target app is currently active
     * in the foreground. When the app isn't in use, returns [baseUsedMillis] unchanged.
     */
    fun computeLiveUsedMillis(
        baseUsedMillis: Long,
        baseCapturedElapsedMs: Long,
        nowElapsedMs: Long,
        isAppActiveNow: Boolean
    ): Long {
        if (!isAppActiveNow || baseCapturedElapsedMs <= 0L || nowElapsedMs <= baseCapturedElapsedMs) {
            return baseUsedMillis.coerceAtLeast(0L)
        }
        return (baseUsedMillis + (nowElapsedMs - baseCapturedElapsedMs)).coerceAtLeast(0L)
    }

    fun debugUnlockRemainingMillis(untilElapsedMs: Long, nowElapsedMs: Long): Long {
        if (untilElapsedMs <= nowElapsedMs) return 0L
        return untilElapsedMs - nowElapsedMs
    }

    fun remainingUntilMidnightMillis(nowEpochMillis: Long, zoneId: ZoneId): Long {
        val today = Instant.ofEpochMilli(nowEpochMillis).atZone(zoneId).toLocalDate()
        val nextMidnight = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return (nextMidnight - nowEpochMillis).coerceAtLeast(0L)
    }

    /**
     * Computes progress in [0f, 1f] of how much time remains before unlock.
     * For a daily lock ending at midnight, divides remaining time by 24h.
     */
    fun unlockCountdownProgress(rawUnlockInfo: String, nowEpochMillis: Long, zoneId: ZoneId): Float? {
        val targetMs = resolveUnlockTargetMillis(rawUnlockInfo, nowEpochMillis, zoneId) ?: return null
        val remainingMs = (targetMs - nowEpochMillis).coerceAtLeast(0L)
        val totalWindowMs = if (rawUnlockInfo.contains("midnight", ignoreCase = true)) {
            24L * 3_600_000L
        } else {
            // Bedtime window estimate up to 12h
            12L * 3_600_000L
        }
        return (remainingMs.toFloat() / totalWindowMs.toFloat()).coerceIn(0f, 1f)
    }

    fun resolveUnlockTargetMillis(rawUnlockInfo: String, nowEpochMillis: Long, zoneId: ZoneId): Long? {
        val today = Instant.ofEpochMilli(nowEpochMillis).atZone(zoneId).toLocalDate()
        return when {
            rawUnlockInfo.contains("midnight", ignoreCase = true) -> {
                today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            }
            rawUnlockInfo.startsWith("Unlocks at ") -> {
                val hhmm = rawUnlockInfo.removePrefix("Unlocks at ").trim()
                val parts = hhmm.split(":")
                if (parts.size != 2) return null
                val h = parts[0].toIntOrNull() ?: return null
                val m = parts[1].toIntOrNull() ?: return null
                if (h !in 0..23 || m !in 0..59) return null
                var target = today.atTime(LocalTime.of(h, m)).atZone(zoneId).toInstant().toEpochMilli()
                if (target <= nowEpochMillis) {
                    target = today.plusDays(1).atTime(LocalTime.of(h, m)).atZone(zoneId).toInstant().toEpochMilli()
                }
                target
            }
            else -> null
        }
    }
}
