package com.lockout.app.domain

import java.time.LocalDate
import kotlin.math.max

enum class AutoReduceFrequency(val intervalDays: Long, val label: String) {
    DAILY(1L, "Daily"),
    WEEKLY(7L, "Weekly");

    companion object {
        fun fromString(raw: String?): AutoReduceFrequency {
            return if (raw.equals("DAILY", ignoreCase = true)) DAILY else WEEKLY
        }
    }
}

data class AutoReduceConfig(
    val enabled: Boolean = false,
    val stepMinutes: Int = 5,
    val frequency: AutoReduceFrequency = AutoReduceFrequency.WEEKLY,
    val minMinutes: Int = 15,
    val nextEpochDay: Long? = null,
    val notifiedEpochDay: Long? = null
)

data class AutoReducePreview(
    val currentLimitMinutes: Int,
    val nextReductionDate: LocalDate?,
    val nextLimitMinutes: Int?,
    val finalTargetMinutes: Int,
    val alreadyAtOrBelowMinimum: Boolean
)

sealed class AutoReduceAction {
    data object None : AutoReduceAction()
    data class NotifyDayBefore(val dueEpochDay: Long, val upcomingLimitMinutes: Int) : AutoReduceAction()
    data class ApplyOneStep(
        val newLimitMinutes: Int,
        val nextDueEpochDay: Long?
    ) : AutoReduceAction()
}

/**
 * Pure Auto Reduce scheduling & math engine — 100% deterministic and testable with fake dates.
 * Rules enforced:
 * - Default step: 5 min, default frequency: weekly, default min: 15 min
 * - Never go below minimum
 * - Never raise a limit that is already below minimum
 * - Apply at midnight / day rollover only, never mid-day
 * - If phone was off on due date (or missed multiple periods), apply ONLY ONE step
 * - Manually raising a limit restarts the schedule from tomorrow
 */
object AutoReduceEngine {

    fun scheduleFrom(effectiveStartEpochDay: Long, frequency: AutoReduceFrequency): Long {
        return effectiveStartEpochDay + frequency.intervalDays
    }

    fun computeReducedValue(currentLimitMinutes: Int, stepMinutes: Int, minMinutes: Int): Int {
        // Never raise a limit already below minimum
        if (currentLimitMinutes <= minMinutes) return currentLimitMinutes
        return max(minMinutes, currentLimitMinutes - stepMinutes.coerceAtLeast(1))
    }

    fun preview(
        currentLimitMinutes: Int?,
        config: AutoReduceConfig,
        todayEpochDay: Long
    ): AutoReducePreview? {
        if (currentLimitMinutes == null) return null
        val alreadyBelowOrAt = currentLimitMinutes <= config.minMinutes
        val nextDate = if (config.enabled && !alreadyBelowOrAt) {
            val due = config.nextEpochDay ?: scheduleFrom(todayEpochDay, config.frequency)
            LocalDate.ofEpochDay(due)
        } else {
            null
        }
        val nextVal = if (config.enabled && !alreadyBelowOrAt) {
            computeReducedValue(currentLimitMinutes, config.stepMinutes, config.minMinutes)
        } else {
            null
        }
        // Final target is minMinutes, or currentLimitMinutes if already below min
        val target = if (alreadyBelowOrAt) currentLimitMinutes else config.minMinutes
        return AutoReducePreview(
            currentLimitMinutes = currentLimitMinutes,
            nextReductionDate = nextDate,
            nextLimitMinutes = nextVal,
            finalTargetMinutes = target,
            alreadyAtOrBelowMinimum = alreadyBelowOrAt
        )
    }

    /**
     * Evaluates what Auto Reduce should do on [todayEpochDay].
     * [isNewDayRollover] must be true only during the midnight / first-check-of-new-day rollover
     * so reductions never apply mid-day.
     */
    fun evaluate(
        currentLimitMinutes: Int?,
        config: AutoReduceConfig,
        todayEpochDay: Long,
        isNewDayRollover: Boolean
    ): AutoReduceAction {
        if (!config.enabled || currentLimitMinutes == null) return AutoReduceAction.None
        // Never raise or modify a limit already at or below minimum
        if (currentLimitMinutes <= config.minMinutes) return AutoReduceAction.None

        val dueDay = config.nextEpochDay ?: scheduleFrom(todayEpochDay, config.frequency)
        val reduced = computeReducedValue(currentLimitMinutes, config.stepMinutes, config.minMinutes)

        // Check due reduction ONLY on day rollover (midnight or first boot of a new day)
        if (isNewDayRollover && todayEpochDay >= dueDay) {
            val nextDue = if (reduced <= config.minMinutes) {
                null // Reached minimum; no further reductions needed
            } else {
                // Advance strictly from todayEpochDay -> applies ONLY ONE step even if multiple dates were missed
                scheduleFrom(todayEpochDay, config.frequency)
            }
            return AutoReduceAction.ApplyOneStep(
                newLimitMinutes = reduced,
                nextDueEpochDay = nextDue
            )
        }

        // Day-before warning notification (can fire once during the day before due date)
        if (dueDay - todayEpochDay == 1L && config.notifiedEpochDay != dueDay) {
            return AutoReduceAction.NotifyDayBefore(
                dueEpochDay = dueDay,
                upcomingLimitMinutes = reduced
            )
        }

        return AutoReduceAction.None
    }

    fun restartScheduleAfterManualRaise(
        tomorrowEpochDay: Long,
        frequency: AutoReduceFrequency
    ): Long = tomorrowEpochDay + frequency.intervalDays
}
