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

    fun formatClockMinute(totalMinutes: Int, use24Hour: Boolean): String {
        val norm = ((totalMinutes % 1440) + 1440) % 1440
        val h = norm / 60
        val m = norm % 60
        return if (use24Hour) {
            String.format("%02d:%02d", h, m)
        } else {
            val suffix = if (h < 12) "AM" else "PM"
            val h12 = when {
                h == 0 -> 12
                h > 12 -> h - 12
                else -> h
            }
            String.format("%d:%02d %s", h12, m, suffix)
        }
    }

    fun formatHourAxis(hour: Int, use24Hour: Boolean, withUnit: Boolean = false): String {
        val h = hour.coerceIn(0, 23)
        return if (use24Hour) {
            if (withUnit) "${h}h" else "$h"
        } else {
            when {
                h == 0 -> "12a"
                h < 12 -> "${h}a"
                h == 12 -> "12p"
                else -> "${h - 12}p"
            }
        }
    }

    fun formatHourPoint(hour: Int, use24Hour: Boolean): String =
        formatClockMinute(hour.coerceIn(0, 23) * 60, use24Hour)

    fun formatHourSlot(hour: Int, use24Hour: Boolean): String {
        val h = hour.coerceIn(0, 23)
        return if (use24Hour) {
            String.format("%02d:00–%02d:59", h, h)
        } else {
            val suffix = if (h < 12) "AM" else "PM"
            val h12 = when {
                h == 0 -> 12
                h > 12 -> h - 12
                else -> h
            }
            String.format("%d:00–%d:59 %s", h12, h12, suffix)
        }
    }

    fun formatHourWindow(hour: Int, use24Hour: Boolean): String {
        val start = formatHourPoint(hour, use24Hour)
        val end = formatHourPoint((hour + 1) % 24, use24Hour)
        return "$start–$end"
    }

    fun formatDateAndClock(epochMillis: Long, zoneId: ZoneId, use24Hour: Boolean, includeSeconds: Boolean = false): String {
        val pattern = when {
            use24Hour && includeSeconds -> "MMM d, HH:mm:ss"
            use24Hour -> "MMM d, HH:mm"
            includeSeconds -> "MMM d, h:mm:ss a"
            else -> "MMM d, h:mm a"
        }
        return java.time.format.DateTimeFormatter.ofPattern(pattern)
            .withZone(zoneId)
            .format(Instant.ofEpochMilli(epochMillis))
    }

    fun formatUnlockDisplay(rawUnlockInfo: String, use24Hour: Boolean): String {
        if (rawUnlockInfo.contains("midnight", ignoreCase = true)) {
            return if (use24Hour) "Unlocks at 00:00" else "Unlocks at 12:00 AM"
        }
        if (rawUnlockInfo.startsWith("Unlocks at ")) {
            val hhmm = rawUnlockInfo.removePrefix("Unlocks at ").trim()
            val parts = hhmm.split(":")
            if (parts.size == 2) {
                val h = parts[0].toIntOrNull()
                val m = parts[1].toIntOrNull()
                if (h != null && m != null && h in 0..23 && m in 0..59) {
                    return "Unlocks at ${formatClockMinute(h * 60 + m, use24Hour)}"
                }
            }
        }
        return rawUnlockInfo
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
