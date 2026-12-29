package com.lockout.app.domain

import com.lockout.app.data.db.ScheduleEntity
import java.time.DayOfWeek

/**
 * Pure, unit-testable rules for Phase 3 blocking features (F1–F6):
 * - F1 Focus Now (15..120m, no cancel)
 * - F2 Schedules (weekday bitmask + overnight-safe time window + templates incl. Exam week)
 * - F3 Morning lock (first unlock + N minutes)
 * - F4 Total daily budget across all limited apps
 * - F5 Growing pause (10s -> 20s -> 40s -> 60s cap)
 * - F6 Pick-your-time (2, 5, 10 min)
 */
object BlockingFeaturesMath {

    val PICK_TIME_OPTIONS_MIN = listOf(2, 5, 10)
    val FOCUS_DURATION_OPTIONS_MIN = listOf(15, 30, 45, 60, 90, 120)

    fun dayMaskBit(day: DayOfWeek): Int = 1 shl (day.value - 1) // Mon=1, Tue=2, .. Sun=64

    fun isScheduleActive(
        schedule: ScheduleEntity,
        dayOfWeek: DayOfWeek,
        minuteOfDay: Int
    ): Boolean {
        if (!schedule.isEnabled) return false
        val bit = dayMaskBit(dayOfWeek)
        if ((schedule.daysMask and bit) == 0) return false
        return LimitEvaluator.isBedtimeNow(minuteOfDay, schedule.startMinute, schedule.endMinute)
    }

    fun isFocusNowActive(
        untilElapsedMs: Long,
        untilWallMs: Long,
        nowElapsedMs: Long,
        nowWallMs: Long
    ): Boolean {
        if (untilElapsedMs <= 0L && untilWallMs <= 0L) return false
        // Elapsed monotonic clock always takes priority in the same boot session (immune to Date & Time tampering).
        // Fall back to monotonic wallMs only across reboot (when elapsedRealtime was reset below untilElapsedMs).
        return if (untilElapsedMs > 0L && nowElapsedMs < untilElapsedMs) {
            true
        } else {
            untilWallMs > 0L && nowWallMs < untilWallMs
        }
    }

    fun focusRemainingMillis(
        untilElapsedMs: Long,
        untilWallMs: Long,
        nowElapsedMs: Long,
        nowWallMs: Long
    ): Long {
        if (!isFocusNowActive(untilElapsedMs, untilWallMs, nowElapsedMs, nowWallMs)) return 0L
        val elapsedRem = (untilElapsedMs - nowElapsedMs).coerceAtLeast(0L)
        val wallRem = (untilWallMs - nowWallMs).coerceAtLeast(0L)
        return if (untilElapsedMs > 0L && nowElapsedMs < untilElapsedMs) {
            // Within same boot session, never exceed initial wall duration and trust monotonic elapsed
            if (wallRem > 0L) minOf(elapsedRem, wallRem.coerceAtLeast(elapsedRem)) else elapsedRem
        } else {
            wallRem
        }
    }

    fun isMorningLockActive(
        enabled: Boolean,
        lockMinutes: Int,
        firstUnlockDay: Long,
        todayDay: Long,
        firstUnlockElapsedMs: Long,
        firstUnlockWallMs: Long,
        nowElapsedMs: Long,
        nowWallMs: Long
    ): Boolean {
        if (!enabled || firstUnlockDay != todayDay || lockMinutes <= 0) return false
        val durationMs = lockMinutes * 60_000L
        return if (firstUnlockElapsedMs > 0L && nowElapsedMs >= firstUnlockElapsedMs) {
            (nowElapsedMs - firstUnlockElapsedMs) < durationMs
        } else if (firstUnlockWallMs > 0L && nowWallMs >= firstUnlockWallMs) {
            (nowWallMs - firstUnlockWallMs) < durationMs
        } else {
            false
        }
    }

    fun morningLockRemainingMillis(
        lockMinutes: Int,
        firstUnlockElapsedMs: Long,
        firstUnlockWallMs: Long,
        nowElapsedMs: Long,
        nowWallMs: Long
    ): Long {
        val durationMs = lockMinutes * 60_000L
        val elapsed = if (firstUnlockElapsedMs > 0L && nowElapsedMs >= firstUnlockElapsedMs) {
            nowElapsedMs - firstUnlockElapsedMs
        } else if (firstUnlockWallMs > 0L && nowWallMs >= firstUnlockWallMs) {
            nowWallMs - firstUnlockWallMs
        } else 0L
        return (durationMs - elapsed).coerceAtLeast(0L)
    }

    fun isTotalBudgetExceeded(totalLimitedUsageMs: Long, budgetMinutes: Int): Boolean {
        if (budgetMinutes <= 0) return false
        return totalLimitedUsageMs >= budgetMinutes * 60_000L
    }

    /**
     * F5: Growing pause on repeated opens today: 1st = 10s, 2nd = 20s, 3rd = 40s, 4th+ = 60s cap.
     */
    fun growingPauseSeconds(previousOpensToday: Int): Int {
        return when (previousOpensToday.coerceAtLeast(0)) {
            0 -> 10
            1 -> 20
            2 -> 40
            else -> 60
        }
    }

    fun parseLongCsv(csv: String): Set<Long> =
        csv.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()

    fun parseStringCsv(csv: String): Set<String> =
        csv.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    fun defaultTemplates(allGroupIdsCsv: String): List<ScheduleEntity> = listOf(
        ScheduleEntity(
            name = "Class block",
            daysMask = 0b0011111, // Mon–Fri
            startMinute = 9 * 60,
            endMinute = 13 * 60,
            groupIdsCsv = allGroupIdsCsv,
            isEnabled = true
        ),
        ScheduleEntity(
            name = "Study evening",
            daysMask = 0b0111111, // Mon–Sat
            startMinute = 18 * 60,
            endMinute = 21 * 60,
            groupIdsCsv = allGroupIdsCsv,
            isEnabled = true
        ),
        ScheduleEntity(
            name = "Exam week",
            daysMask = 0b1111111, // Every day
            startMinute = 7 * 60,
            endMinute = 22 * 60,
            groupIdsCsv = allGroupIdsCsv,
            isEnabled = true
        )
    )
}
