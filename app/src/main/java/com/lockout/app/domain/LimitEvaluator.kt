package com.lockout.app.domain

import com.lockout.app.data.db.AppGroupEntity
import com.lockout.app.data.db.AppRuleEntity
import com.lockout.app.data.db.DailyPassEntity
import com.lockout.app.data.db.SessionStateEntity

enum class LockReason {
    DAILY_TIME_LIMIT,
    GROUP_TIME_LIMIT,
    DAILY_OPEN_LIMIT,
    SESSION_COOLDOWN,
    BEDTIME
}

sealed class LockEvaluation {
    data class Allowed(
        val minRemainingMillis: Long? = null
    ) : LockEvaluation()

    data class Locked(
        val reason: LockReason,
        val detailMessage: String,
        val unlockInfo: String,
        val todayUsageMillis: Long,
        val canUsePass: Boolean,
        val unlockTargetElapsedMs: Long? = null,
        val unlockWindowMs: Long? = null
    ) : LockEvaluation()
}

data class GroupUsageInput(
    val group: AppGroupEntity,
    val totalGroupUsageMillis: Long
)

object LimitEvaluator {
    const val PASS_DURATION_MS = 15 * 60_000L

    fun isBedtimeNow(minuteOfDay: Int, startMinute: Int, endMinute: Int): Boolean {
        return if (startMinute <= endMinute) {
            minuteOfDay in startMinute until endMinute
        } else {
            // Overnight e.g. 22:00 (1320) -> 07:00 (420)
            minuteOfDay >= startMinute || minuteOfDay < endMinute
        }
    }

    fun evaluate(
        rule: AppRuleEntity?,
        todayUsageMillis: Long,
        todayOpenCount: Int,
        groups: List<GroupUsageInput>,
        sessionState: SessionStateEntity?,
        todayPass: DailyPassEntity?,
        bedtimeGlobalEnabled: Boolean,
        bedtimeStartMinute: Int,
        bedtimeEndMinute: Int,
        currentMinuteOfDay: Int,
        elapsedNowMs: Long,
        isNeverLock: Boolean,
        debugUnlocked: Boolean
    ): LockEvaluation {
        if (isNeverLock || debugUnlocked) {
            return LockEvaluation.Allowed()
        }

        // 1. Bedtime check (pass is NOT usable during bedtime)
        if (rule != null && rule.isEnabled && rule.bedtimeEnabled && bedtimeGlobalEnabled) {
            if (isBedtimeNow(currentMinuteOfDay, bedtimeStartMinute, bedtimeEndMinute)) {
                val endH = bedtimeEndMinute / 60
                val endM = bedtimeEndMinute % 60
                return LockEvaluation.Locked(
                    reason = LockReason.BEDTIME,
                    detailMessage = "Bedtime block active",
                    unlockInfo = String.format("Unlocks at %02d:%02d", endH, endM),
                    todayUsageMillis = todayUsageMillis,
                    canUsePass = false
                )
            }
        }

        // 2. Active 15-minute pass overrides time/open/session limits (outside bedtime).
        // Check elapsedNowMs >= grantedAtElapsedMs so a reboot never extends a pass indefinitely.
        if (todayPass != null &&
            elapsedNowMs >= todayPass.grantedAtElapsedMs &&
            elapsedNowMs < todayPass.expiresAtElapsedMs
        ) {
            val left = todayPass.expiresAtElapsedMs - elapsedNowMs
            return LockEvaluation.Allowed(minRemainingMillis = left)
        }

        val passAlreadyUsedToday = todayPass != null
        val canUsePass = !passAlreadyUsedToday

        val remainingCandidates = mutableListOf<Long>()

        // 3. Per-app daily time limit
        if (rule != null && rule.isEnabled && rule.dailyLimitMinutes != null) {
            val limitMs = rule.dailyLimitMinutes * 60_000L
            val rem = limitMs - todayUsageMillis
            if (rem <= 0L) {
                return LockEvaluation.Locked(
                    reason = LockReason.DAILY_TIME_LIMIT,
                    detailMessage = "Daily time limit reached (${rule.dailyLimitMinutes}m)",
                    unlockInfo = "Unlocks at midnight",
                    todayUsageMillis = todayUsageMillis,
                    canUsePass = canUsePass
                )
            }
            remainingCandidates.add(rem)
        }

        // 4. Shared group limits ("whichever runs out first")
        for (groupInput in groups) {
            if (!groupInput.group.isEnabled) continue
            val limitMs = groupInput.group.sharedDailyLimitMinutes * 60_000L
            val rem = limitMs - groupInput.totalGroupUsageMillis
            if (rem <= 0L) {
                return LockEvaluation.Locked(
                    reason = LockReason.GROUP_TIME_LIMIT,
                    detailMessage = "Group \"${groupInput.group.name}\" limit reached (${groupInput.group.sharedDailyLimitMinutes}m)",
                    unlockInfo = "Unlocks at midnight",
                    todayUsageMillis = todayUsageMillis,
                    canUsePass = canUsePass
                )
            }
            remainingCandidates.add(rem)
        }

        // 5. Daily open limit
        if (rule != null && rule.isEnabled && rule.dailyOpenLimit != null) {
            if (todayOpenCount >= rule.dailyOpenLimit) {
                return LockEvaluation.Locked(
                    reason = LockReason.DAILY_OPEN_LIMIT,
                    detailMessage = "Daily open limit reached (${rule.dailyOpenLimit} opens)",
                    unlockInfo = "Unlocks at midnight",
                    todayUsageMillis = todayUsageMillis,
                    canUsePass = canUsePass
                )
            }
        }

        // 6. Per-sitting (session) cooldown & sitting limit
        if (rule != null && rule.isEnabled && rule.sessionLimitMinutes != null && sessionState != null) {
            if (sessionState.cooldownUntilElapsedMs > elapsedNowMs) {
                val leftMs = (sessionState.cooldownUntilElapsedMs - elapsedNowMs).coerceAtLeast(0L)
                val leftMin = (leftMs / 60_000L) + 1L
                return LockEvaluation.Locked(
                    reason = LockReason.SESSION_COOLDOWN,
                    detailMessage = "Session cooldown active",
                    unlockInfo = "Unlocks in ${leftMin}m",
                    todayUsageMillis = todayUsageMillis,
                    canUsePass = canUsePass,
                    unlockTargetElapsedMs = sessionState.cooldownUntilElapsedMs,
                    unlockWindowMs = (rule.sessionCooldownMinutes ?: 10) * 60_000L
                )
            }
            val sittingLimitMs = rule.sessionLimitMinutes * 60_000L
            val activeSittingMs = if (sessionState.sittingStartElapsedMs > 0L) {
                sessionState.accumulatedSittingMs + (elapsedNowMs - sessionState.sittingStartElapsedMs).coerceAtLeast(0L)
            } else {
                sessionState.accumulatedSittingMs
            }
            val rem = sittingLimitMs - activeSittingMs
            if (rem <= 0L) {
                val cdMin = rule.sessionCooldownMinutes ?: 10
                return LockEvaluation.Locked(
                    reason = LockReason.SESSION_COOLDOWN,
                    detailMessage = "Sitting limit reached (${rule.sessionLimitMinutes}m)",
                    unlockInfo = "Cooldown: ${cdMin}m",
                    todayUsageMillis = todayUsageMillis,
                    canUsePass = canUsePass
                )
            }
            remainingCandidates.add(rem)
        }

        return LockEvaluation.Allowed(minRemainingMillis = remainingCandidates.minOrNull())
    }
}
