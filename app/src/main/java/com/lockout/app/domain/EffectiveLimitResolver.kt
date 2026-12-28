package com.lockout.app.domain

import com.lockout.app.data.db.AppGroupEntity
import com.lockout.app.data.db.AppGroupMemberCrossRef
import com.lockout.app.data.db.AppRuleEntity
import com.lockout.app.data.db.PendingRuleChangeEntity

/**
 * Single source of truth for an app's effective limit across Today, Limits,
 * Edit All Limits, App Detail Sheet, Widget, and Lock Screen.
 */
data class EffectiveAppLimit(
    val packageName: String,
    val ownDailyLimitMinutes: Int?,
    val controllingGroupName: String?,
    val controllingGroupLimitMinutes: Int?,
    val effectiveDailyLimitMinutes: Int?,
    val effectiveRemainingMillis: Long?,
    val isLockedByTimeLimit: Boolean,
    val hasAnyRestriction: Boolean,
    val pendingDailyLimitMinutes: Int?
) {
    /**
     * Compact pill/badge text (e.g., "20m", "1h", "Off").
     */
    fun badgeLabel(): String {
        val m = effectiveDailyLimitMinutes ?: return if (hasAnyRestriction) "On" else "Off"
        return if (m >= 60 && m % 60 == 0) "${m / 60}h" else "${m}m"
    }

    /**
     * Human-readable summary showing whether the limit comes from the app or a group.
     */
    fun summaryLabel(): String {
        val m = effectiveDailyLimitMinutes
        return when {
            m != null && controllingGroupName != null -> "${m}m ($controllingGroupName)"
            m != null -> "${m}m limit"
            hasAnyRestriction -> "Restricted"
            else -> "Off"
        }
    }
}

object EffectiveLimitResolver {

    fun resolve(
        packageName: String,
        rule: AppRuleEntity?,
        groups: List<AppGroupEntity>,
        members: List<AppGroupMemberCrossRef>,
        usageByPkg: Map<String, Long>,
        pendingChange: PendingRuleChangeEntity? = null
    ): EffectiveAppLimit {
        val ownLimit = if (rule?.isEnabled == true) rule.dailyLimitMinutes else null
        val appUsedMs = usageByPkg[packageName] ?: 0L

        val membersByGroup = members.groupBy { it.groupId }
        val appGroupIds = members.filter { it.packageName == packageName }.map { it.groupId }.toSet()
        val activeGroups = groups.filter { it.isEnabled && it.groupId in appGroupIds }

        var bestLimitMin: Int? = ownLimit
        var bestRemainingMs: Long? = ownLimit?.let { it * 60_000L - appUsedMs }
        var controllingGroupName: String? = null
        var controllingGroupLimit: Int? = null

        for (grp in activeGroups) {
            val grpLimitMin = grp.sharedDailyLimitMinutes
            val grpUsedMs = membersByGroup[grp.groupId].orEmpty().sumOf { usageByPkg[it.packageName] ?: 0L }
            val grpRemainingMs = grpLimitMin * 60_000L - grpUsedMs

            if (bestRemainingMs == null || grpRemainingMs < bestRemainingMs) {
                bestRemainingMs = grpRemainingMs
                bestLimitMin = grpLimitMin
                controllingGroupName = grp.name
                controllingGroupLimit = grpLimitMin
            }
        }

        val hasOtherRestriction = (rule != null && rule.isEnabled && (
            rule.dailyOpenLimit != null ||
                rule.sessionLimitMinutes != null ||
                rule.bedtimeEnabled ||
                rule.blockedDomainsCsv.isNotBlank()
            )) || activeGroups.isNotEmpty()

        val locked = bestRemainingMs != null && bestRemainingMs <= 0L

        return EffectiveAppLimit(
            packageName = packageName,
            ownDailyLimitMinutes = ownLimit,
            controllingGroupName = controllingGroupName,
            controllingGroupLimitMinutes = controllingGroupLimit,
            effectiveDailyLimitMinutes = bestLimitMin,
            effectiveRemainingMillis = bestRemainingMs?.coerceAtLeast(0L),
            isLockedByTimeLimit = locked,
            hasAnyRestriction = bestLimitMin != null || hasOtherRestriction,
            pendingDailyLimitMinutes = pendingChange?.newDailyLimitMinutes
        )
    }

    fun resolveAll(
        packageNames: Collection<String>,
        rules: List<AppRuleEntity>,
        groups: List<AppGroupEntity>,
        members: List<AppGroupMemberCrossRef>,
        usageByPkg: Map<String, Long>,
        pendingChanges: List<PendingRuleChangeEntity> = emptyList()
    ): Map<String, EffectiveAppLimit> {
        val rulesByPkg = rules.associateBy { it.packageName }
        val pendingByPkg = pendingChanges.associateBy { it.packageName }
        return packageNames.associateWith { pkg ->
            resolve(
                packageName = pkg,
                rule = rulesByPkg[pkg],
                groups = groups,
                members = members,
                usageByPkg = usageByPkg,
                pendingChange = pendingByPkg[pkg]
            )
        }
    }
}
