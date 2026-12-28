package com.lockout.app.domain

import android.content.Context
import android.os.SystemClock
import com.lockout.app.BuildConfig
import com.lockout.app.data.db.AppGroupEntity
import com.lockout.app.data.db.AppRuleEntity
import com.lockout.app.data.db.DailyPassEntity
import com.lockout.app.data.db.DailyStatsEntity
import com.lockout.app.data.db.LimitHistoryEntity
import com.lockout.app.data.db.LockOutDatabase
import com.lockout.app.data.db.PendingGroupChangeEntity
import com.lockout.app.data.db.PendingRuleChangeEntity
import com.lockout.app.data.db.SessionStateEntity
import com.lockout.app.data.prefs.AppPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

class LockOutEngine(
    private val context: Context,
    private val db: LockOutDatabase,
    private val prefs: AppPrefs,
    private val clockGuard: ClockTamperGuard,
    private val usageTracker: UsageTracker
) {
    private val pauseGraceUntilElapsed = java.util.concurrent.ConcurrentHashMap<String, Long>()
    @Volatile
    private var cachedDomainRules: List<AppRuleEntity>? = null
    @Volatile
    private var cachedDomainRulesAtMs: Long = 0L

    fun invalidateRuleCaches() {
        cachedDomainRules = null
        cachedDomainRulesAtMs = 0L
    }

    fun allowAfterPause(packageName: String, durationMinutes: Int = 5) {
        pauseGraceUntilElapsed[packageName] = SystemClock.elapsedRealtime() + durationMinutes * 60_000L
    }

    suspend fun shouldShowPauseBeforeOpen(packageName: String): Boolean = withContext(Dispatchers.IO) {
        if (!prefs.pauseBeforeOpenEnabled) return@withContext false
        if (isDebugUnlockedNow() || NeverLockAllowlist.isNeverLock(context, packageName)) return@withContext false
        val grace = pauseGraceUntilElapsed[packageName] ?: 0L
        if (SystemClock.elapsedRealtime() < grace) return@withContext false
        val rule = db.appRuleDao().getByPackage(packageName) ?: return@withContext false
        rule.isEnabled && (rule.dailyLimitMinutes != null || rule.dailyOpenLimit != null || rule.sessionLimitMinutes != null)
    }

    fun isDebugUnlockedNow(): Boolean {
        if (!BuildConfig.DEBUG) return false
        return SystemClock.elapsedRealtime() < prefs.debugUnlockAllUntilElapsedMs
    }

    fun debugUnlockRemainingMillis(): Long {
        if (!BuildConfig.DEBUG) return 0L
        return LiveTimerMath.debugUnlockRemainingMillis(
            untilElapsedMs = prefs.debugUnlockAllUntilElapsedMs,
            nowElapsedMs = SystemClock.elapsedRealtime()
        )
    }

    fun triggerDebugUnlockAll(minutes: Int = 30) {
        if (!BuildConfig.DEBUG) return
        prefs.debugUnlockAllUntilElapsedMs = SystemClock.elapsedRealtime() + minutes * 60_000L
    }

    fun clearDebugUnlockAll() {
        prefs.debugUnlockAllUntilElapsedMs = 0L
    }

    /**
     * TEMPORARY (debug builds only): immediately removes an app's rule, pending change,
     * and group memberships while keeping usage history intact. Listed in CLEANUP_LIST.md.
     */
    suspend fun tempForceRemoveApp(packageName: String) = withContext(Dispatchers.IO) {
        if (!BuildConfig.DEBUG) return@withContext
        db.appRuleDao().deleteByPackage(packageName)
        db.pendingChangeDao().deleteRuleChange(packageName)
        db.appGroupDao().removePackageFromAllGroups(packageName)
        invalidateRuleCaches()
    }

    suspend fun onTickRolloverAndAutoLimits() = withContext(Dispatchers.IO) {
        val epochDay = clockGuard.currentEpochDay()
        val isNewDayRollover = prefs.lastAutoReduceRolloverEpochDay != epochDay

        // 1. Apply due pending rule changes (looser limits / manual raises queued for today)
        val dueRules = db.pendingChangeDao().getDueRuleChanges(epochDay)
        for (pending in dueRules) {
            val existing = db.appRuleDao().getByPackage(pending.packageName)
            if (existing != null) {
                val freq = AutoReduceFrequency.fromString(existing.autoReduceFrequency)
                val wasManualRaise = pending.newDailyLimitMinutes != null &&
                    existing.dailyLimitMinutes != null &&
                    pending.newDailyLimitMinutes > existing.dailyLimitMinutes
                val nextDue = if (existing.autoReduceEnabled && wasManualRaise) {
                    AutoReduceEngine.scheduleFrom(epochDay, freq)
                } else {
                    existing.autoReduceNextEpochDay
                }
                db.appRuleDao().upsert(
                    existing.copy(
                        dailyLimitMinutes = pending.newDailyLimitMinutes,
                        dailyOpenLimit = pending.newDailyOpenLimit,
                        sessionLimitMinutes = pending.newSessionLimitMinutes,
                        sessionCooldownMinutes = pending.newSessionCooldownMinutes,
                        bedtimeEnabled = pending.newBedtimeEnabled,
                        isEnabled = pending.newIsEnabled,
                        autoReduceNextEpochDay = nextDue,
                        autoReduceNotifiedEpochDay = if (wasManualRaise) null else existing.autoReduceNotifiedEpochDay,
                        updatedAtEpochMs = System.currentTimeMillis()
                    )
                )
                if (pending.newDailyLimitMinutes != null && pending.newDailyLimitMinutes != existing.dailyLimitMinutes) {
                    db.limitHistoryDao().insert(
                        LimitHistoryEntity(
                            targetType = "APP",
                            targetKey = existing.packageName,
                            epochDay = epochDay,
                            limitMinutes = pending.newDailyLimitMinutes,
                            source = "MANUAL"
                        )
                    )
                }
            }
            db.pendingChangeDao().deleteRuleChange(pending.packageName)
        }

        val dueGroups = db.pendingChangeDao().getDueGroupChanges(epochDay)
        for (pg in dueGroups) {
            if (pg.deleteGroup) {
                db.appGroupDao().clearMembersForGroup(pg.groupId)
                db.appGroupDao().deleteGroup(pg.groupId)
            } else {
                val grp = db.appGroupDao().getGroups().firstOrNull { it.groupId == pg.groupId }
                if (grp != null) {
                    val freq = AutoReduceFrequency.fromString(grp.autoReduceFrequency)
                    val wasRaise = pg.newSharedDailyLimitMinutes > grp.sharedDailyLimitMinutes
                    val nextDue = if (grp.autoReduceEnabled && wasRaise) {
                        AutoReduceEngine.scheduleFrom(epochDay, freq)
                    } else {
                        grp.autoReduceNextEpochDay
                    }
                    db.appGroupDao().upsertGroup(
                        grp.copy(
                            sharedDailyLimitMinutes = pg.newSharedDailyLimitMinutes,
                            isEnabled = pg.newIsEnabled,
                            autoReduceNextEpochDay = nextDue,
                            autoReduceNotifiedEpochDay = if (wasRaise) null else grp.autoReduceNotifiedEpochDay
                        )
                    )
                    if (pg.newSharedDailyLimitMinutes != grp.sharedDailyLimitMinutes) {
                        db.limitHistoryDao().insert(
                            LimitHistoryEntity(
                                targetType = "GROUP",
                                targetKey = grp.groupId.toString(),
                                epochDay = epochDay,
                                limitMinutes = pg.newSharedDailyLimitMinutes,
                                source = "MANUAL"
                            )
                        )
                    }
                }
            }
            db.pendingChangeDao().deleteGroupChange(pg.groupId)
        }

        // 2. Per-app and per-group Auto Reduce (midnight/rollover only for apply; once/day for day-before notify)
        runPerAppAndGroupAutoReduce(epochDay, isNewDayRollover)

        if (isNewDayRollover) {
            prefs.lastAutoReduceRolloverEpochDay = epochDay
            invalidateRuleCaches()
        }

        // 3. Reset stale session_state from previous days
        for (st in db.sessionStateDao().getAll()) {
            if (st.epochDay < epochDay) {
                db.sessionStateDao().upsert(
                    SessionStateEntity(
                        packageName = st.packageName,
                        epochDay = epochDay
                    )
                )
            }
        }
    }

    private suspend fun runPerAppAndGroupAutoReduce(todayEpochDay: Long, isNewDayRollover: Boolean) {
        // Apps
        for (rule in db.appRuleDao().getAll()) {
            if (!rule.isEnabled || !rule.autoReduceEnabled || rule.dailyLimitMinutes == null) continue
            if (NeverLockAllowlist.isNeverLock(context, rule.packageName)) continue

            val config = AutoReduceConfig(
                enabled = true,
                stepMinutes = rule.autoReduceStepMinutes,
                frequency = AutoReduceFrequency.fromString(rule.autoReduceFrequency),
                minMinutes = rule.autoReduceMinMinutes,
                nextEpochDay = rule.autoReduceNextEpochDay,
                notifiedEpochDay = rule.autoReduceNotifiedEpochDay
            )
            when (val action = AutoReduceEngine.evaluate(rule.dailyLimitMinutes, config, todayEpochDay, isNewDayRollover)) {
                is AutoReduceAction.ApplyOneStep -> {
                    db.appRuleDao().upsert(
                        rule.copy(
                            dailyLimitMinutes = action.newLimitMinutes,
                            autoReduceNextEpochDay = action.nextDueEpochDay,
                            autoReduceNotifiedEpochDay = null,
                            updatedAtEpochMs = System.currentTimeMillis()
                        )
                    )
                    db.limitHistoryDao().insert(
                        LimitHistoryEntity(
                            targetType = "APP",
                            targetKey = rule.packageName,
                            epochDay = todayEpochDay,
                            limitMinutes = action.newLimitMinutes,
                            source = "AUTO_REDUCE"
                        )
                    )
                }
                is AutoReduceAction.NotifyDayBefore -> {
                    NotificationHelper.showAutoReduceTomorrow(
                        context = context,
                        name = rule.appLabel,
                        newLimitMinutes = action.upcomingLimitMinutes,
                        key = "app_${rule.packageName}"
                    )
                    db.appRuleDao().upsert(rule.copy(autoReduceNotifiedEpochDay = action.dueEpochDay))
                }
                AutoReduceAction.None -> Unit
            }
        }

        // Groups
        for (grp in db.appGroupDao().getGroups()) {
            if (!grp.isEnabled || !grp.autoReduceEnabled) continue
            val config = AutoReduceConfig(
                enabled = true,
                stepMinutes = grp.autoReduceStepMinutes,
                frequency = AutoReduceFrequency.fromString(grp.autoReduceFrequency),
                minMinutes = grp.autoReduceMinMinutes,
                nextEpochDay = grp.autoReduceNextEpochDay,
                notifiedEpochDay = grp.autoReduceNotifiedEpochDay
            )
            when (val action = AutoReduceEngine.evaluate(grp.sharedDailyLimitMinutes, config, todayEpochDay, isNewDayRollover)) {
                is AutoReduceAction.ApplyOneStep -> {
                    db.appGroupDao().upsertGroup(
                        grp.copy(
                            sharedDailyLimitMinutes = action.newLimitMinutes,
                            autoReduceNextEpochDay = action.nextDueEpochDay,
                            autoReduceNotifiedEpochDay = null
                        )
                    )
                    db.limitHistoryDao().insert(
                        LimitHistoryEntity(
                            targetType = "GROUP",
                            targetKey = grp.groupId.toString(),
                            epochDay = todayEpochDay,
                            limitMinutes = action.newLimitMinutes,
                            source = "AUTO_REDUCE"
                        )
                    )
                }
                is AutoReduceAction.NotifyDayBefore -> {
                    NotificationHelper.showAutoReduceTomorrow(
                        context = context,
                        name = grp.name,
                        newLimitMinutes = action.upcomingLimitMinutes,
                        key = "grp_${grp.groupId}"
                    )
                    db.appGroupDao().upsertGroup(grp.copy(autoReduceNotifiedEpochDay = action.dueEpochDay))
                }
                AutoReduceAction.None -> Unit
            }
        }
    }

    private suspend fun runAutoLimits(todayEpochDay: Long) {
        val history = db.dailyUsageDao().getSince(todayEpochDay - 7L)
            .filter { it.epochDay < todayEpochDay }
            .groupBy { it.packageName }

        val cutPct = prefs.autoLimitCutPercent
        val rules = db.appRuleDao().getAll()

        for (rule in rules) {
            if (!rule.isEnabled || rule.autoReduceEnabled) continue
            if (NeverLockAllowlist.isNeverLock(context, rule.packageName)) continue
            val pkgHistory = history[rule.packageName].orEmpty()
            if (pkgHistory.isEmpty()) continue
            val avgMs = pkgHistory.sumOf { it.foregroundMillis } / pkgHistory.size
            val suggestion = AutoLimitCalculator.compute(avgMs, cutPct) ?: continue

            if (AutoLimitCalculator.isIncrease(rule.dailyLimitMinutes, suggestion.dailyLimitMinutes)) {
                // Automatic increases wait until the next day
                db.pendingChangeDao().upsertRuleChange(
                    PendingRuleChangeEntity(
                        packageName = rule.packageName,
                        newDailyLimitMinutes = suggestion.dailyLimitMinutes,
                        newDailyOpenLimit = rule.dailyOpenLimit,
                        newSessionLimitMinutes = suggestion.sessionLimitMinutes,
                        newSessionCooldownMinutes = suggestion.sessionCooldownMinutes,
                        newBedtimeEnabled = rule.bedtimeEnabled,
                        newIsEnabled = rule.isEnabled,
                        effectiveEpochDay = todayEpochDay + 1L
                    )
                )
            } else {
                // Decreases apply immediately without asking
                db.appRuleDao().upsert(
                    rule.copy(
                        dailyLimitMinutes = suggestion.dailyLimitMinutes,
                        sessionLimitMinutes = suggestion.sessionLimitMinutes,
                        sessionCooldownMinutes = suggestion.sessionCooldownMinutes,
                        updatedAtEpochMs = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    suspend fun evaluatePackage(packageName: String): LockEvaluation = withContext(Dispatchers.IO) {
        val epochDay = clockGuard.currentEpochDay()
        val elapsedNow = SystemClock.elapsedRealtime()
        val isNeverLock = NeverLockAllowlist.isNeverLock(context, packageName)
        val debugUnlocked = isDebugUnlockedNow()

        if (isNeverLock || debugUnlocked) {
            return@withContext LockEvaluation.Allowed()
        }

        val rule = db.appRuleDao().getByPackage(packageName)
        val todayUsageList = db.dailyUsageDao().getForDay(epochDay)
        val usageMap = todayUsageList.associateBy { it.packageName }
        val appUsage = usageMap[packageName]

        // Build group inputs for this package
        val memberGroupIds = db.appGroupDao().getGroupIdsForPackage(packageName).toSet()
        val allGroups = db.appGroupDao().getGroups().filter { it.groupId in memberGroupIds }
        val allMembers = db.appGroupDao().getAllMembers().groupBy { it.groupId }

        val groupInputs = allGroups.map { grp ->
            val pkgs = allMembers[grp.groupId].orEmpty().map { it.packageName }
            val sumMs = pkgs.sumOf { p -> usageMap[p]?.foregroundMillis ?: 0L }
            GroupUsageInput(grp, sumMs)
        }

        val sessionState = db.sessionStateDao().get(packageName)
        val pass = db.dailyPassDao().getPass(epochDay, packageName)

        LimitEvaluator.evaluate(
            rule = rule,
            todayUsageMillis = appUsage?.foregroundMillis ?: 0L,
            todayOpenCount = appUsage?.openCount ?: 0,
            groups = groupInputs,
            sessionState = sessionState,
            todayPass = pass,
            bedtimeGlobalEnabled = prefs.bedtimeEnabled,
            bedtimeStartMinute = prefs.bedtimeStartMinute,
            bedtimeEndMinute = prefs.bedtimeEndMinute,
            currentMinuteOfDay = clockGuard.currentMinuteOfDay(),
            elapsedNowMs = elapsedNow,
            isNeverLock = false,
            debugUnlocked = false
        )
    }

    /**
     * Checks if any locked app matches a domain visited in Chrome or Brave.
     * Returns the packageName of the locked app that owns the domain, or null.
     */
    suspend fun findLockedAppForDomain(rawUrl: String): String? = withContext(Dispatchers.IO) {
        val now = SystemClock.elapsedRealtime()
        val rules = cachedDomainRules?.takeIf { now - cachedDomainRulesAtMs < 15_000L }
            ?: db.appRuleDao().getAll()
                .filter { it.isEnabled && it.blockedDomainsCsv.isNotBlank() }
                .also {
                    cachedDomainRules = it
                    cachedDomainRulesAtMs = now
                }
        for (rule in rules) {
            if (DomainMatcher.matchesAny(rawUrl, rule.blockedDomainsCsv)) {
                val eval = evaluatePackage(rule.packageName)
                if (eval is LockEvaluation.Locked) {
                    return@withContext rule.packageName
                }
            }
        }
        null
    }

    suspend fun isCurrentlyLocked(packageName: String): Boolean {
        return evaluatePackage(packageName) is LockEvaluation.Locked
    }

    suspend fun grant15MinutePass(packageName: String): Boolean = withContext(Dispatchers.IO) {
        val eval = evaluatePackage(packageName)
        if (eval !is LockEvaluation.Locked || !eval.canUsePass) return@withContext false

        val epochDay = clockGuard.currentEpochDay()
        val existing = db.dailyPassDao().getPass(epochDay, packageName)
        if (existing != null) return@withContext false

        val now = SystemClock.elapsedRealtime()
        db.dailyPassDao().upsert(
            DailyPassEntity(
                epochDay = epochDay,
                packageName = packageName,
                grantedAtElapsedMs = now,
                expiresAtElapsedMs = now + LimitEvaluator.PASS_DURATION_MS
            )
        )
        true
    }

    suspend fun updateSessionAndWarnings(activePackage: String?) = withContext(Dispatchers.IO) {
        val epochDay = clockGuard.currentEpochDay()
        val now = SystemClock.elapsedRealtime()
        val allStates = db.sessionStateDao().getAll()

        // Pause any previously active sitting that is no longer foreground
        for (st in allStates) {
            if (st.packageName != activePackage && st.sittingStartElapsedMs > 0L) {
                val delta = (now - st.sittingStartElapsedMs).coerceAtLeast(0L)
                db.sessionStateDao().upsert(
                    st.copy(
                        sittingStartElapsedMs = 0L,
                        accumulatedSittingMs = st.accumulatedSittingMs + delta
                    )
                )
            }
        }

        if (activePackage == null) return@withContext
        val rule = db.appRuleDao().getByPackage(activePackage) ?: return@withContext
        if (!rule.isEnabled) return@withContext

        var st = db.sessionStateDao().get(activePackage)
            ?: SessionStateEntity(packageName = activePackage, epochDay = epochDay)

        if (st.epochDay != epochDay) {
            st = SessionStateEntity(packageName = activePackage, epochDay = epochDay)
        }

        if (st.sittingStartElapsedMs == 0L && st.cooldownUntilElapsedMs <= now) {
            st = st.copy(sittingStartElapsedMs = now)
            db.sessionStateDao().upsert(st)
        }

        // Check if sitting limit just expired -> start cooldown
        if (rule.sessionLimitMinutes != null && st.sittingStartElapsedMs > 0L) {
            val activeSittingMs = st.accumulatedSittingMs + (now - st.sittingStartElapsedMs).coerceAtLeast(0L)
            if (activeSittingMs >= rule.sessionLimitMinutes * 60_000L && st.cooldownUntilElapsedMs <= now) {
                val cooldownMs = (rule.sessionCooldownMinutes ?: 10) * 60_000L
                st = st.copy(
                    sittingStartElapsedMs = 0L,
                    accumulatedSittingMs = 0L,
                    cooldownUntilElapsedMs = now + cooldownMs
                )
                db.sessionStateDao().upsert(st)
            }
        }

        // 5-min and 1-min warning notifications (no ongoing notification)
        val eval = evaluatePackage(activePackage)
        if (eval is LockEvaluation.Allowed && eval.minRemainingMillis != null) {
            val secsLeft = eval.minRemainingMillis / 1000L
            val freshSt = db.sessionStateDao().get(activePackage) ?: st
            if (secsLeft in 61L..300L && freshSt.lastWarningMinutesSent > 5) {
                NotificationHelper.showTimeWarning(context, rule.appLabel, 5, activePackage)
                db.sessionStateDao().upsert(freshSt.copy(lastWarningMinutesSent = 5))
            } else if (secsLeft in 1L..60L && freshSt.lastWarningMinutesSent > 1) {
                NotificationHelper.showTimeWarning(context, rule.appLabel, 1, activePackage)
                db.sessionStateDao().upsert(freshSt.copy(lastWarningMinutesSent = 1))
            }
        }
    }

    suspend fun saveRuleWithPolicy(
        proposed: AppRuleEntity
    ): RuleChangeDecision = withContext(Dispatchers.IO) {
        val epochDay = clockGuard.currentEpochDay()
        val today = LocalDate.ofEpochDay(epochDay)
        val existing = db.appRuleDao().getByPackage(proposed.packageName)
        val decision = SettingsDayPolicy.evaluateRuleChange(
            existing = existing,
            proposed = proposed,
            today = today,
            settingsDay = prefs.settingsDayOfWeek
        )
        when (decision) {
            RuleChangeDecision.APPLY_NOW -> {
                val freq = AutoReduceFrequency.fromString(proposed.autoReduceFrequency)
                val nextDue = if (proposed.autoReduceEnabled && proposed.dailyLimitMinutes != null) {
                    if (existing?.autoReduceEnabled == true && existing.autoReduceFrequency == proposed.autoReduceFrequency && existing.autoReduceNextEpochDay != null) {
                        existing.autoReduceNextEpochDay
                    } else {
                        AutoReduceEngine.scheduleFrom(epochDay, freq)
                    }
                } else {
                    null
                }
                val finalRule = proposed.copy(autoReduceNextEpochDay = nextDue)
                db.appRuleDao().upsert(finalRule)
                db.pendingChangeDao().deleteRuleChange(proposed.packageName)
                invalidateRuleCaches()
                if (finalRule.dailyLimitMinutes != null && finalRule.dailyLimitMinutes != existing?.dailyLimitMinutes) {
                    db.limitHistoryDao().insert(
                        LimitHistoryEntity(
                            targetType = "APP",
                            targetKey = finalRule.packageName,
                            epochDay = epochDay,
                            limitMinutes = finalRule.dailyLimitMinutes,
                            source = "MANUAL"
                        )
                    )
                }
            }
            RuleChangeDecision.QUEUE_FOR_TOMORROW -> {
                // Save Auto Reduce config updates immediately while queuing the looser limit for tomorrow
                if (existing != null) {
                    val freq = AutoReduceFrequency.fromString(proposed.autoReduceFrequency)
                    val restartedDue = if (proposed.autoReduceEnabled) {
                        AutoReduceEngine.restartScheduleAfterManualRaise(epochDay + 1L, freq)
                    } else {
                        null
                    }
                    db.appRuleDao().upsert(
                        existing.copy(
                            autoReduceEnabled = proposed.autoReduceEnabled,
                            autoReduceStepMinutes = proposed.autoReduceStepMinutes,
                            autoReduceFrequency = proposed.autoReduceFrequency,
                            autoReduceMinMinutes = proposed.autoReduceMinMinutes,
                            autoReduceNextEpochDay = restartedDue,
                            autoReduceNotifiedEpochDay = null
                        )
                    )
                }
                db.pendingChangeDao().upsertRuleChange(
                    PendingRuleChangeEntity(
                        packageName = proposed.packageName,
                        newDailyLimitMinutes = proposed.dailyLimitMinutes,
                        newDailyOpenLimit = proposed.dailyOpenLimit,
                        newSessionLimitMinutes = proposed.sessionLimitMinutes,
                        newSessionCooldownMinutes = proposed.sessionCooldownMinutes,
                        newBedtimeEnabled = proposed.bedtimeEnabled,
                        newIsEnabled = proposed.isEnabled,
                        effectiveEpochDay = epochDay + 1L
                    )
                )
            }
            RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY -> Unit
        }
        decision
    }

    suspend fun saveGroupWithPolicy(
        group: AppGroupEntity,
        memberPackages: List<String>
    ): RuleChangeDecision = withContext(Dispatchers.IO) {
        val epochDay = clockGuard.currentEpochDay()
        val today = LocalDate.ofEpochDay(epochDay)
        val existing = if (group.groupId > 0L) db.appGroupDao().getGroups().firstOrNull { it.groupId == group.groupId } else null

        val freq = AutoReduceFrequency.fromString(group.autoReduceFrequency)
        val isLoosening = existing != null && (group.sharedDailyLimitMinutes > existing.sharedDailyLimitMinutes || (existing.isEnabled && !group.isEnabled))

        if (!isLoosening) {
            val nextDue = if (group.autoReduceEnabled) {
                if (existing?.autoReduceEnabled == true && existing.autoReduceFrequency == group.autoReduceFrequency && existing.autoReduceNextEpochDay != null) {
                    existing.autoReduceNextEpochDay
                } else {
                    AutoReduceEngine.scheduleFrom(epochDay, freq)
                }
            } else {
                null
            }
            val gid = db.appGroupDao().upsertGroup(group.copy(autoReduceNextEpochDay = nextDue))
            db.appGroupDao().clearMembersForGroup(gid)
            memberPackages.forEach { p -> db.appGroupDao().upsertMember(com.lockout.app.data.db.AppGroupMemberCrossRef(gid, p)) }
            if (existing == null || existing.sharedDailyLimitMinutes != group.sharedDailyLimitMinutes) {
                db.limitHistoryDao().insert(
                    LimitHistoryEntity(
                        targetType = "GROUP",
                        targetKey = gid.toString(),
                        epochDay = epochDay,
                        limitMinutes = group.sharedDailyLimitMinutes,
                        source = "MANUAL"
                    )
                )
            }
            return@withContext RuleChangeDecision.APPLY_NOW
        }

        return@withContext if (SettingsDayPolicy.isSettingsDay(today, prefs.settingsDayOfWeek)) {
            val restartedDue = if (group.autoReduceEnabled) {
                AutoReduceEngine.restartScheduleAfterManualRaise(epochDay + 1L, freq)
            } else {
                null
            }
            db.appGroupDao().upsertGroup(
                existing!!.copy(
                    name = group.name,
                    autoReduceEnabled = group.autoReduceEnabled,
                    autoReduceStepMinutes = group.autoReduceStepMinutes,
                    autoReduceFrequency = group.autoReduceFrequency,
                    autoReduceMinMinutes = group.autoReduceMinMinutes,
                    autoReduceNextEpochDay = restartedDue,
                    autoReduceNotifiedEpochDay = null
                )
            )
            db.pendingChangeDao().upsertGroupChange(
                PendingGroupChangeEntity(
                    groupId = existing.groupId,
                    newSharedDailyLimitMinutes = group.sharedDailyLimitMinutes,
                    newIsEnabled = group.isEnabled,
                    effectiveEpochDay = epochDay + 1L
                )
            )
            RuleChangeDecision.QUEUE_FOR_TOMORROW
        } else {
            RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY
        }
    }

    suspend fun deleteGroupWithPolicy(group: AppGroupEntity): RuleChangeDecision = withContext(Dispatchers.IO) {
        val epochDay = clockGuard.currentEpochDay()
        val today = LocalDate.ofEpochDay(epochDay)
        if (!SettingsDayPolicy.isSettingsDay(today, prefs.settingsDayOfWeek)) {
            return@withContext RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY
        }
        db.pendingChangeDao().upsertGroupChange(
            PendingGroupChangeEntity(
                groupId = group.groupId,
                newSharedDailyLimitMinutes = group.sharedDailyLimitMinutes,
                newIsEnabled = false,
                deleteGroup = true,
                effectiveEpochDay = epochDay + 1L
            )
        )
        RuleChangeDecision.QUEUE_FOR_TOMORROW
    }
}
