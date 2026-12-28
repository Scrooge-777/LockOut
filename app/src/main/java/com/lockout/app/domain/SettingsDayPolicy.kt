package com.lockout.app.domain

import com.lockout.app.data.db.AppGroupEntity
import com.lockout.app.data.db.AppRuleEntity
import java.time.DayOfWeek
import java.time.LocalDate

enum class RuleChangeDecision {
    APPLY_NOW,               // Adding a new limit or tightening an existing limit
    QUEUE_FOR_TOMORROW,      // Loosening or removing a limit on Settings Day
    BLOCKED_NOT_SETTINGS_DAY // Loosening or removing outside Settings Day
}

object SettingsDayPolicy {
    fun isSettingsDay(today: LocalDate, settingsDay: DayOfWeek): Boolean {
        return today.dayOfWeek == settingsDay
    }

    fun isBackupRestoreAllowed(today: LocalDate, settingsDay: DayOfWeek): Boolean {
        return isSettingsDay(today, settingsDay)
    }

    fun evaluateRuleChange(
        existing: AppRuleEntity?,
        proposed: AppRuleEntity,
        today: LocalDate,
        settingsDay: DayOfWeek
    ): RuleChangeDecision {
        if (existing == null) return RuleChangeDecision.APPLY_NOW

        val isLoosening = isRuleLooser(existing, proposed)
        if (!isLoosening) return RuleChangeDecision.APPLY_NOW

        return if (isSettingsDay(today, settingsDay)) {
            RuleChangeDecision.QUEUE_FOR_TOMORROW
        } else {
            RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY
        }
    }

    /**
     * Returns true if [proposed] is more permissive than [existing] on any active restriction,
     * including daily time, open limit, session, cooldown, bedtime, domains, and Auto Reduce.
     */
    fun isRuleLooser(existing: AppRuleEntity, proposed: AppRuleEntity): Boolean {
        if (existing.isEnabled && !proposed.isEnabled) return true

        if (isLimitLooser(existing.dailyLimitMinutes, proposed.dailyLimitMinutes)) return true
        if (isLimitLooser(existing.dailyOpenLimit, proposed.dailyOpenLimit)) return true
        if (isLimitLooser(existing.sessionLimitMinutes, proposed.sessionLimitMinutes)) return true

        // Reducing cooldown duration makes the restriction looser
        if (existing.sessionCooldownMinutes != null) {
            if (proposed.sessionCooldownMinutes == null || proposed.sessionCooldownMinutes < existing.sessionCooldownMinutes) {
                return true
            }
        }
        if (existing.bedtimeEnabled && !proposed.bedtimeEnabled) return true

        // Removing blocked domains is loosening
        val oldDomains = DomainMatcher.parseDomains(existing.blockedDomainsCsv).toSet()
        val newDomains = DomainMatcher.parseDomains(proposed.blockedDomainsCsv).toSet()
        if (!newDomains.containsAll(oldDomains)) return true

        // Loosening Auto Reduce (disabling, smaller step, higher minimum, slower frequency)
        if (isAutoReduceLooser(
                oldEnabled = existing.autoReduceEnabled,
                oldStep = existing.autoReduceStepMinutes,
                oldFreq = AutoReduceFrequency.fromString(existing.autoReduceFrequency),
                oldMin = existing.autoReduceMinMinutes,
                newEnabled = proposed.autoReduceEnabled,
                newStep = proposed.autoReduceStepMinutes,
                newFreq = AutoReduceFrequency.fromString(proposed.autoReduceFrequency),
                newMin = proposed.autoReduceMinMinutes
            )
        ) {
            return true
        }

        return false
    }

    fun isGroupLooser(
        existing: AppGroupEntity,
        proposed: AppGroupEntity,
        existingMembers: Set<String>,
        proposedMembers: Set<String>
    ): Boolean {
        if (existing.isEnabled && !proposed.isEnabled) return true
        if (proposed.sharedDailyLimitMinutes > existing.sharedDailyLimitMinutes) return true
        if (!proposedMembers.containsAll(existingMembers)) return true
        return isAutoReduceLooser(
            oldEnabled = existing.autoReduceEnabled,
            oldStep = existing.autoReduceStepMinutes,
            oldFreq = AutoReduceFrequency.fromString(existing.autoReduceFrequency),
            oldMin = existing.autoReduceMinMinutes,
            newEnabled = proposed.autoReduceEnabled,
            newStep = proposed.autoReduceStepMinutes,
            newFreq = AutoReduceFrequency.fromString(proposed.autoReduceFrequency),
            newMin = proposed.autoReduceMinMinutes
        )
    }

    fun isAutoReduceLooser(
        oldEnabled: Boolean,
        oldStep: Int,
        oldFreq: AutoReduceFrequency,
        oldMin: Int,
        newEnabled: Boolean,
        newStep: Int,
        newFreq: AutoReduceFrequency,
        newMin: Int
    ): Boolean {
        if (!oldEnabled) return false
        if (!newEnabled) return true
        if (newStep < oldStep) return true
        if (newMin > oldMin) return true
        if (oldFreq == AutoReduceFrequency.DAILY && newFreq == AutoReduceFrequency.WEEKLY) return true
        return false
    }

    private fun isLimitLooser(oldLimit: Int?, newLimit: Int?): Boolean {
        if (oldLimit == null) return false
        if (newLimit == null) return true // Removing a limit is loosening
        return newLimit > oldLimit
    }
}
