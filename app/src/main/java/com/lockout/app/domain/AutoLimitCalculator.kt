package com.lockout.app.domain

import kotlin.math.max
import kotlin.math.roundToInt

data class AutoLimitSuggestion(
    val dailyLimitMinutes: Int,
    val sessionLimitMinutes: Int,
    val sessionCooldownMinutes: Int
)

object AutoLimitCalculator {
    /**
     * Computes a reduced daily limit and automatic per-sitting + cooldown from average daily screen time.
     * Minimum daily limit is 5 minutes; minimum sitting is 5 minutes; minimum cooldown is 5 minutes.
     */
    fun compute(averageDailyMillis: Long, cutPercent: Int): AutoLimitSuggestion? {
        val avgMinutes = (averageDailyMillis / 60_000.0)
        if (avgMinutes < 5.0) return null

        val clampedCut = cutPercent.coerceIn(5, 80)
        val newDaily = max(5, (avgMinutes * (100 - clampedCut) / 100.0).roundToInt())

        // Per-sitting limit: ~25% of daily limit, clamped [5, 30] min
        val sessionMin = (newDaily * 0.25).roundToInt().coerceIn(5, 30)
        // Cooldown: ~50% of sitting limit, clamped [5, 20] min
        val cooldownMin = (sessionMin * 0.5).roundToInt().coerceIn(5, 20)

        return AutoLimitSuggestion(
            dailyLimitMinutes = newDaily,
            sessionLimitMinutes = sessionMin,
            sessionCooldownMinutes = cooldownMin
        )
    }

    fun isIncrease(currentLimitMinutes: Int?, newLimitMinutes: Int): Boolean {
        if (currentLimitMinutes == null) return false
        return newLimitMinutes > currentLimitMinutes
    }
}
